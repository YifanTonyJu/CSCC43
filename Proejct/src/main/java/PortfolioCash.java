import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;

public final class PortfolioCash {
  private PortfolioCash() {}

  /** Deposits cash into a portfolio owned by the logged-in user. */
  public static boolean deposit(
      Connection connection, int loggedInUserId, int portfolioId, BigDecimal amount)
      throws SQLException {
    return changeBalance(connection, loggedInUserId, portfolioId, positiveAmount(amount));
  }

  /** Withdraws cash if the user owns the portfolio and has enough cash. */
  public static boolean withdraw(
      Connection connection, int loggedInUserId, int portfolioId, BigDecimal amount)
      throws SQLException {
    return changeBalance(connection, loggedInUserId, portfolioId, positiveAmount(amount).negate());
  }

  /** Moves cash between two distinct portfolios owned by the logged-in user. */
  public static boolean transfer(
      Connection connection,
      int loggedInUserId,
      int fromPortfolioId,
      int toPortfolioId,
      BigDecimal amount)
      throws SQLException {
    positiveAmount(amount);

    // Update both balances in one statement only when both portfolios qualify.
    String sql =
        // WITH gives the list of eligible portfolio IDs a name for this statement.
        // Reference: https://www.postgresql.org/docs/19/queries-with.html
        "WITH eligible_portfolios AS ("
            + "SELECT portfolio_id FROM Portfolio WHERE owner_id = ? "
            + "AND ((portfolio_id = ? AND cash_balance >= ?) OR portfolio_id = ?) "
            // Lock portfolios in ID order to prevent deadlocks between opposite transfers.
            // Reference: https://www.postgresql.org/docs/19/explicit-locking.html#LOCKING-DEADLOCKS
            // FOR UPDATE makes other transactions wait before changing the same row.
            // Reference: https://www.postgresql.org/docs/19/explicit-locking.html#LOCKING-ROWS
            + "ORDER BY portfolio_id FOR UPDATE) "
            + "UPDATE Portfolio "
            // CASE subtracts from the source balance and adds to the destination balance.
            // Reference:
            // https://www.postgresql.org/docs/19/functions-conditional.html#FUNCTIONS-CASE
            + "SET cash_balance = CASE WHEN portfolio_id = ? THEN cash_balance - ? "
            + "ELSE cash_balance + ? END "
            + "WHERE portfolio_id IN (SELECT portfolio_id FROM eligible_portfolios) "
            + "AND (SELECT COUNT(*) FROM eligible_portfolios) = 2";

    PreparedStatement statement = connection.prepareStatement(sql);

    try {
      statement.setInt(1, loggedInUserId);
      statement.setInt(2, fromPortfolioId);
      statement.setBigDecimal(3, amount);
      statement.setInt(4, toPortfolioId);
      statement.setInt(5, fromPortfolioId);
      statement.setBigDecimal(6, amount);
      statement.setBigDecimal(7, amount);

      return statement.executeUpdate() == 2;
    } finally {
      statement.close();
    }
  }

  private static BigDecimal positiveAmount(BigDecimal amount) {
    // stripTrailingZeros() removes trailing zeros. A scale() greater than 2 means the amount needs
    // more than two decimal places.
    // References:
    // https://docs.oracle.com/en/java/javase/25/docs/api/java.base/java/math/BigDecimal.html#stripTrailingZeros()
    // https://docs.oracle.com/en/java/javase/25/docs/api/java.base/java/math/BigDecimal.html#scale()
    if (amount == null || amount.signum() <= 0 || amount.stripTrailingZeros().scale() > 2) {
      throw new IllegalArgumentException("Enter a positive amount in whole cents.");
    }

    return amount;
  }

  private static boolean changeBalance(
      Connection connection, int loggedInUserId, int portfolioId, BigDecimal change)
      throws SQLException {
    String sql =
        "UPDATE Portfolio SET cash_balance = cash_balance + ? "
            + "WHERE owner_id = ? AND portfolio_id = ? "
            + "AND cash_balance + ? >= 0";

    PreparedStatement statement = connection.prepareStatement(sql);

    try {
      statement.setBigDecimal(1, change);
      statement.setInt(2, loggedInUserId);
      statement.setInt(3, portfolioId);
      statement.setBigDecimal(4, change);

      return statement.executeUpdate() == 1;
    } finally {
      statement.close();
    }
  }
}
