import java.time.OffsetDateTime;

public class FriendRequest {
  public int requesterId;
  public int recipientId;
  // The requester for incoming requests, or the recipient for outgoing requests.
  public String otherUsername;
  public OffsetDateTime requestedAt;

  public FriendRequest(
      int requesterId, int recipientId, String otherUsername, OffsetDateTime requestedAt) {
    this.requesterId = requesterId;
    this.recipientId = recipientId;
    this.otherUsername = otherUsername;
    this.requestedAt = requestedAt;
  }
}
