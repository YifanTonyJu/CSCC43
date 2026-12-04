import java.sql.*;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;

public class FriendshipHandler {
  private final Connection connection;

  public FriendshipHandler(Connection conn) {
    connection = conn;
  }

  // Send a friend request, or reuse an old rejected/deleted request
  public boolean makeRequest(int senderId, int recipientId) throws SQLException {
    if (senderId == recipientId) return false;
    boolean ownTransaction = connection.getAutoCommit();
    Savepoint start = null;
    if (ownTransaction) connection.setAutoCommit(false);
    else start = connection.setSavepoint();

    try {
      // First try to create the request. The unique index handles simultaneous requests.
      boolean result;
      String sql_send_request = "INSERT INTO connection (requester_id, recipient_id, status) " +
          "VALUES (?, ?, 'PENDING') ON CONFLICT DO NOTHING";
      try (PreparedStatement stmt = connection.prepareStatement(sql_send_request)) {
        stmt.setInt(1, senderId);
        stmt.setInt(2, recipientId);
        result = stmt.executeUpdate() == 1;
      }

      if (!result) {
        // Lock the existing pair before checking its state and cooldown
        String sql_get_request = "SELECT status, resolved_at <= CURRENT_TIMESTAMP - INTERVAL '5 minutes' AS ready " +
            "FROM connection WHERE (requester_id = ? AND recipient_id = ?) " +
            "OR (requester_id = ? AND recipient_id = ?) FOR UPDATE";
        boolean canSend = false;
        try (PreparedStatement stmt = connection.prepareStatement(sql_get_request)) {
          stmt.setInt(1, senderId);
          stmt.setInt(2, recipientId);
          stmt.setInt(3, recipientId);
          stmt.setInt(4, senderId);
          try (ResultSet rs = stmt.executeQuery()) {
            if (rs.next()) {
              String status = rs.getString("status");
              canSend = (status.equals("REJECTED") || status.equals("DELETED")) && rs.getBoolean("ready");
            }
          }
        }

        if (canSend) {
          String sql_resend_request = "UPDATE connection SET requester_id = ?, recipient_id = ?, status = 'PENDING', " +
              "requested_at = CURRENT_TIMESTAMP, resolved_at = NULL, updated_at = CURRENT_TIMESTAMP " +
              "WHERE (requester_id = ? AND recipient_id = ?) OR (requester_id = ? AND recipient_id = ?)";
          try (PreparedStatement stmt = connection.prepareStatement(sql_resend_request)) {
            stmt.setInt(1, senderId);
            stmt.setInt(2, recipientId);
            stmt.setInt(3, senderId);
            stmt.setInt(4, recipientId);
            stmt.setInt(5, recipientId);
            stmt.setInt(6, senderId);
            result = stmt.executeUpdate() == 1;
          }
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

  // Accept a pending request addressed to this user
  public boolean acceptRequest(int userId, int requesterId) throws SQLException {
    String sql_update_request = "UPDATE connection SET status = 'FRIENDS', resolved_at = CURRENT_TIMESTAMP, " +
        "updated_at = CURRENT_TIMESTAMP WHERE requester_id = ? AND recipient_id = ? AND status = 'PENDING'";
    try (PreparedStatement stmt = connection.prepareStatement(sql_update_request)) {
      stmt.setInt(1, requesterId);
      stmt.setInt(2, userId);
      return stmt.executeUpdate() == 1;
    }
  }

  // Reject a pending request addressed to this user
  public boolean rejectRequest(int userId, int requesterId) throws SQLException {
    String sql_update_request = "UPDATE connection SET status = 'REJECTED', resolved_at = CURRENT_TIMESTAMP, " +
        "updated_at = CURRENT_TIMESTAMP WHERE requester_id = ? AND recipient_id = ? AND status = 'PENDING'";
    try (PreparedStatement stmt = connection.prepareStatement(sql_update_request)) {
      stmt.setInt(1, requesterId);
      stmt.setInt(2, userId);
      return stmt.executeUpdate() == 1;
    }
  }

  // Remove a friend and all sharing permissions between the two users
  public boolean removeFriend(int userId, int friendId) throws SQLException {
    boolean ownTransaction = connection.getAutoCommit();
    Savepoint start = null;
    if (ownTransaction) connection.setAutoCommit(false);
    else start = connection.setSavepoint();

    try {
      // This update locks the friendship row until the transaction ends
      String sql_remove_friend = "UPDATE connection SET status = 'DELETED', resolved_at = CURRENT_TIMESTAMP, " +
          "updated_at = CURRENT_TIMESTAMP WHERE status = 'FRIENDS' AND " +
          "((requester_id = ? AND recipient_id = ?) OR (requester_id = ? AND recipient_id = ?))";
      boolean result;
      try (PreparedStatement stmt = connection.prepareStatement(sql_remove_friend)) {
        stmt.setInt(1, userId);
        stmt.setInt(2, friendId);
        stmt.setInt(3, friendId);
        stmt.setInt(4, userId);
        result = stmt.executeUpdate() == 1;
      }

      if (result) {
        // Delete grants in both directions, including lists currently private or public
        String sql_delete_sharing = "DELETE FROM stocklistaccess WHERE " +
            "(list_id IN (SELECT list_id FROM stocklist WHERE creator_id = ?) AND user_id = ?) OR " +
            "(list_id IN (SELECT list_id FROM stocklist WHERE creator_id = ?) AND user_id = ?)";
        try (PreparedStatement stmt = connection.prepareStatement(sql_delete_sharing)) {
          stmt.setInt(1, userId);
          stmt.setInt(2, friendId);
          stmt.setInt(3, friendId);
          stmt.setInt(4, userId);
          stmt.executeUpdate();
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

  // Get all friends of the acting user
  public List<Friend> getFriends(int userId) throws SQLException {
    String sql_get_friends = "SELECT user_id, username FROM \"User\" WHERE user_id IN (" +
        "(SELECT recipient_id AS friend_id FROM connection WHERE requester_id = ? AND status = 'FRIENDS') UNION " +
        "(SELECT requester_id AS friend_id FROM connection WHERE recipient_id = ? AND status = 'FRIENDS')) ORDER BY user_id";
    List<Friend> friends = new ArrayList<>();
    try (PreparedStatement stmt = connection.prepareStatement(sql_get_friends)) {
      stmt.setInt(1, userId);
      stmt.setInt(2, userId);
      try (ResultSet rs = stmt.executeQuery()) {
        while (rs.next()) friends.add(new Friend(rs.getInt("user_id"), rs.getString("username")));
      }
    }
    return friends;
  }

  // Get all pending incoming requests for the acting user
  public List<FriendRequest> getIncomingRequests(int userId) throws SQLException {
    String sql_get_requests = "SELECT requester_id, recipient_id, requested_at FROM connection " +
        "WHERE recipient_id = ? AND status = 'PENDING' ORDER BY requested_at, requester_id, recipient_id";
    List<FriendRequest> requests = new ArrayList<>();
    try (PreparedStatement stmt = connection.prepareStatement(sql_get_requests)) {
      stmt.setInt(1, userId);
      try (ResultSet rs = stmt.executeQuery()) {
        while (rs.next()) {
          requests.add(new FriendRequest(rs.getInt("requester_id"), rs.getInt("recipient_id"),
              rs.getObject("requested_at", OffsetDateTime.class)));
        }
      }
    }
    return requests;
  }

  // Get all pending outgoing requests for the acting user
  public List<FriendRequest> getOutgoingRequests(int userId) throws SQLException {
    String sql_get_requests = "SELECT requester_id, recipient_id, requested_at FROM connection " +
        "WHERE requester_id = ? AND status = 'PENDING' ORDER BY requested_at, requester_id, recipient_id";
    List<FriendRequest> requests = new ArrayList<>();
    try (PreparedStatement stmt = connection.prepareStatement(sql_get_requests)) {
      stmt.setInt(1, userId);
      try (ResultSet rs = stmt.executeQuery()) {
        while (rs.next()) {
          requests.add(new FriendRequest(rs.getInt("requester_id"), rs.getInt("recipient_id"),
              rs.getObject("requested_at", OffsetDateTime.class)));
        }
      }
    }
    return requests;
  }
}
