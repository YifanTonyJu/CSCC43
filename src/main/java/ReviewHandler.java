import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;

public class ReviewHandler {
  private final Connection connection;

  public ReviewHandler(Connection conn) {
    connection = conn;
  }

  /*
   * Add a review if the user has access and has not already reviewed this list
   * Returns -1 when access is denied, the list is missing, or a review already exists
   */
  public int createReview(int userId, int listId, String text) throws SQLException {
    checkText(text);
    String insertReviewSql =
        "INSERT INTO review (reviewer_id, list_id, review_text) "
            + "SELECT ?, l.list_id, ? FROM stocklist AS l WHERE l.list_id = ? AND "
            + StockListHandler.ACCESSIBLE
            + " ON CONFLICT (reviewer_id, list_id) DO NOTHING RETURNING review_id ";
    try (PreparedStatement statement = connection.prepareStatement(insertReviewSql)) {
      statement.setInt(1, userId);
      statement.setString(2, text);
      statement.setInt(3, listId);
      statement.setInt(4, userId);
      statement.setInt(5, userId);
      try (ResultSet rows = statement.executeQuery()) {
        return rows.next() ? rows.getInt("review_id") : -1;
      }
    }
  }

  /*
   * Only the author can edit a review, even if the list is no longer shared
   */
  public boolean editReview(int userId, int reviewId, String text) throws SQLException {
    checkText(text);
    String editReviewSql =
        "UPDATE review SET review_text = ?, updated_at = CURRENT_TIMESTAMP "
            + "WHERE review_id = ? AND reviewer_id = ?";
    try (PreparedStatement statement = connection.prepareStatement(editReviewSql)) {
      statement.setString(1, text);
      statement.setInt(2, reviewId);
      statement.setInt(3, userId);
      return statement.executeUpdate() == 1;
    }
  }

  /*
   * Delete a review
   */
  public boolean deleteReview(int userId, int reviewId) throws SQLException {
    String deleteReviewSql =
        "DELETE FROM review AS r WHERE review_id = ? AND (reviewer_id = ? "
            + "OR EXISTS (SELECT 1 FROM stocklist AS l WHERE l.list_id = r.list_id AND l.creator_id = ?))";
    try (PreparedStatement statement = connection.prepareStatement(deleteReviewSql)) {
      statement.setInt(1, reviewId);
      statement.setInt(2, userId);
      statement.setInt(3, userId);
      return statement.executeUpdate() == 1;
    }
  }

  List<Integer> getReviewedListIds(int userId) throws SQLException {
    String sql = "SELECT list_id FROM review WHERE reviewer_id = ? ORDER BY list_id";
    List<Integer> ids = new ArrayList<>();
    try (PreparedStatement statement = connection.prepareStatement(sql)) {
      statement.setInt(1, userId);
      try (ResultSet rows = statement.executeQuery()) {
        while (rows.next()) ids.add(rows.getInt("list_id"));
      }
    }
    return ids;
  }

  /*
   * Everyone can see public reviews. Only the author and list creator can see other reviews.
   */
  public List<Review> getVisibleReviews(int userId, int listId) throws SQLException {
    String getReviewsSql =
        "SELECT r.* FROM review AS r JOIN stocklist AS l ON l.list_id = r.list_id "
            + "WHERE r.list_id = ? AND (l.visibility = 'PUBLIC' OR r.reviewer_id = ? OR l.creator_id = ?) "
            + "ORDER BY r.created_at, r.review_id";
    List<Review> reviews = new ArrayList<>();
    try (PreparedStatement statement = connection.prepareStatement(getReviewsSql)) {
      statement.setInt(1, listId);
      statement.setInt(2, userId);
      statement.setInt(3, userId);
      try (ResultSet rows = statement.executeQuery()) {
        while (rows.next()) {
          reviews.add(new Review(rows.getInt("review_id"), rows.getInt("reviewer_id"), rows.getInt("list_id"),
              rows.getString("review_text"), rows.getObject("created_at", OffsetDateTime.class),
              rows.getObject("updated_at", OffsetDateTime.class)));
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
