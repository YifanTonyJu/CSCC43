import java.sql.SQLException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;

class StockMenu {
  private final User user;
  private final ConsoleIO io;
  private final Path plotDirectory;

  StockMenu(User user, ConsoleIO io, Path plotDirectory) {
    this.user = user;
    this.io = io;
    this.plotDirectory = plotDirectory;
  }

  void stockEntry() throws SQLException {
    String symbol = io.read("Symbol");
    LocalDate date = LocalDate.parse(io.read("Date yyyy-mm-dd"));
    double open = Double.parseDouble(io.read("Open"));
    double high = Double.parseDouble(io.read("High"));
    double low = Double.parseDouble(io.read("Low"));
    double close = Double.parseDouble(io.read("Close"));
    io.result(user.addStockEntry(symbol, date, open, high, low, close, Integer.parseInt(io.read("Volume").trim())));
  }

  void statistics(int id, boolean portfolio) throws SQLException {
    LocalDate from = LocalDate.parse(io.read("From yyyy-mm-dd"));
    LocalDate to = LocalDate.parse(io.read("To yyyy-mm-dd"));
    StatisticsResult result = portfolio
        ? user.getPortfolioStatistics(id, from, to) : user.getListStatistics(id, from, to);
    for (StockResult stock : result.stocks())
      io.println(stock.symbol() + " | CV " + stock.coefficientOfVariation() + " | Beta " + stock.beta());
    for (PairResult pair : result.pairs())
      io.println(pair.first() + " / " + pair.second() + " | covariance " + pair.covariance() + " | correlation " + pair.correlation());
  }

  void prices(boolean predict, Integer portfolio) throws SQLException, IOException {
    String symbol = io.read("Symbol");
    LocalDate from = LocalDate.parse(io.read("From yyyy-mm-dd"));
    LocalDate to = LocalDate.parse(io.read("To yyyy-mm-dd"));
    List<StockPrice> prices;
    String svg;
    if (predict) {
      int horizon = Integer.parseInt(io.read("Prediction days").trim());
      if (portfolio == null) {
        prices = user.predict(symbol, from, to, horizon);
        svg = user.plotPrediction(symbol, from, to, horizon);
      } else {
        prices = user.predictForPortfolio(portfolio, symbol, from, to, horizon);
        svg = user.plotPortfolioPrediction(portfolio, symbol, from, to, horizon);
      }
    } else if (portfolio == null) {
      prices = user.getClosingPrices(symbol, from, to);
      svg = user.plotHistory(symbol, from, to);
    } else {
      prices = user.getPortfolioClosingPrices(portfolio, symbol, from, to);
      svg = user.plotPortfolioHistory(portfolio, symbol, from, to);
    }
    for (StockPrice price : prices) io.println(price.date + " | " + price.close);
    Files.createDirectories(plotDirectory);
    Path file = Files.createTempFile(plotDirectory, predict ? "prediction-" : "history-", ".svg");
    Files.writeString(file, svg);
    io.println("Plot saved: " + file.toAbsolutePath());
  }
}
