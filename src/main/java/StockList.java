public class StockList {
    public int listId;
    public int creatorId;
    public String name;
    public Visibility visibility;

    public StockList(int listId, int creatorId, String name, Visibility visibility) {
        this.listId = listId;
        this.creatorId = creatorId;
        this.name = name;
        this.visibility = visibility;
    }
}
