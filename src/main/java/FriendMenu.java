import java.sql.SQLException;

class FriendMenu {
  private final User user;
  private final ConsoleIO io;

  FriendMenu(User user, ConsoleIO io) {
    this.user = user;
    this.io = io;
  }

  void show() throws SQLException {
    io.println("1. Add friend\n"
        + "2. View friends\n"
        + "3. Incoming requests\n"
        + "4. Outgoing requests\n"
        + "5. Accept\n"
        + "6. Reject\n"
        + "7. Remove friend\n"
        + "0. Back");
    String choice = io.read("Choice");
    switch (choice) {
      case "1": io.result(user.makeRequest(user.findUser(io.readUsername("Username")))); break;
      case "2":
        for (Friend friend : user.getFriends()) io.println(friend.userId + " | " + friend.username);
        break;
      case "3":
        for (FriendRequest request : user.getIncomingRequests())
          io.println("From user " + request.otherUsername + " (ID " + request.requesterId
              + ") at " + request.requestedAt);
        break;
      case "4":
        for (FriendRequest request : user.getOutgoingRequests())
          io.println("To user " + request.otherUsername + " (ID " + request.recipientId
              + ") at " + request.requestedAt);
        break;
      case "5": io.result(user.acceptRequest(user.findUser(io.readUsername("Requester username")))); break;
      case "6": io.result(user.rejectRequest(user.findUser(io.readUsername("Requester username")))); break;
      case "7": io.result(user.removeFriend(user.findUser(io.readUsername("Friend username")))); break;
      case "0": break;
      default: io.println("Please enter a valid input");
    }
  }
}
