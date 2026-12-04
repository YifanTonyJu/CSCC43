import java.sql.*;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;

public class ReviewHandler {
  private final Connection connection;

  public ReviewHandler(Connection conn) {
    connection = conn;
  }

  // Add a review if the user has access and has not already reviewed this list
  // Returns -1 when access is denied, the list is missing, or a review already exists
  public int createReview(int userId, int listId, String text) throws SQLException {
    checkText(text);
    String sql_insert_review = "INSERT INTO review (reviewer_id, list_id, review_text) " +
        "SELECT ?, l.list_id, ? FROM stocklist AS l WHERE l.list_id = ? AND (l.creator_id = ? OR l.visibility = 'PUBLIC' OR (l.visibility = 'SHARED' AND EXISTS ( " +
        "SELECT 1 FROM stocklistaccess AS a JOIN connection AS c " +
        "ON (c.requester_id = l.creator_id AND c.recipient_id = a.user_id) " +
        "OR (c.recipient_id = l.creator_id AND c.requester_id = a.user_id) " +
        "WHERE a.list_id = l.list_id AND a.user_id = ? AND c.status = 'FRIENDS'))) " +
        "ON CONFLICT (reviewer_id, list_id) DO NOTHING RETURNING review_id ";
    try (PreparedStatement stmt = connection.prepareStatement(sql_insert_review)) {
      stmt.setInt(1, userId);
      stmt.setString(2, text);
      stmt.setInt(3, listId);
      stmt.setInt(4, userId);
      stmt.setInt(5, userId);
      ResultSet rs = stmt.executeQuery();
      int newReviewId = -1;
      if (rs.next()) {
        newReviewId = rs.getInt("review_id");
      }
      return newReviewId;
    }
  }

  // Only the author can edit a review, even if the list is no longer shared
  public boolean editReview(int userId, int reviewId, String text) throws SQLException {
    checkText(text);
    String sql_edit_review = "UPDATE review SET review_text = ?, updated_at = CURRENT_TIMESTAMP " +
        "WHERE review_id = ? AND reviewer_id = ?";
    try (PreparedStatement stmt = connection.prepareStatement(sql_edit_review)) {
      stmt.setString(1, text);
      stmt.setInt(2, reviewId);
      stmt.setInt(3, userId);
      return stmt.executeUpdate() == 1;
    }
  }

  // Delete a review
  public boolean deleteReview(int userId, int reviewId) throws SQLException {
    String sql_delete_review = "DELETE FROM review AS r WHERE review_id = ? AND (reviewer_id = ? " +
        "OR EXISTS (SELECT 1 FROM stocklist AS l WHERE l.list_id = r.list_id AND l.creator_id = ?))";
    try (PreparedStatement stmt = connection.prepareStatement(sql_delete_review)) {
      stmt.setInt(1, reviewId);
      stmt.setInt(2, userId);
      stmt.setInt(3, userId);
      return stmt.executeUpdate() == 1;
    }
  }

  // Public reviews are visible to all; other reviews only to their author and list creator
  public List<Review> getVisibleReviews(int userId, int listId) throws SQLException {
    String sql_get_reviews = "SELECT r.* FROM review AS r JOIN stocklist AS l ON l.list_id = r.list_id " +
        "WHERE r.list_id = ? AND (l.visibility = 'PUBLIC' OR r.reviewer_id = ? OR l.creator_id = ?) " +
        "ORDER BY r.created_at, r.review_id";
    List<Review> reviews = new ArrayList<>();
    try (PreparedStatement stmt = connection.prepareStatement(sql_get_reviews)) {
      stmt.setInt(1, listId);
      stmt.setInt(2, userId);
      stmt.setInt(3, userId);
      try (ResultSet rs = stmt.executeQuery()) {
        while (rs.next()) {
          reviews.add(new Review(rs.getInt("review_id"), rs.getInt("reviewer_id"), rs.getInt("list_id"),
              rs.getString("review_text"), rs.getObject("created_at", OffsetDateTime.class),
              rs.getObject("updated_at", OffsetDateTime.class)));
        }
      }
    }
    return reviews;
  }

  private void checkText(String text) {
    if (text == null || text.codePointCount(0, text.length()) > 4000)
      throw new IllegalArgumentException("Review must contain at most 4000 characters");
  }
}
