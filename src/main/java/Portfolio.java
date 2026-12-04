import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

public final class Portfolio {
  private final int portfolioId;
  private final String name;
  // We use BigDecimal to preserve the exact cash balance read from NUMERIC(18, 2).
  // As discussed in CSCC37, 0.10 repeats in binary, so float and double can only approximate it.
  // Reference:
  // https://docs.oracle.com/en/java/javase/25/docs/api/java.base/java/math/BigDecimal.html#%3Cinit%3E(double)
  private final BigDecimal cashBalance;

  /** Constructs a portfolio object. */
  public Portfolio(int portfolioId, String name, BigDecimal cashBalance) {
    this.portfolioId = portfolioId;
    this.name = name;
    this.cashBalance = cashBalance;
  }

  public int portfolioId() {
    return portfolioId;
  }

  public String name() {
    return name;
  }

  public BigDecimal cashBalance() {
    return cashBalance;
  }

  /** Inserts a portfolio for the logged-in user and returns its database-generated ID. */
  public static int create(Connection connection, int loggedInUserId, String name)
      throws SQLException {
    if (name == null || name.isBlank()) {
      throw new IllegalArgumentException("Enter a portfolio name.");
    }

    // RETURNING gives us the ID generated for the new portfolio.
    // Reference: https://www.postgresql.org/docs/19/dml-returning.html
    String sql =
        "INSERT INTO Portfolio (owner_id, name) " + "VALUES (?, ?) " + "RETURNING portfolio_id";

    // Bind the user ID and name to the placeholders before executing the statement.
    // Reference:
    // https://docs.oracle.com/en/java/javase/25/docs/api/java.sql/java/sql/PreparedStatement.html
    PreparedStatement statement = connection.prepareStatement(sql);

    try {
      statement.setInt(1, loggedInUserId);
      statement.setString(2, name);

      ResultSet result = statement.executeQuery();

      if (!result.next()) {
        throw new SQLException("No portfolio ID was returned.");
      }

      return result.getInt("portfolio_id");
    } finally {
      statement.close();
    }
  }

  /** Lists the logged-in user's portfolios in order of portfolio ID. */
  public static List<Portfolio> listForUser(Connection connection, int loggedInUserId)
      throws SQLException {
    // ORDER BY (mentioned in Lecture 8, slide 13) lists portfolios from lowest to highest ID.
    // Reference: https://www.postgresql.org/docs/19/queries-order.html
    String sql =
        "SELECT portfolio_id, name, cash_balance FROM Portfolio "
            + "WHERE owner_id = ? ORDER BY portfolio_id";

    PreparedStatement statement = connection.prepareStatement(sql);

    try {
      statement.setInt(1, loggedInUserId);

      ResultSet result = statement.executeQuery();

      List<Portfolio> portfolios = new ArrayList<>();
      while (result.next()) {
        portfolios.add(
            new Portfolio(
                result.getInt("portfolio_id"),
                result.getString("name"),
                result.getBigDecimal("cash_balance")));
      }

      return portfolios;
    } finally {
      statement.close();
    }
  }
}
