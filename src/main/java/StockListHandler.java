import java.sql.*;
import java.util.ArrayList;
import java.util.List;

public class StockListHandler {
  private final Connection connection;

  public StockListHandler(Connection conn) {
    connection = conn;
  }

  // Create a private stock list and return its id
  public int createList(int userId, String name) throws SQLException {
    if (name == null) throw new IllegalArgumentException("Name cannot be null");
    String sql_add_list = "INSERT INTO stocklist (creator_id, name) VALUES (?, ?) RETURNING list_id";
    try (PreparedStatement stmt = connection.prepareStatement(sql_add_list)) {
      stmt.setInt(1, userId);
      stmt.setString(2, name);
      try (ResultSet rs = stmt.executeQuery()) {
        rs.next();
        return rs.getInt("list_id");
      }
    }
  }

  // Delete a list created by this user. Related items, grants and reviews cascade.
  public boolean deleteList(int userId, int listId) throws SQLException {
    String sql_delete_list = "DELETE FROM stocklist WHERE list_id = ? AND creator_id = ?";
    try (PreparedStatement stmt = connection.prepareStatement(sql_delete_list)) {
      stmt.setInt(1, listId);
      stmt.setInt(2, userId);
      return stmt.executeUpdate() == 1;
    }
  }

  // Add a stock to a list owned by this user
  public boolean addStock(int userId, int listId, String symbol, int shares) throws SQLException {
    checkStock(symbol, shares);
    String sql_add_stock = "INSERT INTO stocklistitem (list_id, symbol, shares) " +
        "SELECT list_id, ?, ? FROM stocklist WHERE list_id = ? AND creator_id = ? " +
        "ON CONFLICT (list_id, symbol) DO NOTHING";
    try (PreparedStatement stmt = connection.prepareStatement(sql_add_stock)) {
      stmt.setString(1, symbol);
      stmt.setInt(2, shares);
      stmt.setInt(3, listId);
      stmt.setInt(4, userId);
      return stmt.executeUpdate() == 1;
    }
  }

  // Change the quantity of an existing stock in this user's list
  public boolean updateShares(int userId, int listId, String symbol, int shares) throws SQLException {
    checkStock(symbol, shares);
    String sql_update_shares = "UPDATE stocklistitem SET shares = ? WHERE list_id = ? AND symbol = ? " +
        "AND EXISTS (SELECT 1 FROM stocklist WHERE list_id = ? AND creator_id = ?)";
    try (PreparedStatement stmt = connection.prepareStatement(sql_update_shares)) {
      stmt.setInt(1, shares);
      stmt.setInt(2, listId);
      stmt.setString(3, symbol);
      stmt.setInt(4, listId);
      stmt.setInt(5, userId);
      return stmt.executeUpdate() == 1;
    }
  }

  // Remove a stock from this user's list
  public boolean removeStock(int userId, int listId, String symbol) throws SQLException {
    checkStock(symbol, 1);
    String sql_remove_stock = "DELETE FROM stocklistitem WHERE list_id = ? AND symbol = ? " +
        "AND EXISTS (SELECT 1 FROM stocklist WHERE list_id = ? AND creator_id = ?)";
    try (PreparedStatement stmt = connection.prepareStatement(sql_remove_stock)) {
      stmt.setInt(1, listId);
      stmt.setString(2, symbol);
      stmt.setInt(3, listId);
      stmt.setInt(4, userId);
      return stmt.executeUpdate() == 1;
    }
  }

  // Change visibility. Existing grants only take effect when visibility is SHARED.
  public boolean changeVisibility(int userId, int listId, Visibility visibility) throws SQLException {
    if (visibility == null) throw new IllegalArgumentException("Visibility cannot be null");
    String sql_change_visibility = "UPDATE stocklist SET visibility = ? WHERE list_id = ? AND creator_id = ?";
    try (PreparedStatement stmt = connection.prepareStatement(sql_change_visibility)) {
      stmt.setString(1, visibility.name());
      stmt.setInt(2, listId);
      stmt.setInt(3, userId);
      return stmt.executeUpdate() == 1;
    }
  }

  // Give a current friend permission to a list owned by this user
  public boolean shareWithFriend(int userId, int listId, int friendId) throws SQLException {
    if (userId == friendId) return false;
    boolean ownTransaction = connection.getAutoCommit();
    Savepoint start = null;
    if (ownTransaction) connection.setAutoCommit(false);
    else start = connection.setSavepoint();

    try {
      // Lock the pair first, in the same order as removeFriend
      String sql_get_friend = "SELECT status FROM connection WHERE " +
          "(requester_id = ? AND recipient_id = ?) OR (requester_id = ? AND recipient_id = ?) FOR UPDATE";
      boolean isFriend = false;
      try (PreparedStatement stmt = connection.prepareStatement(sql_get_friend)) {
        stmt.setInt(1, userId);
        stmt.setInt(2, friendId);
        stmt.setInt(3, friendId);
        stmt.setInt(4, userId);
        try (ResultSet rs = stmt.executeQuery()) {
          if (rs.next()) isFriend = rs.getString("status").equals("FRIENDS");
        }
      }

      boolean result = false;
      if (isFriend) {
        String sql_share_list = "INSERT INTO stocklistaccess (list_id, user_id) " +
            "SELECT list_id, ? FROM stocklist WHERE list_id = ? AND creator_id = ? " +
            "ON CONFLICT (list_id, user_id) DO NOTHING";
        try (PreparedStatement stmt = connection.prepareStatement(sql_share_list)) {
          stmt.setInt(1, friendId);
          stmt.setInt(2, listId);
          stmt.setInt(3, userId);
          result = stmt.executeUpdate() == 1;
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

  // Remove one user's sharing permission
  public boolean revokeAccess(int userId, int listId, int friendId) throws SQLException {
    String sql_unshare_list = "DELETE FROM stocklistaccess WHERE list_id = ? AND user_id = ? " +
        "AND EXISTS (SELECT 1 FROM stocklist WHERE list_id = ? AND creator_id = ?)";
    try (PreparedStatement stmt = connection.prepareStatement(sql_unshare_list)) {
      stmt.setInt(1, listId);
      stmt.setInt(2, friendId);
      stmt.setInt(3, listId);
      stmt.setInt(4, userId);
      return stmt.executeUpdate() == 1;
    }
  }

  // Get owned lists, public lists and lists shared by current friends
  public List<StockList> getAccessibleLists(int userId) throws SQLException {
    String sql_get_lists = "SELECT l.* FROM stocklist AS l WHERE (l.creator_id = ? OR l.visibility = 'PUBLIC' OR (l.visibility = 'SHARED' AND EXISTS ( " +
        "SELECT 1 FROM stocklistaccess AS a JOIN connection AS c " +
        "ON (c.requester_id = l.creator_id AND c.recipient_id = a.user_id) " +
        "OR (c.recipient_id = l.creator_id AND c.requester_id = a.user_id) " +
        "WHERE a.list_id = l.list_id AND a.user_id = ? AND c.status = 'FRIENDS'))) " +
        "ORDER BY l.list_id ";
    List<StockList> lists = new ArrayList<>();
    try (PreparedStatement stmt = connection.prepareStatement(sql_get_lists)) {
      stmt.setInt(1, userId);
      stmt.setInt(2, userId);
      try (ResultSet rs = stmt.executeQuery()) {
        while (rs.next()) {
          lists.add(new StockList(rs.getInt("list_id"), rs.getInt("creator_id"),
              rs.getString("name"), Visibility.valueOf(rs.getString("visibility"))));
        }
      }
    }
    return lists;
  }

  // Get list contents, checking access in the same query
  public List<StockListItem> getContents(int userId, int listId) throws SQLException {
    String sql_get_contents = "SELECT i.symbol, i.shares FROM stocklist AS l LEFT JOIN stocklistitem AS i ON i.list_id = l.list_id " +
        "WHERE l.list_id = ? AND (l.creator_id = ? OR l.visibility = 'PUBLIC' OR (l.visibility = 'SHARED' AND EXISTS ( " +
        "SELECT 1 FROM stocklistaccess AS a JOIN connection AS c " +
        "ON (c.requester_id = l.creator_id AND c.recipient_id = a.user_id) " +
        "OR (c.recipient_id = l.creator_id AND c.requester_id = a.user_id) " +
        "WHERE a.list_id = l.list_id AND a.user_id = ? AND c.status = 'FRIENDS'))) " +
        "ORDER BY i.symbol ";
    List<StockListItem> items = new ArrayList<>();
    try (PreparedStatement stmt = connection.prepareStatement(sql_get_contents)) {
      stmt.setInt(1, listId);
      stmt.setInt(2, userId);
      stmt.setInt(3, userId);
      try (ResultSet rs = stmt.executeQuery()) {
        if (!rs.next()) throw new SecurityException("List is missing or not accessible");
        do {
          // An empty accessible list still has one row from the left join
          if (rs.getString("symbol") != null) {
            items.add(new StockListItem(rs.getString("symbol"), rs.getInt("shares")));
          }
        } while (rs.next());
      }
    }
    return items;
  }

  // Check whether the user can access this list
  public boolean canAccess(int userId, int listId) throws SQLException {
    String sql_check_access = "SELECT 1 FROM stocklist AS l WHERE l.list_id = ? AND (l.creator_id = ? OR l.visibility = 'PUBLIC' OR (l.visibility = 'SHARED' AND EXISTS ( " +
        "SELECT 1 FROM stocklistaccess AS a JOIN connection AS c " +
        "ON (c.requester_id = l.creator_id AND c.recipient_id = a.user_id) " +
        "OR (c.recipient_id = l.creator_id AND c.requester_id = a.user_id) " +
        "WHERE a.list_id = l.list_id AND a.user_id = ? AND c.status = 'FRIENDS'))) ";
    try (PreparedStatement stmt = connection.prepareStatement(sql_check_access)) {
      stmt.setInt(1, listId);
      stmt.setInt(2, userId);
      stmt.setInt(3, userId);
      try (ResultSet rs = stmt.executeQuery()) {
        return rs.next();
      }
    }
  }

  // Get stock symbols for statistics, using the same access check as contents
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
