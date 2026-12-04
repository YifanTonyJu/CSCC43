public class Review {
    public int reviewId;
    public int reviewerId;
    public int listId;
    public String text;
    public java.time.OffsetDateTime createdAt;
    public java.time.OffsetDateTime updatedAt;

    public Review(int reviewId, int reviewerId, int listId, String text, java.time.OffsetDateTime createdAt, java.time.OffsetDateTime updatedAt) {
        this.reviewId = reviewId;
        this.reviewerId = reviewerId;
        this.listId = listId;
        this.text = text;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }
}
