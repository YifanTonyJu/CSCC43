import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** Calculates and caches stock statistics for one database connection. */
public final class StockStatistics {
  private final Connection connection;
  private final Map<StatisticsRequest, StatisticsResult> cache;
  private long cachedPriceCount;

  /** Uses the connection supplied by the caller. */
  public StockStatistics(Connection connection) {
    this.connection = Objects.requireNonNull(connection);
    // Reference:
    // https://docs.oracle.com/en/java/javase/25/docs/api/java.base/java/util/HashMap.html#%3Cinit%3E()
    this.cache = new HashMap<>();
    this.cachedPriceCount = -1;
  }

  /** Returns statistics for the selected stocks from start through end, including both dates. */
  public StatisticsResult getStatistics(Collection<String> symbols, LocalDate start, LocalDate end)
      throws SQLException {
    if (start == null || end == null || end.isBefore(start)) {
      throw new IllegalArgumentException("Choose a valid inclusive date interval.");
    }

    StatisticsRequest request = new StatisticsRequest(symbols, start, end);

    if (request.symbols().isEmpty()) {
      // With no stocks to compare, List.of() supplies an empty, read-only list for each result
      // type.
      // Reference:
      // https://docs.oracle.com/en/java/javase/25/docs/api/java.base/java/util/List.html#of()
      return new StatisticsResult(List.of(), List.of());
    }

    // Skip the cache lookup so the calculation includes this transaction's uncommitted prices.
    // Do not cache the result because those prices may be rolled back.
    if (!connection.getAutoCommit()) {
      return calculate(request);
    }

    // History is loaded once. Each newly recorded price adds one row to NewDailyPrice.
    Statement statement = connection.createStatement();

    try {
      ResultSet rows = statement.executeQuery("SELECT COUNT(*) AS price_count FROM NewDailyPrice");

      rows.next();
      long count = rows.getLong("price_count");

      if (count != cachedPriceCount) {
        cache.clear();
        cachedPriceCount = count;
      }
    } finally {
      statement.close();
    }

    // get() returns null if the cache has no entry for this request.
    StatisticsResult result = cache.get(request);

    if (result == null) {
      result = calculate(request);
      cache.put(request, result);
    }

    return result;
  }

  private StatisticsResult calculate(StatisticsRequest request) throws SQLException {
    List<String> parameters = new ArrayList<>();
    for (int i = 0; i < request.symbols().size(); i++) {
      parameters.add("(?)");
    }
    String placeholders = String.join(", ", parameters);

    String sql =
        // VALUES makes a one-column table from the selected symbols.
        // Reference: https://www.postgresql.org/docs/19/queries-values.html
        "WITH wanted(symbol) AS (VALUES "
            + placeholders
            + "), "
            // Include the last market date before start to compute the first day's return.
            + "prices AS ( "
            // Design assumption: use each stock's closing price for daily statistics.
            // The dataset handout defines close as the price of the last trade of the day.
            // Convert the closing price to double precision for the statistics calculations.
            // Reference:
            // https://www.postgresql.org/docs/19/sql-expressions.html#SQL-SYNTAX-TYPE-CASTS
            + "SELECT symbol, price_date, CAST(close AS DOUBLE PRECISION) AS price "
            + "FROM AllDailyPrice "
            // BETWEEN includes both dates.
            // Reference:
            // https://www.postgresql.org/docs/19/functions-comparison.html#FUNCTIONS-COMPARISON-PRED-TABLE
            // COALESCE uses start if there is no earlier date.
            // Reference:
            // https://www.postgresql.org/docs/19/functions-conditional.html#FUNCTIONS-COALESCE-NVL-IFNULL
            + "WHERE price_date BETWEEN COALESCE( "
            + "(SELECT MAX(price_date) FROM AllDailyPrice WHERE price_date < ?), ?) AND ? "
            + "), "
            // LAG gives the previous market date, even across weekends.
            // Reference: https://www.postgresql.org/docs/19/functions-window.html
            + "calendar AS ( "
            + "SELECT price_date, LAG(price_date) OVER (ORDER BY price_date) AS previous_date "
            + "FROM (SELECT DISTINCT price_date FROM prices) dates "
            + "), "
            + "returns AS ( "
            + "SELECT p.symbol, p.price_date, p.price / prev.price - 1 AS daily_return "
            + "FROM calendar c JOIN prices p ON p.price_date = c.price_date "
            + "JOIN prices prev ON prev.symbol = p.symbol AND prev.price_date = c.previous_date "
            + "WHERE p.price IS NOT NULL AND prev.price > 0 "
            + "), "
            + "market AS ( "
            // Use the average stock return each day as that day's market return.
            + "SELECT price_date, AVG(daily_return) AS market_return "
            + "FROM returns GROUP BY price_date "
            + "), "
            + "selected_prices AS ( "
            + "SELECT p.* FROM prices p JOIN wanted w ON w.symbol = p.symbol "
            + "WHERE p.price_date >= ? AND p.price IS NOT NULL "
            + "), "
            // Pair closing prices by date. For beta, pair each stock return with that day's market
            // return.
            + "observations AS ( SELECT a.symbol AS first_symbol, b.symbol AS second_symbol,"
            + " a.price AS x, b.price AS y FROM selected_prices a JOIN selected_prices b ON"
            + " a.price_date = b.price_date"
            // Keep each stock pair once per date, including a stock paired with itself.
            + " WHERE a.symbol <= b.symbol"
            // UNION ALL keeps observations from different dates even when their values match.
            + " UNION ALL SELECT r.symbol,"
            + " NULL, r.daily_return, m.market_return FROM returns r JOIN market m ON r.price_date"
            + " = m.price_date JOIN wanted w ON w.symbol = r.symbol ), "
            // Subtract each pair's own means, using only its shared observations.
            // Reference: https://www.postgresql.org/docs/19/tutorial-window.html
            + "centered AS ( "
            + "SELECT first_symbol, second_symbol, x, y, "
            + "x - AVG(x) OVER pair AS dx, y - AVG(y) OVER pair AS dy "
            + "FROM observations "
            + "WINDOW pair AS (PARTITION BY first_symbol, second_symbol) "
            + "), "
            // xx and yy sum squared deviations. xy sums the products of the two deviations.
            + "moments AS ( "
            + "SELECT first_symbol, second_symbol, COUNT(*) AS n, AVG(x) AS mean_x, "
            + "CASE WHEN MIN(x) = MAX(x) THEN 0 ELSE SUM(dx * dx) END AS xx, "
            + "CASE WHEN MIN(y) = MAX(y) THEN 0 ELSE SUM(dy * dy) END AS yy, "
            + "CASE WHEN MIN(x) = MAX(x) OR MIN(y) = MAX(y) THEN 0 ELSE SUM(dx * dy) END AS xy "
            + "FROM centered GROUP BY first_symbol, second_symbol "
            + ") "
            // Reference:
            // https://www.postgresql.org/docs/19/functions-math.html#:~:text=sqrt(2)
            // NULLIF(denominator, 0) turns a zero denominator into NULL to avoid division by zero.
            // Reference:
            // https://www.postgresql.org/docs/19/functions-conditional.html#FUNCTIONS-NULLIF
            // Sample covariance uses n - 1.
            + "SELECT a.symbol AS first_symbol, b.symbol AS second_symbol, SQRT(p.xx / NULLIF(p.n -"
            + " 1, 0)) / NULLIF(p.mean_x, 0) AS cv, t.xy / NULLIF(t.yy, 0) AS beta, p.xy /"
            + " NULLIF(p.n - 1, 0) AS covariance, p.xy / NULLIF(SQRT(p.xx) * SQRT(p.yy), 0) AS"
            + " correlation FROM wanted a CROSS JOIN wanted b LEFT JOIN moments p ON p.first_symbol"
            + " = CASE WHEN a.symbol <= b.symbol THEN a.symbol ELSE b.symbol END AND"
            + " p.second_symbol = CASE WHEN a.symbol <= b.symbol THEN b.symbol ELSE a.symbol END"
            + " LEFT JOIN moments t ON t.first_symbol = a.symbol AND t.second_symbol IS NULL ORDER"
            + " BY a.symbol, b.symbol";

    PreparedStatement statement = connection.prepareStatement(sql);

    try {
      int index = 1;

      for (String symbol : request.symbols()) {
        statement.setString(index, symbol);
        index++;
      }
      statement.setObject(index, request.start());
      statement.setObject(index + 1, request.start());
      statement.setObject(index + 2, request.end());
      statement.setObject(index + 3, request.start());

      ResultSet rows = statement.executeQuery();

      List<StockResult> stocks = new ArrayList<>();
      List<PairResult> pairs = new ArrayList<>();

      while (rows.next()) {
        String first = rows.getString("first_symbol");
        String second = rows.getString("second_symbol");
        if (first.equals(second)) {
          stocks.add(new StockResult(first, number(rows, "cv"), number(rows, "beta")));
        }
        pairs.add(
            new PairResult(first, second, number(rows, "covariance"), number(rows, "correlation")));
      }

      return new StatisticsResult(stocks, pairs);
    } finally {
      statement.close();
    }
  }

  private static Double number(ResultSet rows, String column) throws SQLException {
    double value = rows.getDouble(column);

    // getDouble returns 0.0 for SQL NULL, so use wasNull to distinguish it from a real zero.
    if (rows.wasNull()) {
      return null;
    }

    return value;
  }
}
