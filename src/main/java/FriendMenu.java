import java.sql.SQLException;

class FriendMenu {
  private final User user;
  private final ConsoleIO io;

  FriendMenu(User user, ConsoleIO io) {
    this.user = user;
    this.io = io;
  }

  void show() throws SQLException {
    io.println("1. Add friend, 2. View friends, 3. Incoming requests, 4. Outgoing requests, 5. Accept, 6. Reject, 7. Remove friend, 0. Back");
    String choice = io.read("Choice");
    switch (choice) {
      case "1": io.result(user.makeRequest(user.findUser(io.read("Username")))); break;
      case "2":
        for (Friend friend : user.getFriends()) io.println(friend.userId + " | " + friend.username);
        break;
      case "3":
        for (FriendRequest request : user.getIncomingRequests())
          io.println("From user " + request.requesterId + " at " + request.requestedAt);
        break;
      case "4":
        for (FriendRequest request : user.getOutgoingRequests())
          io.println("To user " + request.recipientId + " at " + request.requestedAt);
        break;
      case "5": io.result(user.acceptRequest(user.findUser(io.read("Requester username")))); break;
      case "6": io.result(user.rejectRequest(user.findUser(io.read("Requester username")))); break;
      case "7": io.result(user.removeFriend(user.findUser(io.read("Friend username")))); break;
      case "0": break;
      default: io.println("Please enter a valid input");
    }
  }
}
