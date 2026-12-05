import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Savepoint;
import java.util.ArrayList;
import java.util.List;

public class StockListHandler {
  private final Connection connection;

  public StockListHandler(Connection conn) {
    connection = conn;
  }

  /*
   * Create a private stock list and return its id
   */
  public int createList(int userId, String name) throws SQLException {
    if (name == null) throw new IllegalArgumentException("Name cannot be null");
    String addListSql = "INSERT INTO stocklist (creator_id, name) VALUES (?, ?) RETURNING list_id";
    try (PreparedStatement statement = connection.prepareStatement(addListSql)) {
      statement.setInt(1, userId);
      statement.setString(2, name);
      try (ResultSet rows = statement.executeQuery()) {
        rows.next();
        return rows.getInt("list_id");
      }
    }
  }

  /*
   * Delete a list created by this user. Related items, grants and reviews cascade.
   */
  public boolean deleteList(int userId, int listId) throws SQLException {
    String deleteListSql = "DELETE FROM stocklist WHERE list_id = ? AND creator_id = ?";
    try (PreparedStatement statement = connection.prepareStatement(deleteListSql)) {
      statement.setInt(1, listId);
      statement.setInt(2, userId);
      return statement.executeUpdate() == 1;
    }
  }

  /*
   * Add a stock to a list owned by this user
   */
  public boolean addStock(int userId, int listId, String symbol, int shares) throws SQLException {
    checkStock(symbol, shares);
    String addStockSql =
        "INSERT INTO stocklistitem (list_id, symbol, shares) "
            + "SELECT list_id, ?, ? FROM stocklist WHERE list_id = ? AND creator_id = ? "
            + "ON CONFLICT (list_id, symbol) DO NOTHING";
    try (PreparedStatement statement = connection.prepareStatement(addStockSql)) {
      statement.setString(1, symbol);
      statement.setInt(2, shares);
      statement.setInt(3, listId);
      statement.setInt(4, userId);
      return statement.executeUpdate() == 1;
    }
  }

  /*
   * Change the quantity of an existing stock in this user's list
   */
  public boolean updateShares(int userId, int listId, String symbol, int shares) throws SQLException {
    checkStock(symbol, shares);
    String updateSharesSql =
        "UPDATE stocklistitem SET shares = ? WHERE list_id = ? AND symbol = ? "
            + "AND EXISTS (SELECT 1 FROM stocklist WHERE list_id = ? AND creator_id = ?)";
    try (PreparedStatement statement = connection.prepareStatement(updateSharesSql)) {
      statement.setInt(1, shares);
      statement.setInt(2, listId);
      statement.setString(3, symbol);
      statement.setInt(4, listId);
      statement.setInt(5, userId);
      return statement.executeUpdate() == 1;
    }
  }

  /*
   * Remove a stock from this user's list
   */
  public boolean removeStock(int userId, int listId, String symbol) throws SQLException {
    checkStock(symbol, 1);
    String removeStockSql =
        "DELETE FROM stocklistitem WHERE list_id = ? AND symbol = ? "
            + "AND EXISTS (SELECT 1 FROM stocklist WHERE list_id = ? AND creator_id = ?)";
    try (PreparedStatement statement = connection.prepareStatement(removeStockSql)) {
      statement.setInt(1, listId);
      statement.setString(2, symbol);
      statement.setInt(3, listId);
      statement.setInt(4, userId);
      return statement.executeUpdate() == 1;
    }
  }

  /*
   * Change visibility. Existing grants only take effect when visibility is SHARED.
   */
  public boolean changeVisibility(int userId, int listId, Visibility visibility) throws SQLException {
    if (visibility == null) throw new IllegalArgumentException("Visibility cannot be null");
    String changeVisibilitySql =
        "UPDATE stocklist SET visibility = ? WHERE list_id = ? AND creator_id = ?";
    try (PreparedStatement statement = connection.prepareStatement(changeVisibilitySql)) {
      statement.setString(1, visibility.name());
      statement.setInt(2, listId);
      statement.setInt(3, userId);
      return statement.executeUpdate() == 1;
    }
  }

  /*
   * Give a current friend permission to a list owned by this user
   */
  public boolean shareWithFriend(int userId, int listId, int friendId) throws SQLException {
    if (userId == friendId) return false;
    boolean ownTransaction = connection.getAutoCommit();
    Savepoint start = null;
    if (ownTransaction) connection.setAutoCommit(false);
    else start = connection.setSavepoint();

    try {
      // Lock the pair first, in the same order as removeFriend
      String getFriendSql =
          "SELECT status FROM connection WHERE "
              + "(requester_id = ? AND recipient_id = ?) OR (requester_id = ? AND recipient_id = ?) FOR UPDATE";
      boolean isFriend = false;
      try (PreparedStatement statement = connection.prepareStatement(getFriendSql)) {
        statement.setInt(1, userId);
        statement.setInt(2, friendId);
        statement.setInt(3, friendId);
        statement.setInt(4, userId);
        try (ResultSet rows = statement.executeQuery()) {
          if (rows.next()) isFriend = rows.getString("status").equals("FRIENDS");
        }
      }

      boolean result = false;
      if (isFriend) {
        String shareListSql =
            "INSERT INTO stocklistaccess (list_id, user_id) "
                + "SELECT list_id, ? FROM stocklist WHERE list_id = ? AND creator_id = ? "
                + "ON CONFLICT (list_id, user_id) DO NOTHING";
        try (PreparedStatement statement = connection.prepareStatement(shareListSql)) {
          statement.setInt(1, friendId);
          statement.setInt(2, listId);
          statement.setInt(3, userId);
          result = statement.executeUpdate() == 1;
        }
      }
      if (ownTransaction) connection.commit();
      else connection.releaseSavepoint(start);
      return result;
    } catch (SQLException | RuntimeException e) {
      if (ownTransaction) connection.rollback();
      else {
        connection.rollback(start);
        connection.releaseSavepoint(start);
      }
      throw e;
    } finally {
      if (ownTransaction) connection.setAutoCommit(true);
    }
  }

  /*
   * List the explicit sharing grants for a list owned by this user.
   */
  public List<String> getSharingUsernames(int userId, int listId) throws SQLException {
    String sql =
        "SELECT u.username FROM stocklist l "
            + "LEFT JOIN stocklistaccess a ON a.list_id = l.list_id "
            + "LEFT JOIN \"User\" u ON u.user_id = a.user_id "
            + "WHERE l.list_id = ? AND l.creator_id = ? ORDER BY u.username";
    List<String> usernames = new ArrayList<>();
    try (PreparedStatement statement = connection.prepareStatement(sql)) {
      statement.setInt(1, listId);
      statement.setInt(2, userId);
      try (ResultSet rows = statement.executeQuery()) {
        if (!rows.next()) throw new SecurityException("List is missing or not owned by you");
        do {
          String username = rows.getString("username");
          if (username != null) usernames.add(username);
        } while (rows.next());
      }
    }
    return usernames;
  }

  /*
   * Remove one user's sharing permission
   */
  public boolean revokeAccess(int userId, int listId, int friendId) throws SQLException {
    String unshareListSql =
        "DELETE FROM stocklistaccess WHERE list_id = ? AND user_id = ? "
            + "AND EXISTS (SELECT 1 FROM stocklist WHERE list_id = ? AND creator_id = ?)";
    try (PreparedStatement statement = connection.prepareStatement(unshareListSql)) {
      statement.setInt(1, listId);
      statement.setInt(2, friendId);
      statement.setInt(3, listId);
      statement.setInt(4, userId);
      return statement.executeUpdate() == 1;
    }
  }

  /*
   * Get owned lists, public lists and lists shared by current friends
   */
  public List<StockList> getAccessibleLists(int userId) throws SQLException {
    String getListsSql =
        "SELECT l.* FROM stocklist AS l WHERE (l.creator_id = ? OR l.visibility = 'PUBLIC' "
            + "OR (l.visibility = 'SHARED' AND EXISTS ( "
            + "SELECT 1 FROM stocklistaccess AS a JOIN connection AS c "
            + "ON (c.requester_id = l.creator_id AND c.recipient_id = a.user_id) "
            + "OR (c.recipient_id = l.creator_id AND c.requester_id = a.user_id) "
            + "WHERE a.list_id = l.list_id AND a.user_id = ? AND c.status = 'FRIENDS'))) "
            + "ORDER BY l.list_id ";
    List<StockList> lists = new ArrayList<>();
    try (PreparedStatement statement = connection.prepareStatement(getListsSql)) {
      statement.setInt(1, userId);
      statement.setInt(2, userId);
      try (ResultSet rows = statement.executeQuery()) {
        while (rows.next()) {
          lists.add(new StockList(rows.getInt("list_id"), rows.getInt("creator_id"),
              rows.getString("name"), Visibility.valueOf(rows.getString("visibility"))));
        }
      }
    }
    return lists;
  }

  /*
   * Get list contents, checking access in the same query
   */
  public List<StockListItem> getContents(int userId, int listId) throws SQLException {
    String getContentsSql =
        "SELECT i.symbol, i.shares FROM stocklist AS l "
            + "LEFT JOIN stocklistitem AS i ON i.list_id = l.list_id "
            + "WHERE l.list_id = ? AND (l.creator_id = ? OR l.visibility = 'PUBLIC' "
            + "OR (l.visibility = 'SHARED' AND EXISTS ( "
            + "SELECT 1 FROM stocklistaccess AS a JOIN connection AS c "
            + "ON (c.requester_id = l.creator_id AND c.recipient_id = a.user_id) "
            + "OR (c.recipient_id = l.creator_id AND c.requester_id = a.user_id) "
            + "WHERE a.list_id = l.list_id AND a.user_id = ? AND c.status = 'FRIENDS'))) "
            + "ORDER BY i.symbol ";
    List<StockListItem> items = new ArrayList<>();
    try (PreparedStatement statement = connection.prepareStatement(getContentsSql)) {
      statement.setInt(1, listId);
      statement.setInt(2, userId);
      statement.setInt(3, userId);
      try (ResultSet rows = statement.executeQuery()) {
        if (!rows.next()) throw new SecurityException("List is missing or not accessible");
        do {
          // An empty accessible list still has one row from the left join
          if (rows.getString("symbol") != null) {
            items.add(new StockListItem(rows.getString("symbol"), rows.getInt("shares")));
          }
        } while (rows.next());
      }
    }
    return items;
  }

  /*
   * Check whether the user can access this list
   */
  public boolean canAccess(int userId, int listId) throws SQLException {
    String checkAccessSql =
        "SELECT 1 FROM stocklist AS l WHERE l.list_id = ? AND (l.creator_id = ? "
            + "OR l.visibility = 'PUBLIC' OR (l.visibility = 'SHARED' AND EXISTS ( "
            + "SELECT 1 FROM stocklistaccess AS a JOIN connection AS c "
            + "ON (c.requester_id = l.creator_id AND c.recipient_id = a.user_id) "
            + "OR (c.recipient_id = l.creator_id AND c.requester_id = a.user_id) "
            + "WHERE a.list_id = l.list_id AND a.user_id = ? AND c.status = 'FRIENDS'))) ";
    try (PreparedStatement statement = connection.prepareStatement(checkAccessSql)) {
      statement.setInt(1, listId);
      statement.setInt(2, userId);
      statement.setInt(3, userId);
      try (ResultSet rows = statement.executeQuery()) {
        return rows.next();
      }
    }
  }

  /*
   * Get stock symbols for statistics, using the same access check as contents
   */
  public List<String> getSymbols(int userId, int listId) throws SQLException {
    List<String> symbols = new ArrayList<>();
    for (StockListItem item : getContents(userId, listId)) symbols.add(item.symbol);
    return symbols;
  }

  private void checkStock(String symbol, int shares) {
    if (symbol == null || symbol.isBlank() || symbol.length() > 5)
      throw new IllegalArgumentException("Stock symbol must contain 1 to 5 characters");
    if (shares <= 0) throw new IllegalArgumentException("Shares must be positive");
  }
}
