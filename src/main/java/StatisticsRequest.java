import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.TreeSet;

/** The selected symbols and inclusive date interval used as a statistics cache key. */
final class StatisticsRequest {
  private final List<String> symbols;
  private final LocalDate start;
  private final LocalDate end;

  // Reference: https://docs.oracle.com/en/java/javase/25/docs/api/java.base/java/util/Collection.html
  StatisticsRequest(Collection<String> symbols, LocalDate start, LocalDate end) {
    // Sort and remove duplicates so [A, B] and [B, A, A] use the same cache entry.
    // Reference:
    // https://docs.oracle.com/en/java/javase/25/docs/api/java.base/java/util/TreeSet.html
    this.symbols = List.copyOf(new TreeSet<>(symbols));
    this.start = start;
    this.end = end;
  }

  List<String> symbols() {
    return symbols;
  }

  LocalDate start() {
    return start;
  }

  LocalDate end() {
    return end;
  }

  // HashMap uses both methods to find an entry for the same symbols and dates.
  // Reference:
  // https://docs.oracle.com/en/java/javase/25/docs/api/java.base/java/lang/Object.html#hashCode()
  @Override
  public boolean equals(Object other) {
    if (!(other instanceof StatisticsRequest)) {
      return false;
    }
    StatisticsRequest request = (StatisticsRequest) other;
    return symbols.equals(request.symbols)
        && start.equals(request.start)
        && end.equals(request.end);
  }

  @Override
  public int hashCode() {
    return Objects.hash(symbols, start, end);
  }
}
