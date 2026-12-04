import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Savepoint;

public final class PortfolioTrade {
  private PortfolioTrade() {}

  /** Buys shares with cash from the logged-in user's portfolio. */
  public static boolean buy(
      Connection connection,
      int loggedInUserId,
      int portfolioId,
      String symbol,
      int shares,
      BigDecimal pricePerShare)
      throws SQLException {
    return trade(connection, loggedInUserId, portfolioId, symbol, shares, pricePerShare, true);
  }

  /** Sells shares and credits the proceeds to the logged-in user's portfolio. */
  public static boolean sell(
      Connection connection,
      int loggedInUserId,
      int portfolioId,
      String symbol,
      int shares,
      BigDecimal pricePerShare)
      throws SQLException {
    return trade(connection, loggedInUserId, portfolioId, symbol, shares, pricePerShare, false);
  }

  private static boolean trade(
      Connection connection,
      int loggedInUserId,
      int portfolioId,
      String symbol,
      int shares,
      BigDecimal pricePerShare,
      boolean buying)
      throws SQLException {
    if (symbol == null
        || symbol.isBlank()
        || shares <= 0
        || pricePerShare == null
        || pricePerShare.signum() <= 0) {
      throw new IllegalArgumentException(
          "Enter a stock symbol, a positive share count, and a positive trade price.");
    }

    // valueOf converts the share count to BigDecimal so multiply can compute the exact trade total.
    // setScale rounds that total once to the nearest cent. HALF_UP rounds half a cent up.
    // References:
    // https://docs.oracle.com/en/java/javase/25/docs/api/java.base/java/math/BigDecimal.html#valueOf(long)
    // https://docs.oracle.com/en/java/javase/25/docs/api/java.base/java/math/BigDecimal.html#multiply(java.math.BigDecimal)
    // https://docs.oracle.com/en/java/javase/25/docs/api/java.base/java/math/BigDecimal.html#setScale(int,java.math.RoundingMode)
    // https://docs.oracle.com/en/java/javase/25/docs/api/java.base/java/math/RoundingMode.html#HALF_UP
    BigDecimal total =
        pricePerShare.multiply(BigDecimal.valueOf(shares)).setScale(2, RoundingMode.HALF_UP);

    if (total.signum() == 0) {
      throw new IllegalArgumentException(
          "The trade total must be at least one cent after rounding.");
    }

    Savepoint start = null;
    // Check whether this connection commits each SQL statement automatically.
    // Reference:
    // https://docs.oracle.com/en/java/javase/25/docs/api/java.sql/java/sql/Connection.html#getAutoCommit()
    if (connection.getAutoCommit()) {
      // Turn off auto-commit so the cash and holding changes can be committed together.
      // Reference:
      // https://docs.oracle.com/en/java/javase/25/docs/api/java.sql/java/sql/Connection.html#setAutoCommit(boolean)
      connection.setAutoCommit(false);
    } else {
      // Roll back to this point if the trade fails, keeping earlier changes in this transaction.
      // Reference:
      // https://docs.oracle.com/en/java/javase/25/docs/api/java.sql/java/sql/Connection.html#setSavepoint()
      start = connection.setSavepoint();
    }
    boolean traded = false;
    try {
      boolean cashUpdated;
      int shareChange;

      if (buying) {
        cashUpdated = PortfolioCash.withdraw(connection, loggedInUserId, portfolioId, total);
        shareChange = shares;
      } else {
        cashUpdated = PortfolioCash.deposit(connection, loggedInUserId, portfolioId, total);
        shareChange = -shares;
      }

      if (cashUpdated) {
        traded = changeHolding(connection, portfolioId, symbol, shareChange);
      }
      finishTrade(connection, start, traded);
    } catch (SQLException | RuntimeException failure) {
      try {
        finishTrade(connection, start, false);
        if (start == null) {
          connection.setAutoCommit(true);
        }
      } catch (SQLException rollbackFailure) {
        // Attach the cleanup error to the original trade error, which we rethrow below.
        // Reference:
        // https://docs.oracle.com/en/java/javase/25/docs/api/java.base/java/lang/Throwable.html#addSuppressed(java.lang.Throwable)
        failure.addSuppressed(rollbackFailure);
      }
      throw failure;
    }

    if (start == null) {
      try {
        connection.setAutoCommit(true);
      } catch (SQLException resetFailure) {
        if (traded) {
          throw new TradeCommittedException(resetFailure);
        }
        throw resetFailure;
      }
    }
    return traded;
  }

  private static void finishTrade(Connection connection, Savepoint start, boolean success)
      throws SQLException {
    if (start == null) {
      if (success) {
        // Save the cash and share changes together.
        // Reference:
        // https://docs.oracle.com/en/java/javase/25/docs/api/java.sql/java/sql/Connection.html#commit()
        connection.commit();
      } else {
        // Undo all changes in this trade's transaction.
        // Reference:
        // https://docs.oracle.com/en/java/javase/25/docs/api/java.sql/java/sql/Connection.html#rollback()
        connection.rollback();
      }
    } else {
      if (!success) {
        // Undo changes since the trade started. Earlier changes stay in the transaction.
        // Reference:
        // https://docs.oracle.com/en/java/javase/25/docs/api/java.sql/java/sql/Connection.html#rollback(java.sql.Savepoint)
        connection.rollback(start);
      }
      // Remove the savepoint.
      // Reference:
      // https://docs.oracle.com/en/java/javase/25/docs/api/java.sql/java/sql/Connection.html#releaseSavepoint(java.sql.Savepoint)
      connection.releaseSavepoint(start);
    }
  }

  private static boolean changeHolding(
      Connection connection, int portfolioId, String symbol, int change) throws SQLException {
    int held = 0;

    String lookup = "SELECT shares FROM PortfolioHolding WHERE portfolio_id = ? AND symbol = ?";

    PreparedStatement lookupStatement = connection.prepareStatement(lookup);

    try {
      lookupStatement.setInt(1, portfolioId);
      lookupStatement.setString(2, symbol);

      ResultSet result = lookupStatement.executeQuery();

      if (result.next()) {
        held = result.getInt("shares");
      }
    } finally {
      lookupStatement.close();
    }

    // Use long so the sum cannot overflow before we check the int limit.
    long remaining = (long) held + change;
    if (remaining < 0 || remaining > Integer.MAX_VALUE) {
      return false;
    }
    if (remaining == 0) {
      String delete = "DELETE FROM PortfolioHolding WHERE portfolio_id = ? AND symbol = ?";
      PreparedStatement statement = connection.prepareStatement(delete);
      try {
        statement.setInt(1, portfolioId);
        statement.setString(2, symbol);
        return statement.executeUpdate() == 1;
      } finally {
        statement.close();
      }
    }

    String sql;
    if (held == 0) {
      sql =
          "INSERT INTO PortfolioHolding (shares, portfolio_id, symbol) "
              + "SELECT ? AS shares, ? AS portfolio_id, symbol FROM Stock WHERE symbol = ?";
    } else {
      sql = "UPDATE PortfolioHolding SET shares = ? WHERE portfolio_id = ? AND symbol = ?";
    }

    PreparedStatement statement = connection.prepareStatement(sql);

    try {
      statement.setInt(1, (int) remaining);
      statement.setInt(2, portfolioId);
      statement.setString(3, symbol);

      return statement.executeUpdate() == 1;
    } finally {
      statement.close();
    }
  }
}
