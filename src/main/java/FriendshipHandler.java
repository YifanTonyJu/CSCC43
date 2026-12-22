import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;

public class FriendshipHandler {
  private final Connection connection;

  public FriendshipHandler(Connection conn) {
    connection = conn;
  }

  /*
   * Send a friend request, or reuse an old rejected/deleted request
   */
  public boolean makeRequest(int senderId, int recipientId) throws SQLException {
    if (senderId == recipientId) return false;
    try (Transaction transaction = new Transaction(connection)) {
      String insertSql =
          "INSERT INTO connection (requester_id, recipient_id, status) "
              + "VALUES (?, ?, 'PENDING') ON CONFLICT DO NOTHING";
      boolean sent;
      try (PreparedStatement statement = connection.prepareStatement(insertSql)) {
        statement.setInt(1, senderId);
        statement.setInt(2, recipientId);
        sent = statement.executeUpdate() == 1;
      }

      if (!sent) {
        // UPDATE locks the pair and rechecks the cooldown after a concurrent resend.
        String resendSql =
            "UPDATE connection SET requester_id = ?, recipient_id = ?, status = 'PENDING', "
                + "requested_at = CURRENT_TIMESTAMP, resolved_at = NULL, updated_at = CURRENT_TIMESTAMP "
                + "WHERE ((requester_id = ? AND recipient_id = ?) OR (requester_id = ? AND recipient_id = ?)) "
                + "AND status IN ('REJECTED', 'DELETED') "
                + "AND resolved_at <= CURRENT_TIMESTAMP - INTERVAL '5 minutes'";
        try (PreparedStatement statement = connection.prepareStatement(resendSql)) {
          statement.setInt(1, senderId);
          statement.setInt(2, recipientId);
          statement.setInt(3, senderId);
          statement.setInt(4, recipientId);
          statement.setInt(5, recipientId);
          statement.setInt(6, senderId);
          sent = statement.executeUpdate() == 1;
        }
      }
      transaction.commit();
      return sent;
    }
  }

  /*
   * Accept a pending request addressed to this user
   */
  public boolean acceptRequest(int userId, int requesterId) throws SQLException {
    String updateRequestSql =
        "UPDATE connection SET status = 'FRIENDS', resolved_at = CURRENT_TIMESTAMP, "
            + "updated_at = CURRENT_TIMESTAMP WHERE requester_id = ? AND recipient_id = ? "
            + "AND status = 'PENDING'";
    try (PreparedStatement statement = connection.prepareStatement(updateRequestSql)) {
      statement.setInt(1, requesterId);
      statement.setInt(2, userId);
      return statement.executeUpdate() == 1;
    }
  }

  /*
   * Reject a pending request addressed to this user
   */
  public boolean rejectRequest(int userId, int requesterId) throws SQLException {
    String updateRequestSql =
        "UPDATE connection SET status = 'REJECTED', resolved_at = CURRENT_TIMESTAMP, "
            + "updated_at = CURRENT_TIMESTAMP WHERE requester_id = ? AND recipient_id = ? "
            + "AND status = 'PENDING'";
    try (PreparedStatement statement = connection.prepareStatement(updateRequestSql)) {
      statement.setInt(1, requesterId);
      statement.setInt(2, userId);
      return statement.executeUpdate() == 1;
    }
  }

  /*
   * Remove a friend and all sharing permissions between the two users
   */
  public boolean removeFriend(int userId, int friendId) throws SQLException {
    try (Transaction transaction = new Transaction(connection)) {
      // This update locks the friendship row until the transaction ends
      String removeFriendSql =
          "UPDATE connection SET status = 'DELETED', resolved_at = CURRENT_TIMESTAMP, "
              + "updated_at = CURRENT_TIMESTAMP WHERE status = 'FRIENDS' AND "
              + "((requester_id = ? AND recipient_id = ?) OR (requester_id = ? AND recipient_id = ?))";
      boolean result;
      try (PreparedStatement statement = connection.prepareStatement(removeFriendSql)) {
        statement.setInt(1, userId);
        statement.setInt(2, friendId);
        statement.setInt(3, friendId);
        statement.setInt(4, userId);
        result = statement.executeUpdate() == 1;
      }

      if (result) {
        // Delete grants in both directions, including lists currently private or public
        String deleteSharingSql =
            "DELETE FROM stocklistaccess WHERE "
                + "(list_id IN (SELECT list_id FROM stocklist WHERE creator_id = ?) AND user_id = ?) OR "
                + "(list_id IN (SELECT list_id FROM stocklist WHERE creator_id = ?) AND user_id = ?)";
        try (PreparedStatement statement = connection.prepareStatement(deleteSharingSql)) {
          statement.setInt(1, userId);
          statement.setInt(2, friendId);
          statement.setInt(3, friendId);
          statement.setInt(4, userId);
          statement.executeUpdate();
        }
      }
      transaction.commit();
      return result;
    }
  }

  /*
   * Get all friends of the acting user
   */
  public List<Friend> getFriends(int userId) throws SQLException {
    String getFriendsSql =
        "SELECT user_id, username FROM \"User\" WHERE user_id IN ("
            + "(SELECT recipient_id AS friend_id FROM connection WHERE requester_id = ? "
            + "AND status = 'FRIENDS') UNION "
            + "(SELECT requester_id AS friend_id FROM connection WHERE recipient_id = ? "
            + "AND status = 'FRIENDS')) ORDER BY user_id";
    List<Friend> friends = new ArrayList<>();
    try (PreparedStatement statement = connection.prepareStatement(getFriendsSql)) {
      statement.setInt(1, userId);
      statement.setInt(2, userId);
      try (ResultSet rows = statement.executeQuery()) {
        while (rows.next()) friends.add(new Friend(rows.getInt("user_id"), rows.getString("username")));
      }
    }
    return friends;
  }

  /*
   * Get all pending incoming requests for the acting user
   */
  public List<FriendRequest> getIncomingRequests(int userId) throws SQLException {
    String getRequestsSql =
        "SELECT c.requester_id, c.recipient_id, c.requested_at, u.username "
            + "FROM connection c JOIN \"User\" u ON u.user_id = c.requester_id "
            + "WHERE c.recipient_id = ? AND c.status = 'PENDING' "
            + "ORDER BY c.requested_at, c.requester_id, c.recipient_id";
    return getRequests(userId, getRequestsSql);
  }

  /*
   * Get all pending outgoing requests for the acting user
   */
  public List<FriendRequest> getOutgoingRequests(int userId) throws SQLException {
    String getRequestsSql =
        "SELECT c.requester_id, c.recipient_id, c.requested_at, u.username "
            + "FROM connection c JOIN \"User\" u ON u.user_id = c.recipient_id "
            + "WHERE c.requester_id = ? AND c.status = 'PENDING' "
            + "ORDER BY c.requested_at, c.requester_id, c.recipient_id";
    return getRequests(userId, getRequestsSql);
  }

  private List<FriendRequest> getRequests(int userId, String sql) throws SQLException {
    List<FriendRequest> requests = new ArrayList<>();
    try (PreparedStatement statement = connection.prepareStatement(sql)) {
      statement.setInt(1, userId);
      try (ResultSet rows = statement.executeQuery()) {
        while (rows.next()) {
          requests.add(new FriendRequest(rows.getInt("requester_id"), rows.getInt("recipient_id"),
              rows.getString("username"), rows.getObject("requested_at", OffsetDateTime.class)));
        }
      }
    }
    return requests;
  }
}
