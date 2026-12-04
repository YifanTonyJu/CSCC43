import java.sql.*;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

public class StockHistoryHandler {
    private final Connection connection;

    public StockHistoryHandler(Connection conn) {
        connection = conn;
    }

  // Get actual closing prices from both price tables, including both endpoints
  public List<StockPrice> getClosingPrices(String symbol, LocalDate from, LocalDate to) throws SQLException {
    checkInterval(symbol, from, to);
    List<StockPrice> prices = new ArrayList<>();
    String sql_get_stock_history = "SELECT close, price_date AS timestamp FROM alldailyprice WHERE symbol = ? AND price_date >= ? AND price_date <= ? ORDER BY price_date";
    try (PreparedStatement stmt = connection.prepareStatement(sql_get_stock_history)) {
      stmt.setString(1, symbol);
      stmt.setObject(2, from);
      stmt.setObject(3, to);
      ResultSet rs = stmt.executeQuery();
      double close = 0;
      java.sql.Date date;
      while (rs.next()) {
        close = rs.getDouble("close");
        if (rs.wasNull() || !Double.isFinite(close))
          throw new SQLException("Missing or non-finite closing price", "22003");
        date = rs.getDate("timestamp");
        if (!prices.isEmpty() && prices.get(prices.size() - 1).date.equals(date.toLocalDate()))
          throw new SQLException("Conflicting prices for the same stock and date", "22000");
        prices.add(new StockPrice(date.toLocalDate(), close));
      }
    }
    return prices;
  }

    // Get prices only when this user owns the portfolio and holds this stock
    public List<StockPrice> getPortfolioClosingPrices(int userId, int portfolioId, String symbol,
                                                     LocalDate from, LocalDate to) throws SQLException {
        checkInterval(symbol, from, to);
        String sql_get_prices = "SELECT d.price_date, d.close FROM portfolio AS p " +
                "JOIN portfolioholding AS h ON h.portfolio_id = p.portfolio_id " +
                "LEFT JOIN alldailyprice AS d ON d.symbol = h.symbol AND d.price_date >= ? AND d.price_date <= ? " +
                "WHERE p.portfolio_id = ? AND p.owner_id = ? AND h.symbol = ? ORDER BY d.price_date";
        List<StockPrice> prices = new ArrayList<>();
        try (PreparedStatement stmt = connection.prepareStatement(sql_get_prices)) {
            stmt.setObject(1, from);
            stmt.setObject(2, to);
            stmt.setInt(3, portfolioId);
            stmt.setInt(4, userId);
            stmt.setString(5, symbol);
            try (ResultSet rs = stmt.executeQuery()) {
                if (!rs.next()) throw new SecurityException("Portfolio or holding is missing or not accessible");
                do {
                    if (rs.getDate("price_date") != null) addPrice(prices, rs);
                } while (rs.next());
            }
        }
        return prices;
    }

    // Generate the history plot as SVG
    public String plotHistory(String symbol, LocalDate from, LocalDate to) throws SQLException {
        return PricePlot.draw(symbol, getClosingPrices(symbol, from, to), new ArrayList<>());
    }

    public String plotPortfolioHistory(int userId, int portfolioId, String symbol,
                                       LocalDate from, LocalDate to) throws SQLException {
        return PricePlot.draw(symbol, getPortfolioClosingPrices(userId, portfolioId, symbol, from, to), new ArrayList<>());
    }

    private void checkInterval(String symbol, LocalDate from, LocalDate to) {
        if (symbol == null || symbol.isBlank() || symbol.length() > 5)
            throw new IllegalArgumentException("Stock symbol must contain 1 to 5 characters");
        if (from == null || to == null || from.isAfter(to))
            throw new IllegalArgumentException("Invalid date interval");
    }

    private void addPrice(List<StockPrice> prices, ResultSet rs) throws SQLException {
        LocalDate date = rs.getDate("price_date").toLocalDate();
        double close = rs.getDouble("close");
        if (rs.wasNull() || !Double.isFinite(close))
            throw new SQLException("Missing or non-finite closing price", "22003");
        if (!prices.isEmpty() && prices.get(prices.size() - 1).date.equals(date))
            throw new SQLException("Conflicting prices for the same stock and date", "22000");
        prices.add(new StockPrice(date, close));
    }
}
