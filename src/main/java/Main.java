import java.sql.*;
import java.util.*;
import java.io.*;
import java.nio.file.*;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.math.BigDecimal;

public class Main {
  private final User user;
  private final Scanner scanner;
  private final PrintStream out;
  private final Path plotDirectory;
  private final Console console;

  public Main(Connection conn, Scanner scanner, PrintStream out, Path plotDirectory) {
    this(conn, scanner, out, plotDirectory, null);
  }

  private Main(Connection conn, Scanner scanner, PrintStream out, Path plotDirectory, Console console) {
    user = new User(conn);
    this.scanner = scanner;
    this.out = out;
    this.plotDirectory = plotDirectory;
    this.console = console;
  }

  public static void main(String[] args) {

    Connection conn = null;
    Scanner scanner = null;
    String url = System.getenv("CSCC43_DB_URL");
    String name = System.getenv("CSCC43_DB_USER");
    String password = System.getenv("CSCC43_DB_PASSWORD");
    if (url == null || name == null || password == null) {
      System.err.println("Set CSCC43_DB_URL, CSCC43_DB_USER and CSCC43_DB_PASSWORD before starting");
      System.exit(1);
      return;
    }

    try {
      //
      // Register the PostgreSQL driver
      //
      //
      Class.forName("org.postgresql.Driver");

      //
      // Connect to the database
      //
      //
      conn = DriverManager.getConnection(url, name, password);

      //Going to set up command line interface for user here
      scanner = new Scanner(System.in);
      new Main(conn, scanner, System.out, Path.of("plots"), System.console()).run();
    } catch (SQLException e) {
      System.err.println("Database connection failed: " + e.getSQLState());
      System.exit(1);
    } catch (ClassNotFoundException e) {
      System.err.println("PostgreSQL driver not found");
      System.exit(1);
    } finally {
      try {
        if (scanner != null) scanner.close();
        if (conn != null) conn.close();
      } catch (SQLException e) {
        System.err.println("Database connection failed: " + e.getSQLState());
        System.exit(1);
      }
    }
  }

  //user authentication loop
  public void run() {
    out.println("Stock Social Network");
    String user_input = "";
    boolean signed_in = user.isSignedIn();
    while(!user_input.equals("exit")) {
      try {
        if (!signed_in) {
          //User authentication, 1: signin, 2: register
          out.println("1. Sign in, 2. Register, exit. Exit");
          user_input = read("Choice");
          if (user_input.equals("1")) {
            String name = read("Username");
            if(user.login(name, readPassword())) signed_in = true;
            out.println(signed_in ? "Signed in" : "Invalid username or password");
          } else if (user_input.equals("2")) {
            String name = read("Username");
            String email = read("Email");
            signed_in = user.register(name, email, readPassword());
            out.println(signed_in ?
            "Registered and signed in" : "Username or email already exists");
          } else out.println("Please enter a valid input");
        } else {
          out.println("Signed in as " + user.getUsername());
          out.println("1. Portfolio, 2. Stock lists, 3. Friends, 4. Add stock entry, 5. History, 6. Predictions, logout. Logout, exit. Exit");
          user_input = read("Choice");
          switch(user_input) {
            case "1": {
              for (Portfolio portfolio : user.getPortfolios())
              out.println(portfolio.portfolioId() + " | " + portfolio.name() + " | cash " + portfolio.cashBalance());
              out.println("1. Create, 2. View, 3. Delete, 4. Deposit, 5. Withdraw, 6. Buy, 7. Sell, 8. Transfer, 9. Holding history, 10. Holding prediction, 11. Statistics, 0. Back");
              user_input = read("Choice");
              if (user_input.equals("0")) break;
              if (user_input.equals("1")) {
                out.println("Created portfolio " + user.addPortfolio(read("Portfolio name")));
                break;
              }
              if (!Set.of("2","3","4","5","6","7","8","9","10","11").contains(user_input)) {
                out.println("Please enter a valid input");
                break;
              }
              int id = Integer.parseInt(read("Portfolio id").trim());
              switch(user_input) {
                case "2":
                List<Holding> holdings = user.getHoldings(id);
                BigDecimal total = BigDecimal.ZERO;
                for (Portfolio portfolio : user.getPortfolios()) if (portfolio.portfolioId() == id) total = portfolio.cashBalance();
                boolean complete = true;
                for (Holding holding : holdings) {
                  out.println(holding.symbol() + " | shares " + holding.shares() + " | last close " + holding.latestClose().orElse(null));
                  if (holding.latestClose().isEmpty()) complete = false;
                  else total = total.add(holding.marketValue().orElseThrow());
                }
                out.println((complete ? "Total value: " : "Known value (some prices missing): ") + total);
                break;
                case "3": result(user.deletePortfolio(id)); break;
                case "4": result(user.deposit(id, new BigDecimal(read("Amount").trim()))); break;
                case "5": result(user.withdraw(id, new BigDecimal(read("Amount").trim()))); break;
                case "6": result(user.buyStock(id, read("Symbol"), Integer.parseInt(read("Shares").trim()))); break;
                case "7": result(user.sellStock(id, read("Symbol"), Integer.parseInt(read("Shares").trim()))); break;
                case "8": result(user.transfer(id, Integer.parseInt(read("Destination portfolio id").trim()), new BigDecimal(read("Amount").trim()))); break;
                case "9": prices(false, id); break;
                case "10": prices(true, id); break;
                case "11": statistics(id, true); break;
                default: out.println("Please enter a valid input");
              }
              break;
            }
            case "2": {
              for (StockList list : user.getAccessibleLists())
              out.println(list.listId + " | " + list.name + " | " + list.visibility + " | creator " + list.creatorId);
              out.println("1. Create list, 2. View contents, 3. Delete list, 4. Add stock, 5. Update quantity, 6. Remove stock, 7. Visibility, 8. Share, 9. Unshare, 10. Reviews, 11. Statistics, 0. Back");
              user_input = read("Choice");
              if (user_input.equals("0")) break;
              if (user_input.equals("1")) {
                out.println("Created list " + user.createList(read("List name")));
                break;
              }
              if (!Set.of("2","3","4","5","6","7","8","9","10","11").contains(user_input)) {
                out.println("Please enter a valid input");
                break;
              }
              int id = Integer.parseInt(read("List id").trim());
              switch(user_input) {
                case "2":
                for (StockListItem item : user.getContents(id)) out.println(item.symbol + " | shares " + item.shares);
                break;
                case "3": result(user.deleteList(id)); break;
                case "4": result(user.addStock(id, read("Symbol"), Integer.parseInt(read("Shares").trim()))); break;
                case "5": result(user.updateShares(id, read("Symbol"), Integer.parseInt(read("Shares").trim()))); break;
                case "6": result(user.removeStock(id, read("Symbol"))); break;
                case "7": result(user.changeVisibility(id, Visibility.valueOf(read("PRIVATE, SHARED or PUBLIC").toUpperCase(Locale.ROOT)))); break;
                case "8":
                result(user.shareWithFriend(id, user.findUser(read("Friend username"))));
                out.println("Sharing permissions take effect when the list visibility is SHARED");
                break;
                case "9": result(user.revokeAccess(id, user.findUser(read("Username")))); break;
                case "11": statistics(id, false); break;
                case "10": {
                  for (Review review : user.getVisibleReviews(id))
                  out.println(review.reviewId + " | author " + review.reviewerId + " | " + review.text);
                  out.println("1. Add review, 2. Edit review, 3. Delete review, 0. Back");
                  user_input = read("Choice");
                  switch(user_input) {
                    case "1":
                    int reviewId = user.createReview(id, read("Review text"));
                    out.println(reviewId < 0 ? "Review not created: no access or already reviewed" : "Created review " + reviewId);
                    break;
                    case "2": result(user.editReview(Integer.parseInt(read("Review id").trim()), read("Review text"))); break;
                    case "3": result(user.deleteReview(Integer.parseInt(read("Review id").trim()))); break;
                    case "0": break;
                    default: out.println("Please enter a valid input");
                  }
                  break;
                }
                default: out.println("Please enter a valid input");
              }
              break;
            }
            case "3": {
              out.println("1. Add friend, 2. View friends, 3. Incoming requests, 4. Outgoing requests, 5. Accept, 6. Reject, 7. Remove friend, 0. Back");
              user_input = read("Choice");
              switch(user_input) {
                case "1": result(user.makeRequest(user.findUser(read("Username")))); break;
                case "2":
                for (Friend friend : user.getFriends()) out.println(friend.userId + " | " + friend.username);
                break;
                case "3":
                for (FriendRequest request : user.getIncomingRequests())
                out.println("From user " + request.requesterId + " at " + request.requestedAt);
                break;
                case "4":
                for (FriendRequest request : user.getOutgoingRequests())
                out.println("To user " + request.recipientId + " at " + request.requestedAt);
                break;
                case "5": result(user.acceptRequest(user.findUser(read("Requester username")))); break;
                case "6": result(user.rejectRequest(user.findUser(read("Requester username")))); break;
                case "7": result(user.removeFriend(user.findUser(read("Friend username")))); break;
                case "0": break;
                default: out.println("Please enter a valid input");
              }
              break;
            }
            case "4": {
              String symbol = read("Symbol");
              LocalDate date = LocalDate.parse(read("Date yyyy-mm-dd"));
              double open = Double.parseDouble(read("Open"));
              double high = Double.parseDouble(read("High"));
              double low = Double.parseDouble(read("Low"));
              double close = Double.parseDouble(read("Close"));
              result(user.addStockEntry(symbol, date, open, high, low, close, Integer.parseInt(read("Volume").trim())));
              break;
            }
            case "5": prices(false, null); break;
            case "6": prices(true, null); break;
            default: out.println("Please enter a valid input");
          }
        }
      } catch (LoggedOut e) {
        signed_in = false;
        user.logout();
        out.println("Logged out");
      } catch (NoSuchElementException e) {
        user.logout();
        out.println("Goodbye");
        return;
      } catch (IllegalArgumentException | DateTimeParseException e) {
        out.println("Invalid input: " + e.getMessage());
      } catch (SecurityException e) {
        out.println("Not allowed: " + e.getMessage());
      } catch (TradeCommittedException e) {
        out.println(e.getMessage());
        return;
      } catch (SQLException e) {
        out.println("Database operation failed: " + e.getSQLState());
      } catch (IOException e) {
        out.println("Could not save plot: " + e.getMessage());
      }
    }
  }

  private void statistics(int id, boolean portfolio) throws SQLException {
    LocalDate from = LocalDate.parse(read("From yyyy-mm-dd"));
    LocalDate to = LocalDate.parse(read("To yyyy-mm-dd"));
    StatisticsResult result = portfolio
        ? user.getPortfolioStatistics(id, from, to) : user.getListStatistics(id, from, to);
    for (StockResult stock : result.stocks())
      out.println(stock.symbol() + " | CV " + stock.coefficientOfVariation() + " | Beta " + stock.beta());
    for (PairResult pair : result.pairs())
      out.println(pair.first() + " / " + pair.second() + " | covariance " + pair.covariance() + " | correlation " + pair.correlation());
  }

  private void prices(boolean predict, Integer portfolio) throws SQLException, IOException {
    String symbol = read("Symbol");
    LocalDate from = LocalDate.parse(read("From yyyy-mm-dd"));
    LocalDate to = LocalDate.parse(read("To yyyy-mm-dd"));
    List<StockPrice> prices;
    String svg;
    if (predict) {
      int horizon = Integer.parseInt(read("Prediction days").trim());
      if (portfolio == null) {
        prices = user.predict(symbol, from, to, horizon);
        svg = user.plotPrediction(symbol, from, to, horizon);
      } else {
        prices = user.predictForPortfolio(portfolio, symbol, from, to, horizon);
        svg = user.plotPortfolioPrediction(portfolio, symbol, from, to, horizon);
      }
    } else if (portfolio == null) {
      prices = user.getClosingPrices(symbol, from, to);
      svg = user.plotHistory(symbol, from, to);
    } else {
      prices = user.getPortfolioClosingPrices(portfolio, symbol, from, to);
      svg = user.plotPortfolioHistory(portfolio, symbol, from, to);
    }
    for (StockPrice price : prices) out.println(price.date + " | " + price.close);
    Files.createDirectories(plotDirectory);
    Path file = Files.createTempFile(plotDirectory, predict ? "prediction-" : "history-", ".svg");
    Files.writeString(file, svg);
    out.println("Plot saved: " + file.toAbsolutePath());
  }

  private String read(String prompt) {
    out.println(prompt + ":");
    String value = scanner.nextLine();
    if (value.equals("exit")) throw new NoSuchElementException();
    if (value.equals("logout")) throw new LoggedOut();
    return value;
  }

  private String readPassword() {
    if (console == null) return read("Password");
    char[] password = console.readPassword("Password: ");
    if (password == null) throw new NoSuchElementException();
    try { return new String(password); }
    finally { Arrays.fill(password, '\0'); }
  }

  private void result(boolean success) {
    out.println(success ? "Done" : "No change: check permissions, current state or available funds");
  }

  private static class LoggedOut extends RuntimeException {}
}
