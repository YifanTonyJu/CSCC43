import java.sql.SQLException;
import java.util.List;
import java.util.Locale;
import java.util.Set;

class StockListMenu {
  private final User user;
  private final ConsoleIO io;
  private final StockMenu stockMenu;

  StockListMenu(User user, ConsoleIO io, StockMenu stockMenu) {
    this.user = user;
    this.io = io;
    this.stockMenu = stockMenu;
  }

  void show() throws SQLException {
    for (StockList list : user.getAccessibleLists())
      io.println(list.listId + " | " + list.name + " | " + list.visibility + " | creator " + list.creatorId);
    io.println("1. Create list\n"
        + "2. View contents\n"
        + "3. Delete list\n"
        + "4. Add stock\n"
        + "5. Update quantity\n"
        + "6. Remove stock\n"
        + "7. Visibility\n"
        + "8. Share\n"
        + "9. Unshare\n"
        + "10. Reviews\n"
        + "11. Statistics\n"
        + "0. Back");
    String choice = io.read("Choice");
    if (choice.equals("0")) return;
    if (choice.equals("1")) {
      io.println("Created list " + user.createList(io.read("List name")));
      return;
    }
    if (!Set.of("2","3","4","5","6","7","8","9","10","11").contains(choice)) {
      io.println("Please enter a valid input");
      return;
    }
    if (choice.equals("10")) {
      List<Integer> reviewed = user.getReviewedListIds();
      if (!reviewed.isEmpty()) io.println("List IDs you have reviewed: " + reviewed);
    }
    int id = Integer.parseInt(io.read("List id").trim());
    switch (choice) {
      case "2":
        for (StockListItem item : user.getContents(id)) io.println(item.symbol + " | shares " + item.shares);
        break;
      case "3": io.result(user.deleteList(id)); break;
      case "4": io.result(user.addStock(id, io.read("Symbol"), Integer.parseInt(io.read("Shares").trim()))); break;
      case "5": io.result(user.updateShares(id, io.read("Symbol"), Integer.parseInt(io.read("Shares").trim()))); break;
      case "6": io.result(user.removeStock(id, io.read("Symbol"))); break;
      case "7": io.result(user.changeVisibility(id, Visibility.valueOf(io.read("PRIVATE, SHARED or PUBLIC").toUpperCase(Locale.ROOT)))); break;
      case "8":
        io.result(user.shareWithFriend(id, user.findUser(io.readUsername("Friend username"))));
        io.println("Sharing permissions take effect when the list visibility is SHARED");
        break;
      case "9":
        List<String> usernames = user.getSharingUsernames(id);
        if (usernames.isEmpty()) {
          io.println("No sharing grants for this list");
          break;
        }
        io.println("Sharing grants:");
        for (String username : usernames) io.println(username);
        io.result(user.revokeAccess(id, user.findUser(io.readUsername("Username to unshare"))));
        break;
      case "11": stockMenu.statistics(id, false); break;
      case "10": reviewMenu(id); break;
      default: io.println("Please enter a valid input");
    }
  }

  private void reviewMenu(int id) throws SQLException {
    for (Review review : user.getVisibleReviews(id))
      io.println(review.reviewId + " | author " + review.reviewerId + " | " + review.text);
    io.println("1. Add review\n"
        + "2. Edit review\n"
        + "3. Delete review\n"
        + "0. Back");
    String choice = io.read("Choice");
    switch (choice) {
      case "1":
        int reviewId = user.createReview(id, io.read("Review text"));
        io.println(reviewId < 0 ? "Review not created: no access or already reviewed" : "Created review " + reviewId);
        break;
      case "2": io.result(user.editReview(Integer.parseInt(io.read("Review id").trim()), io.read("Review text"))); break;
      case "3": io.result(user.deleteReview(Integer.parseInt(io.read("Review id").trim()))); break;
      case "0": break;
      default: io.println("Please enter a valid input");
    }
  }
}
