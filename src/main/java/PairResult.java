/** The covariance and correlation of two stocks' closing prices on shared dates. */
public final class PairResult {
  private final String first;
  private final String second;
  private final Double covariance;
  private final Double correlation;

  public PairResult(String first, String second, Double covariance, Double correlation) {
    this.first = first;
    this.second = second;
    this.covariance = covariance;
    this.correlation = correlation;
  }

  public String first() {
    return first;
  }

  public String second() {
    return second;
  }

  public Double covariance() {
    return covariance;
  }

  public Double correlation() {
    return correlation;
  }
}
