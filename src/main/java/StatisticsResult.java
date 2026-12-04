import java.util.List;

/** Per-stock statistics and the full covariance and correlation matrices for one request. */
public final class StatisticsResult {
  private final List<StockResult> stocks;
  private final List<PairResult> pairs;

  public StatisticsResult(List<StockResult> stocks, List<PairResult> pairs) {
    // Callers share cached results, so keep both lists read-only.
    this.stocks = List.copyOf(stocks);
    this.pairs = List.copyOf(pairs);
  }

  public List<StockResult> stocks() {
    return stocks;
  }

  public List<PairResult> pairs() {
    return pairs;
  }
}
