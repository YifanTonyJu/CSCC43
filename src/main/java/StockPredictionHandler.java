import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

public class StockPredictionHandler {
    private final Connection connection;

    public StockPredictionHandler(Connection conn) {
        connection = conn;
    }

    // Get actual prices used to train the prediction
    public List<StockPrice> getActualPrices(String symbol, LocalDate from, LocalDate to) throws SQLException {
        return new StockHistoryHandler(connection).getClosingPrices(symbol, from, to);
    }

    // Predict one close per calendar day after the latest actual price
    public List<StockPrice> predict(String symbol, LocalDate from, LocalDate to, int horizonDays) throws SQLException {
        return calculatePrediction(getActualPrices(symbol, from, to), horizonDays);
    }

    public List<StockPrice> predictForPortfolio(int userId, int portfolioId, String symbol,
                                               LocalDate from, LocalDate to, int horizonDays) throws SQLException {
        List<StockPrice> prices = new StockHistoryHandler(connection)
                .getPortfolioClosingPrices(userId, portfolioId, symbol, from, to);
        return calculatePrediction(prices, horizonDays);
    }

    // Plot actual and predicted values as separate series
    public String plotPrediction(String symbol, LocalDate from, LocalDate to, int horizonDays) throws SQLException {
        List<StockPrice> prices = getActualPrices(symbol, from, to);
        return PricePlot.draw(symbol, prices, calculatePrediction(prices, horizonDays));
    }

    public String plotPortfolioPrediction(int userId, int portfolioId, String symbol,
                                           LocalDate from, LocalDate to, int horizonDays) throws SQLException {
        List<StockPrice> prices = new StockHistoryHandler(connection)
                .getPortfolioClosingPrices(userId, portfolioId, symbol, from, to);
        return PricePlot.draw(symbol, prices, calculatePrediction(prices, horizonDays));
    }

    // Fit close = intercept + slope * days since the first observation
    // These are calendar days, not exchange trading days. Nothing is inserted into the database.
    private List<StockPrice> calculatePrediction(List<StockPrice> prices, int horizonDays) {
        if (horizonDays <= 0) throw new IllegalArgumentException("Prediction horizon must be positive");
        if (prices.size() < 2) throw new IllegalArgumentException("At least two actual prices are needed");

        LocalDate firstDate = prices.get(0).date;
        double meanX = 0;
        double meanY = 0;
        for (StockPrice price : prices) {
            meanX += ChronoUnit.DAYS.between(firstDate, price.date);
            meanY += price.close;
        }
        meanX /= prices.size();
        meanY /= prices.size();

        double numerator = 0;
        double denominator = 0;
        for (StockPrice price : prices) {
            double x = ChronoUnit.DAYS.between(firstDate, price.date) - meanX;
            numerator += x * (price.close - meanY);
            denominator += x * x;
        }
        if (denominator == 0) throw new IllegalArgumentException("At least two distinct dates are needed");
        double slope = numerator / denominator;

        LocalDate lastDate = prices.get(prices.size() - 1).date;
        // Check the whole interval before allocating the results
        lastDate.plusDays(horizonDays);
        List<StockPrice> predictions = new ArrayList<>();
        for (long day = 1; day <= horizonDays; day++) {
            LocalDate date = lastDate.plusDays(day);
            double close = meanY + slope * (ChronoUnit.DAYS.between(firstDate, date) - meanX);
            if (!Double.isFinite(close)) throw new IllegalArgumentException("Prediction is not finite");
            predictions.add(new StockPrice(date, close));
        }
        return predictions;
    }
}
