import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** A portfolio and the holdings used to calculate its market value. */
public final class PortfolioValuation {
  private final Portfolio portfolio;
  private final List<Holding> holdings;

  public PortfolioValuation(Portfolio portfolio, List<Holding> holdings) {
    this.portfolio = portfolio;
    // Keep a read-only copy so later edits to the original list cannot change this valuation.
    // Reference:
    // https://docs.oracle.com/en/java/javase/25/docs/api/java.base/java/util/List.html#copyOf(java.util.Collection)
    this.holdings = List.copyOf(holdings);
  }

  public Portfolio portfolio() {
    return portfolio;
  }

  public List<Holding> holdings() {
    return holdings;
  }

  /** Adds cash and all holding values. Returns empty if any holding has no closing price. */
  public Optional<BigDecimal> totalValue() {
    BigDecimal total = portfolio.cashBalance();

    for (Holding holding : holdings) {
      Optional<BigDecimal> value = holding.marketValue();

      if (value.isEmpty()) {
        return Optional.empty();
      }

      total = total.add(value.get());
    }

    return Optional.of(total);
  }

  /** Returns the portfolio and its holdings if it belongs to the logged-in user. */
  public static Optional<PortfolioValuation> forUser(
      Connection connection, int loggedInUserId, int portfolioId) throws SQLException {
    // LEFT JOIN keeps portfolios that hold only cash.
    // The subquery in the SELECT list supplies the latest_close value for each holding.
    // https://www.postgresql.org/docs/19/sql-expressions.html#SQL-SYNTAX-SCALAR-SUBQUERIES
    String sql =
        "SELECT p.portfolio_id, p.name, p.cash_balance, h.symbol, h.shares, "
            + "(SELECT d.close FROM AllDailyPrice d "
            + "WHERE d.symbol = h.symbol AND d.close IS NOT NULL "
            + "ORDER BY d.price_date DESC LIMIT 1) AS latest_close "
            + "FROM Portfolio p LEFT JOIN PortfolioHolding h ON h.portfolio_id = p.portfolio_id "
            + "WHERE p.owner_id = ? AND p.portfolio_id = ? ORDER BY h.symbol";

    PreparedStatement statement = connection.prepareStatement(sql);

    try {
      statement.setInt(1, loggedInUserId);
      statement.setInt(2, portfolioId);

      ResultSet result = statement.executeQuery();

      Portfolio portfolio = null;
      List<Holding> holdings = new ArrayList<>();

      while (result.next()) {
        if (portfolio == null) {
          portfolio =
              new Portfolio(
                  result.getInt("portfolio_id"),
                  result.getString("name"),
                  result.getBigDecimal("cash_balance"));
        }

        String symbol = result.getString("symbol");

        if (symbol != null) {
          float close = result.getFloat("latest_close");
          Optional<Float> latestClose = Optional.empty();
          // getFloat() returns 0.0f for both SQL NULL and zero, so use wasNull() to tell them
          // apart.
          // Reference:
          // https://docs.oracle.com/en/java/javase/25/docs/api/java.sql/java/sql/ResultSet.html#wasNull()
          if (!result.wasNull()) {
            latestClose = Optional.of(close);
          }
          holdings.add(new Holding(symbol, result.getInt("shares"), latestClose));
        }
      }

      if (portfolio == null) {
        return Optional.empty();
      }

      return Optional.of(new PortfolioValuation(portfolio, holdings));
    } finally {
      statement.close();
    }
  }
}
