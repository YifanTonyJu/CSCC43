import java.sql.*;
import java.time.LocalDate;
import java.util.List;
import java.math.BigDecimal;

public class User {
  private final Connection connection;
  private int userId;
  private String username;
  private final FriendshipHandler friends;
  private final StockListHandler lists;
  private final ReviewHandler reviews;
  private final StockHistoryHandler history;
  private final StockPredictionHandler predictions;
  private final PortfolioHandler portfolios;
  private final StockStatistics statistics;
  private final Stock stock;

  public User(Connection conn) {
    username = "";
    connection = conn;
    friends = new FriendshipHandler(conn);
    lists = new StockListHandler(conn);
    reviews = new ReviewHandler(conn);
    history = new StockHistoryHandler(conn);
    predictions = new StockPredictionHandler(conn);
    portfolios = new PortfolioHandler(conn);
    statistics = new StockStatistics(conn);
    stock = new Stock(conn);
  }

  // Sign in only after verifying the stored hash
  public boolean login(String name, String password) throws SQLException {
    logout();
    if (!connection.getAutoCommit()) throw new SQLException("Finish the current transaction before signing in");
    return getUser(name, password) == 0;
  }

  // Returns -1 if invalid username or password, 0 if found user
  private int getUser(String inputUsername, String inputPassword) throws SQLException {
    if(!isValidUser(inputUsername)) {
      return -1;
    }
    if(!isValidPassword(inputUsername, inputPassword)) {
      return -1;
    }
    setUsername(inputUsername);
    return 0;
  }

  private boolean isValidUser(String username) throws SQLException {
    String sql_get_username = "SELECT user_id FROM \"User\" WHERE username = ?";
    try (PreparedStatement stmt = connection.prepareStatement(sql_get_username)) {
      stmt.setString(1, username);
      ResultSet rs = stmt.executeQuery();
      return rs.next();
    }
  }

  private boolean isValidPassword(String username, String password) throws SQLException {
    String sql_get_password = "SELECT user_id, password_hash FROM \"User\" WHERE username = ?";
    try (PreparedStatement stmt = connection.prepareStatement(sql_get_password)) {
      stmt.setString(1, username);
      ResultSet rs = stmt.executeQuery();
      if (!rs.next() || !Passwords.matches(password, rs.getString("password_hash"))) return false;
      userId = rs.getInt("user_id");
      return true;
    }
  }

  // Create the account and default portfolio together, then sign in
  public boolean register(String name, String email, String password) throws SQLException {
    logout();
    if (name == null || name.isBlank() || email == null || email.isBlank() || !email.contains("@"))
      throw new IllegalArgumentException("Enter a username and email address");
    if (!connection.getAutoCommit()) throw new SQLException("Finish the current transaction before registering");
    String hash = Passwords.hash(password);
    connection.setAutoCommit(false);
    int id;
    try {
      String sql_add_user = "INSERT INTO \"User\" (username, email, password_hash) VALUES (?, ?, ?) RETURNING user_id";
      try (PreparedStatement stmt = connection.prepareStatement(sql_add_user)) {
        stmt.setString(1, name);
        stmt.setString(2, email);
        stmt.setString(3, hash);
        try (ResultSet rs = stmt.executeQuery()) {
          rs.next();
          id = rs.getInt(1);
        }
      }
      String sql_add_portfolio = "INSERT INTO portfolio (owner_id, name, cash_balance) VALUES (?, 'Default', 0)";
      try (PreparedStatement stmt = connection.prepareStatement(sql_add_portfolio)) {
        stmt.setInt(1, id);
        stmt.executeUpdate();
      }
      connection.commit();
    } catch (SQLException | RuntimeException e) {
      connection.rollback();
      if (e instanceof SQLException && "23505".equals(((SQLException)e).getSQLState())) return false;
      throw e;
    } finally {
      connection.setAutoCommit(true);
    }
    userId = id;
    username = name;
    return true;
  }

  public void logout() {
    userId = 0;
    username = "";
  }

  public boolean isSignedIn() {
    return userId != 0;
  }

  private void setUsername(String username) {
    this.username = username;
  }

  public String getUsername() {
    return this.username;
  }

  private int requireLogin() {
    if (!isSignedIn()) throw new SecurityException("Sign in first");
    return userId;
  }

  // Look up the other user, never the acting user
  public int findUser(String name) throws SQLException {
    requireLogin();
    try (PreparedStatement stmt = connection.prepareStatement("SELECT user_id FROM \"User\" WHERE username = ?")) {
      stmt.setString(1, name);
      try (ResultSet rs = stmt.executeQuery()) {
        if (!rs.next()) throw new IllegalArgumentException("User not found");
        return rs.getInt(1);
      }
    }
  }

  public boolean makeRequest(int recipientId) throws SQLException {
    return friends.makeRequest(requireLogin(), recipientId);
  }

  public boolean acceptRequest(int requesterId) throws SQLException {
    return friends.acceptRequest(requireLogin(), requesterId);
  }

  public boolean rejectRequest(int requesterId) throws SQLException {
    return friends.rejectRequest(requireLogin(), requesterId);
  }

  public boolean removeFriend(int friendId) throws SQLException {
    return friends.removeFriend(requireLogin(), friendId);
  }

  public List<Friend> getFriends() throws SQLException {
    return friends.getFriends(requireLogin());
  }

  public List<FriendRequest> getIncomingRequests() throws SQLException {
    return friends.getIncomingRequests(requireLogin());
  }

  public List<FriendRequest> getOutgoingRequests() throws SQLException {
    return friends.getOutgoingRequests(requireLogin());
  }

  public int createList(String name) throws SQLException {
    return lists.createList(requireLogin(), name);
  }

  public boolean deleteList(int listId) throws SQLException {
    return lists.deleteList(requireLogin(), listId);
  }

  public boolean addStock(int listId, String symbol, int shares) throws SQLException {
    return lists.addStock(requireLogin(), listId, symbol, shares);
  }

  public boolean updateShares(int listId, String symbol, int shares) throws SQLException {
    return lists.updateShares(requireLogin(), listId, symbol, shares);
  }

  public boolean removeStock(int listId, String symbol) throws SQLException {
    return lists.removeStock(requireLogin(), listId, symbol);
  }

  public boolean changeVisibility(int listId, Visibility visibility) throws SQLException {
    return lists.changeVisibility(requireLogin(), listId, visibility);
  }

  public boolean shareWithFriend(int listId, int friendId) throws SQLException {
    return lists.shareWithFriend(requireLogin(), listId, friendId);
  }

  public boolean revokeAccess(int listId, int friendId) throws SQLException {
    return lists.revokeAccess(requireLogin(), listId, friendId);
  }

  public List<StockList> getAccessibleLists() throws SQLException {
    return lists.getAccessibleLists(requireLogin());
  }

  public List<StockListItem> getContents(int listId) throws SQLException {
    return lists.getContents(requireLogin(), listId);
  }

  public boolean canAccess(int listId) throws SQLException {
    return lists.canAccess(requireLogin(), listId);
  }

  public List<String> getSymbols(int listId) throws SQLException {
    return lists.getSymbols(requireLogin(), listId);
  }

  public int createReview(int listId, String text) throws SQLException {
    return reviews.createReview(requireLogin(), listId, text);
  }

  public boolean editReview(int reviewId, String text) throws SQLException {
    return reviews.editReview(requireLogin(), reviewId, text);
  }

  public boolean deleteReview(int reviewId) throws SQLException {
    return reviews.deleteReview(requireLogin(), reviewId);
  }

  public List<Review> getVisibleReviews(int listId) throws SQLException {
    return reviews.getVisibleReviews(requireLogin(), listId);
  }

  public List<StockPrice> getClosingPrices(String symbol, LocalDate from, LocalDate to) throws SQLException {
    requireLogin();
    return history.getClosingPrices(symbol, from, to);
  }

  public List<StockPrice> getPortfolioClosingPrices(int portfolioId, String symbol, LocalDate from, LocalDate to) throws SQLException {
    return history.getPortfolioClosingPrices(requireLogin(), portfolioId, symbol, from, to);
  }

  public String plotHistory(String symbol, LocalDate from, LocalDate to) throws SQLException {
    requireLogin();
    return history.plotHistory(symbol, from, to);
  }

  public String plotPortfolioHistory(int portfolioId, String symbol, LocalDate from, LocalDate to) throws SQLException {
    return history.plotPortfolioHistory(requireLogin(), portfolioId, symbol, from, to);
  }

  public List<StockPrice> getActualPrices(String symbol, LocalDate from, LocalDate to) throws SQLException {
    requireLogin();
    return predictions.getActualPrices(symbol, from, to);
  }

  public List<StockPrice> predict(String symbol, LocalDate from, LocalDate to, int horizonDays) throws SQLException {
    requireLogin();
    return predictions.predict(symbol, from, to, horizonDays);
  }

  public List<StockPrice> predictForPortfolio(int portfolioId, String symbol, LocalDate from, LocalDate to, int horizonDays) throws SQLException {
    return predictions.predictForPortfolio(requireLogin(), portfolioId, symbol, from, to, horizonDays);
  }

  public String plotPrediction(String symbol, LocalDate from, LocalDate to, int horizonDays) throws SQLException {
    requireLogin();
    return predictions.plotPrediction(symbol, from, to, horizonDays);
  }

  public String plotPortfolioPrediction(int portfolioId, String symbol, LocalDate from, LocalDate to, int horizonDays) throws SQLException {
    return predictions.plotPortfolioPrediction(requireLogin(), portfolioId, symbol, from, to, horizonDays);
  }

  public List<Portfolio> getPortfolios() throws SQLException {
    return portfolios.getPortfolios(requireLogin());
  }

  public List<Holding> getHoldings(int id) throws SQLException {
    return portfolios.getHoldings(requireLogin(), id);
  }

  public int addPortfolio(String name) throws SQLException {
    return portfolios.addPortfolio(requireLogin(), name);
  }

  public boolean deletePortfolio(int id) throws SQLException {
    return portfolios.deletePortfolio(requireLogin(), id);
  }

  public boolean deposit(int id, BigDecimal amount) throws SQLException {
    return portfolios.deposit(requireLogin(), id, amount);
  }

  public boolean withdraw(int id, BigDecimal amount) throws SQLException {
    return portfolios.withdraw(requireLogin(), id, amount);
  }

  public boolean transfer(int from, int to, BigDecimal amount) throws SQLException {
    return portfolios.transfer(requireLogin(), from, to, amount);
  }

  public boolean buyStock(int id, String symbol, int shares) throws SQLException {
    return portfolios.buyStock(requireLogin(), id, symbol, shares);
  }

  public boolean sellStock(int id, String symbol, int shares) throws SQLException {
    return portfolios.sellStock(requireLogin(), id, symbol, shares);
  }

  public boolean addStockEntry(String symbol, LocalDate date, double open, double high, double low, double close, int volume) throws SQLException {
    requireLogin();
    return stock.addStockEntry(symbol, date, open, high, low, close, volume);
  }

  public PortfolioValuation getPortfolioValuation(int portfolioId) throws SQLException {
    return portfolios.getValuation(requireLogin(), portfolioId);
  }

  public StatisticsResult getListStatistics(int listId, LocalDate from, LocalDate to) throws SQLException {
    return statistics.getStatistics(lists.getSymbols(requireLogin(), listId), from, to);
  }

  public StatisticsResult getPortfolioStatistics(int portfolioId, LocalDate from, LocalDate to) throws SQLException {
    List<String> symbols = new java.util.ArrayList<>();
    for (Holding holding : portfolios.getHoldings(requireLogin(), portfolioId)) symbols.add(holding.symbol());
    return statistics.getStatistics(symbols, from, to);
  }
}
