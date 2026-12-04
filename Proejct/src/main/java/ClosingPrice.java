import java.time.LocalDate;

/** A stock's closing price on one date. */
public final class ClosingPrice {
  private final LocalDate date;
  private final float close;

  public ClosingPrice(LocalDate date, float close) {
    this.date = date;
    this.close = close;
  }

  public LocalDate date() {
    return date;
  }

  public float close() {
    return close;
  }
}
