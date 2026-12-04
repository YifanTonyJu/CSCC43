/** The coefficient of variation and beta of one stock. Undefined values are null. */
public final class StockResult {
  private final String symbol;
  private final Double coefficientOfVariation;
  private final Double beta;

  public StockResult(String symbol, Double coefficientOfVariation, Double beta) {
    this.symbol = symbol;
    this.coefficientOfVariation = coefficientOfVariation;
    this.beta = beta;
  }

  public String symbol() {
    return symbol;
  }

  public Double coefficientOfVariation() {
    return coefficientOfVariation;
  }

  public Double beta() {
    return beta;
  }
}
