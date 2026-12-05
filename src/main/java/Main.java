import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.NoSuchElementException;
import java.util.Scanner;
import java.util.Set;
import java.io.Console;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.file.Path;
import java.time.format.DateTimeParseException;

public class Main {
  private final User user;
  private final ConsoleIO io;
  private final PortfolioMenu portfolioMenu;
  private final StockListMenu stockListMenu;
  private final FriendMenu friendMenu;
  private final StockMenu stockMenu;

  public Main(Connection conn, Scanner scanner, PrintStream out, Path plotDirectory) {
    this(conn, scanner, out, plotDirectory, null);
  }

  private Main(Connection conn, Scanner scanner, PrintStream out, Path plotDirectory, Console console) {
    user = new User(conn);
    io = new ConsoleIO(scanner, out, console);
    stockMenu = new StockMenu(user, io, plotDirectory);
    portfolioMenu = new PortfolioMenu(user, io, stockMenu);
    stockListMenu = new StockListMenu(user, io, stockMenu);
    friendMenu = new FriendMenu(user, io);
  }

  public static void main(String[] args) {
    String url = System.getenv("CSCC43_DB_URL");
    String name = System.getenv("CSCC43_DB_USER");
    String password = System.getenv("CSCC43_DB_PASSWORD");
    if (url == null || name == null || password == null) {
      System.err.println("Set CSCC43_DB_URL, CSCC43_DB_USER and CSCC43_DB_PASSWORD before starting");
      System.exit(1);
      return;
    }

    try (Connection connection = DriverManager.getConnection(url, name, password);
         Scanner scanner = new Scanner(System.in)) {
      new Main(connection, scanner, System.out, Path.of("plots"), System.console()).run();
    } catch (SQLException e) {
      System.err.println("Database connection failed: " + e.getSQLState());
      System.exit(1);
    }
  }

  public void run() {
    io.println("Stock Social Network");
    while (true) {
      try {
        if (!user.isSignedIn()) {
          signInMenu();
          continue;
        }
        io.println("Signed in as " + user.getUsername());
        io.println("1. Portfolio\n"
            + "2. Stock lists\n"
            + "3. Friends\n"
            + "4. Add stock entry\n"
            + "5. History\n"
            + "6. Predictions\n"
            + "logout. Logout\n"
            + "exit. Exit");
        switch (io.read("Choice")) {
          case "1": portfolioMenu.show(); break;
          case "2": stockListMenu.show(); break;
          case "3": friendMenu.show(); break;
          case "4": stockMenu.stockEntry(); break;
          case "5": stockMenu.prices(false, null); break;
          case "6": stockMenu.prices(true, null); break;
          default: io.println("Please enter a valid input");
        }
      } catch (ConsoleIO.LoggedOut e) {
        user.logout();
        io.println("Logged out");
      } catch (NoSuchElementException e) {
        user.logout();
        io.println("Goodbye");
        return;
      } catch (IllegalArgumentException | DateTimeParseException e) {
        io.println("Invalid input: " + e.getMessage());
      } catch (SecurityException e) {
        io.println("Not allowed: " + e.getMessage());
      } catch (TradeCommittedException e) {
        io.println(e.getMessage());
        return;
      } catch (SQLException e) {
        io.println("Database operation failed: " + e.getSQLState());
      } catch (IOException e) {
        io.println("Could not save plot: " + e.getMessage());
      }
    }
  }

  private void signInMenu() throws SQLException {
    io.println("1. Sign in\n"
        + "2. Register\n"
        + "exit. Exit");
    String choice = io.read("Choice");
    if (choice.equals("1")) {
      String name = io.readUsername("Username");
      io.println(user.login(name, io.readPassword()) ? "Signed in" : "Invalid username or password");
    } else if (choice.equals("2")) {
      String name = io.readUsername("Username");
      String email = io.read("Email");
      io.println(user.register(name, email, io.readPassword()) ?
          "Registered and signed in" : "Username or email already exists");
    } else {
      io.println("Please enter a valid input");
    }
  }
}
