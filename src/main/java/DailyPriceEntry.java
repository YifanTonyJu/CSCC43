import java.io.PrintStream;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Locale;
import java.util.Scanner;

public final class DailyPriceEntry {
  private DailyPriceEntry() {}

  /** Records a daily price. Returns false for an unknown stock or an existing price. */
  public static boolean record(
      Connection connection,
      String symbol,
      // Reference:
      // https://docs.oracle.com/en/java/javase/25/docs/api/java.base/java/time/LocalDate.html
      LocalDate date,
      float open,
      float high,
      float low,
      float close,
      int volume)
      throws SQLException {

    if (symbol == null || symbol.isBlank()) {
      throw new IllegalArgumentException("Enter a stock symbol.");
    }

    // Strip surrounding whitespace and uppercase the symbol using language-neutral rules.
    // References:
    // https://docs.oracle.com/en/java/javase/25/docs/api/java.base/java/lang/String.html#strip()
    // https://docs.oracle.com/en/java/javase/25/docs/api/java.base/java/lang/String.html#toUpperCase(java.util.Locale)
    // https://docs.oracle.com/en/java/javase/25/docs/api/java.base/java/util/Locale.html#ROOT
    String ticker = symbol.strip().toUpperCase(Locale.ROOT);

    // A daily price needs a date on or before today in the system's default time zone.
    // https://docs.oracle.com/en/java/javase/25/docs/api/java.base/java/time/LocalDate.html#now()
    // https://docs.oracle.com/en/java/javase/25/docs/api/java.base/java/time/LocalDate.html#isAfter(java.time.chrono.ChronoLocalDate)
    if (date == null || date.isAfter(LocalDate.now())) {
      throw new IllegalArgumentException("Enter a trading date on or before today.");
    }

    if (!Float.isFinite(low)
        || !Float.isFinite(high)
        || !Float.isFinite(open)
        || !Float.isFinite(close)
        || low <= 0
        || open < low
        || close < low
        || open > high
        || close > high) {
      throw new IllegalArgumentException(
          "Prices must be positive, with open and close between low and high.");
    }

    if (volume < 0) {
      throw new IllegalArgumentException("Volume must be a nonnegative whole number.");
    }

    String sql =
        "INSERT INTO NewDailyPrice (symbol, price_date, open, high, low, close, volume) "
            + "SELECT s.symbol, ? AS price_date, ? AS open, ? AS high, ? AS low, "
            + "? AS close, ? AS volume FROM Stock s "
            + "WHERE s.symbol = ? AND NOT EXISTS ("
            + "SELECT * FROM HistoricalDailyPrice h "
            + "WHERE h.symbol = s.symbol AND h.price_date = ?) "
            // Skip duplicates even if two users insert the same symbol and date at the same time.
            // Reference: https://www.postgresql.org/docs/19/sql-insert.html#SQL-ON-CONFLICT
            + "ON CONFLICT (symbol, price_date) DO NOTHING";

    PreparedStatement statement = connection.prepareStatement(sql);

    try {
      // Reference: https://jdbc.postgresql.org/documentation/query/
      statement.setObject(1, date);
      statement.setFloat(2, open);
      statement.setFloat(3, high);
      statement.setFloat(4, low);
      statement.setFloat(5, close);
      statement.setInt(6, volume);
      statement.setString(7, ticker);
      statement.setObject(8, date);

      return statement.executeUpdate() == 1;
    } finally {
      statement.close();
    }
  }

  /** Reads a daily price from the console and reports whether it was recorded. */
  public static void prompt(Connection connection, Scanner input, PrintStream output)
      throws SQLException {
    output.println(
        "Enter symbol, date (YYYY-MM-DD), open, high, low, close and volume, separated by spaces:");

    // Reference:
    // https://docs.oracle.com/en/java/javase/25/docs/api/java.base/java/util/Scanner.html#hasNextLine()
    if (!input.hasNextLine()) {
      return;
    }
    // References:
    // https://docs.oracle.com/en/java/javase/25/docs/api/java.base/java/util/Scanner.html#nextLine()
    // https://docs.oracle.com/en/java/javase/25/docs/api/java.base/java/lang/String.html#strip()
    // https://docs.oracle.com/en/java/javase/25/docs/api/java.base/java/lang/String.html#split(java.lang.String)
    // https://docs.oracle.com/en/java/javase/25/docs/api/java.base/java/util/regex/Pattern.html
    String[] fields = input.nextLine().strip().split("\\s+");

    if (fields.length != 7) {
      output.println("Enter all seven fields.");
      return;
    }

    try {
      String symbol = fields[0];
      // Reference:
      // https://docs.oracle.com/en/java/javase/25/docs/api/java.base/java/time/LocalDate.html#parse(java.lang.CharSequence)
      LocalDate date = LocalDate.parse(fields[1]);
      // Reference:
      // https://docs.oracle.com/en/java/javase/25/docs/api/java.base/java/lang/Float.html#parseFloat(java.lang.String)
      float open = Float.parseFloat(fields[2]);
      float high = Float.parseFloat(fields[3]);
      float low = Float.parseFloat(fields[4]);
      float close = Float.parseFloat(fields[5]);
      // Reference:
      // https://docs.oracle.com/en/java/javase/25/docs/api/java.base/java/lang/Integer.html#parseInt(java.lang.String)
      int volume = Integer.parseInt(fields[6]);

      if (record(connection, symbol, date, open, high, low, close, volume)) {
        output.println("Daily price recorded.");
      } else {
        output.println(
            "No price added. Either the stock symbol is unknown or a price is already recorded for"
                + " this stock on this date.");
      }
    } catch (DateTimeParseException | NumberFormatException invalidFormat) {
      // References:
      // https://docs.oracle.com/en/java/javase/25/docs/api/java.base/java/time/format/DateTimeParseException.html
      // https://docs.oracle.com/en/java/javase/25/docs/api/java.base/java/lang/NumberFormatException.html
      output.println("Use YYYY-MM-DD, four numeric prices and an integer volume.");
    } catch (IllegalArgumentException invalidQuote) {
      output.println(invalidQuote.getMessage());
    }
  }
}
