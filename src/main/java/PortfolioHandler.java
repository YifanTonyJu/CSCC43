import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Savepoint;
import java.util.List;

/*
 * Delegates portfolio operations to the portfolio module.
 */
public final class PortfolioHandler {
  private final Connection connection;

  public PortfolioHandler(Connection connection) {
    this.connection = connection;
  }

  public List<Portfolio> getPortfolios(int userId) throws SQLException {
    return Portfolio.listForUser(connection, userId);
  }

  public PortfolioValuation getValuation(int userId, int portfolioId) throws SQLException {
    return PortfolioValuation.forUser(connection, userId, portfolioId)
        .orElseThrow(() -> new SecurityException("Portfolio not found"));
  }

  public List<Holding> getHoldings(int userId, int portfolioId) throws SQLException {
    return getValuation(userId, portfolioId).holdings();
  }

  public int addPortfolio(int userId, String name) throws SQLException {
    return Portfolio.create(connection, userId, name);
  }

  public boolean deposit(int userId, int portfolioId, BigDecimal amount) throws SQLException {
    return PortfolioCash.deposit(connection, userId, portfolioId, amount);
  }

  public boolean withdraw(int userId, int portfolioId, BigDecimal amount) throws SQLException {
    return PortfolioCash.withdraw(connection, userId, portfolioId, amount);
  }

  public boolean transfer(int userId, int from, int to, BigDecimal amount) throws SQLException {
    return PortfolioCash.transfer(connection, userId, from, to, amount);
  }

  public boolean buyStock(int userId, int portfolioId, String symbol, int shares) throws SQLException {
    if (shares <= 0) throw new IllegalArgumentException("Shares must be positive");
    var price = StockPrices.getLatestClose(connection, symbol);
    if (price.isEmpty() || !Float.isFinite(price.get()) || price.get() <= 0) return false;
    return PortfolioTrade.buy(connection, userId, portfolioId, symbol, shares,
        new BigDecimal(price.get().toString()));
  }

  public boolean sellStock(int userId, int portfolioId, String symbol, int shares) throws SQLException {
    if (shares <= 0) throw new IllegalArgumentException("Shares must be positive");
    var price = StockPrices.getLatestClose(connection, symbol);
    if (price.isEmpty() || !Float.isFinite(price.get()) || price.get() <= 0) return false;
    return PortfolioTrade.sell(connection, userId, portfolioId, symbol, shares,
        new BigDecimal(price.get().toString()));
  }

  /*
   * Deletes an owned portfolio, keeping at least one portfolio for the account.
   */
  public boolean deletePortfolio(int userId, int portfolioId) throws SQLException {
    boolean ownTransaction = connection.getAutoCommit();
    Savepoint start = null;
    if (ownTransaction) connection.setAutoCommit(false);
    else start = connection.setSavepoint();
    try {
      // Serialize deletions for this owner so two deletions cannot remove the last portfolio.
      String getUserSql = "SELECT user_id FROM \"User\" WHERE user_id = ? FOR UPDATE";
      try (PreparedStatement statement = connection.prepareStatement(getUserSql)) {
        statement.setInt(1, userId);
        statement.executeQuery().close();
      }
      boolean deleted = false;
      if (Portfolio.listForUser(connection, userId).size() > 1) {
        String getPortfolioSql =
            "SELECT portfolio_id FROM portfolio WHERE portfolio_id = ? AND owner_id = ? FOR UPDATE";
        try (PreparedStatement statement = connection.prepareStatement(getPortfolioSql)) {
          statement.setInt(1, portfolioId);
          statement.setInt(2, userId);
          try (ResultSet result = statement.executeQuery()) {
            deleted = result.next();
          }
        }
        if (deleted) {
          try (PreparedStatement statement = connection.prepareStatement("DELETE FROM portfolioholding WHERE portfolio_id = ?")) {
            statement.setInt(1, portfolioId);
            statement.executeUpdate();
          }
          try (PreparedStatement statement = connection.prepareStatement("DELETE FROM portfolio WHERE portfolio_id = ? AND owner_id = ?")) {
            statement.setInt(1, portfolioId);
            statement.setInt(2, userId);
            deleted = statement.executeUpdate() == 1;
          }
        }
      }
      if (ownTransaction) connection.commit();
      else connection.releaseSavepoint(start);
      return deleted;
    } catch (SQLException | RuntimeException failure) {
      if (ownTransaction) connection.rollback();
      else {
        connection.rollback(start);
        connection.releaseSavepoint(start);
      }
      throw failure;
    } finally {
      if (ownTransaction) connection.setAutoCommit(true);
    }
  }
}
