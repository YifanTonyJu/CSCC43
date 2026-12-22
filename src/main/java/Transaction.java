import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Savepoint;

/*
 * Commit one handler operation or roll it back, preserving any caller-owned transaction.
 */
final class Transaction implements AutoCloseable {
  private final Connection connection;
  private final Savepoint start;
  private boolean finished;

  Transaction(Connection connection) throws SQLException {
    this.connection = connection;
    if (connection.getAutoCommit()) {
      connection.setAutoCommit(false);
      start = null;
    } else {
      start = connection.setSavepoint();
    }
  }

  void commit() throws SQLException {
    if (start == null) connection.commit();
    else connection.releaseSavepoint(start);
    finished = true;
  }

  @Override
  public void close() throws SQLException {
    if (!finished) {
      if (start == null) connection.rollback();
      else {
        connection.rollback(start);
        connection.releaseSavepoint(start);
      }
    }
    // Re-enabling autocommit would commit pending changes if rollback failed.
    if (start == null) connection.setAutoCommit(true);
  }
}
