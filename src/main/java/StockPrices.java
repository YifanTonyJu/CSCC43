import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** Queries closing prices from historical and newly entered daily prices. */
public final class StockPrices {
  private StockPrices() {}

  /** Returns the most recent available close, or an empty Optional if none exists. */
  public static Optional<Float> getLatestClose(Connection connection, String symbol)
      throws SQLException {
    // Sort newest first and return only the first row with a closing price.
    String sql =
        // IS NOT NULL skips missing closing prices.
        // https://www.postgresql.org/docs/19/functions-comparison.html#FUNCTIONS-COMPARISON-PRED-TABLE
        "SELECT close FROM AllDailyPrice "
            + "WHERE symbol = ? AND close IS NOT NULL "
            + "ORDER BY price_date DESC LIMIT 1";

    PreparedStatement statement = connection.prepareStatement(sql);
    try {
      statement.setString(1, symbol);
      ResultSet result = statement.executeQuery();

      // Reference:
      // https://docs.oracle.com/en/java/javase/25/docs/api/java.base/java/util/Optional.html
      if (result.next()) {
        return Optional.of(result.getFloat("close"));
      }
      return Optional.empty();
    } finally {
      statement.close();
    }
  }

  /** Lists available closing prices from start through end, oldest first. */
  public static List<ClosingPrice> getPrices(
      Connection connection, String symbol, LocalDate start, LocalDate end) throws SQLException {
    // Reference:
    // https://docs.oracle.com/en/java/javase/25/docs/api/java.base/java/time/LocalDate.html#isBefore(java.time.chrono.ChronoLocalDate)
    if (start == null || end == null || end.isBefore(start)) {
      throw new IllegalArgumentException("Choose a valid inclusive date interval.");
    }

    String sql =
        "SELECT price_date, close FROM AllDailyPrice "
            + "WHERE symbol = ? AND price_date >= ? AND price_date <= ? AND close IS NOT NULL "
            + "ORDER BY price_date";

    PreparedStatement statement = connection.prepareStatement(sql);

    try {
      statement.setString(1, symbol);
      statement.setObject(2, start);
      statement.setObject(3, end);

      ResultSet result = statement.executeQuery();

      List<ClosingPrice> prices = new ArrayList<>();
      while (result.next()) {
        LocalDate date = LocalDate.parse(result.getString("price_date"));
        float close = result.getFloat("close");
        prices.add(new ClosingPrice(date, close));
      }

      return prices;
    } finally {
      statement.close();
    }
  }
}
