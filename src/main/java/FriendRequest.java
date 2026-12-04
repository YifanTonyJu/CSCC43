public class FriendRequest {
    public int requesterId;
    public int recipientId;
    public java.time.OffsetDateTime requestedAt;

    public FriendRequest(int requesterId, int recipientId, java.time.OffsetDateTime requestedAt) {
        this.requesterId = requesterId;
        this.recipientId = recipientId;
        this.requestedAt = requestedAt;
    }
}
