import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.time.LocalDate;

public class Stock {
  private final Connection connection;

  public Stock(Connection conn) {
    connection = conn;
  }

  /*
   * Add a new actual price, without changing historical prices
   */
  public boolean addStockEntry(String symbol, LocalDate date, double open, double high, double low, double close, int volume) throws SQLException {
    if (symbol != null) symbol = symbol.strip().toUpperCase(java.util.Locale.ROOT);
    if (symbol == null || symbol.isBlank() || symbol.length() > 5 || date == null)
      throw new IllegalArgumentException("Enter a stock symbol and date");
    if (!Double.isFinite(open) || !Double.isFinite(high) || !Double.isFinite(low) || !Double.isFinite(close) ||
        low < 0 || high > Float.MAX_VALUE || low > Math.min(open, close) ||
        high < Math.max(open, close) || volume < 0)
      throw new IllegalArgumentException("Invalid daily price values");
    try (Transaction transaction = new Transaction(connection)) {
      try (PreparedStatement statement = connection.prepareStatement("INSERT INTO stock(symbol) VALUES (?) ON CONFLICT DO NOTHING")) {
        statement.setString(1, symbol);
        statement.executeUpdate();
      }
      // Serialize price entry for this stock before checking both sources
      try (PreparedStatement statement = connection.prepareStatement("SELECT symbol FROM stock WHERE symbol = ? FOR UPDATE")) {
        statement.setString(1, symbol);
        statement.executeQuery().close();
      }
      boolean result = DailyPriceEntry.record(connection, symbol, date,
          (float)open, (float)high, (float)low, (float)close, volume);
      transaction.commit();
      return result;
    }
  }
}
