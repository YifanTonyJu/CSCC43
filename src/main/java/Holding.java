import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Optional;

/** A portfolio's shares of one stock and its latest available closing price. */
public final class Holding {
  private final String symbol;
  private final int shares;
  private final Optional<Float> latestClose;

  public Holding(String symbol, int shares, Optional<Float> latestClose) {
    this.symbol = symbol;
    this.shares = shares;
    this.latestClose = latestClose;
  }

  public String symbol() {
    return symbol;
  }

  public int shares() {
    return shares;
  }

  public Optional<Float> latestClose() {
    return latestClose;
  }

  /** Returns shares times the latest close, rounded to cents, or empty if the price is missing. */
  public Optional<BigDecimal> marketValue() {
    if (latestClose.isEmpty()) {
      return Optional.empty();
    }

    // Convert the closing price to BigDecimal using its decimal string.
    // References:
    // https://docs.oracle.com/en/java/javase/25/docs/api/java.base/java/util/Optional.html#get()
    // https://docs.oracle.com/en/java/javase/25/docs/api/java.base/java/lang/Float.html#toString()
    BigDecimal price = new BigDecimal(latestClose.get().toString());

    BigDecimal value = price.multiply(BigDecimal.valueOf(shares));

    return Optional.of(value.setScale(2, RoundingMode.HALF_UP));
  }
}
