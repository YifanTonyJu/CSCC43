import java.sql.SQLException;

/** The trade was committed, but restoring auto-commit failed. Do not repeat the trade. */
public final class TradeCommittedException extends SQLException {
  TradeCommittedException(SQLException cause) {
    super("Trade already committed. Do not repeat it. Auto-commit could not be restored.", cause);
  }
}
