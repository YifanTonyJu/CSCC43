import java.sql.SQLException;
import java.io.IOException;
import java.math.BigDecimal;
import java.util.Set;

class PortfolioMenu {
  private final User user;
  private final ConsoleIO io;
  private final StockMenu stockMenu;

  PortfolioMenu(User user, ConsoleIO io, StockMenu stockMenu) {
    this.user = user;
    this.io = io;
    this.stockMenu = stockMenu;
  }

  void show() throws SQLException, IOException {
    for (Portfolio portfolio : user.getPortfolios())
      io.println(portfolio.portfolioId() + " | " + portfolio.name() + " | cash " + portfolio.cashBalance());
    io.println("1. Create\n"
        + "2. View\n"
        + "3. Delete\n"
        + "4. Deposit\n"
        + "5. Withdraw\n"
        + "6. Buy\n"
        + "7. Sell\n"
        + "8. Transfer\n"
        + "9. Holding history\n"
        + "10. Holding prediction\n"
        + "11. Statistics\n"
        + "0. Back");
    String choice = io.read("Choice");
    if (choice.equals("0")) return;
    if (choice.equals("1")) {
      io.println("Created portfolio " + user.addPortfolio(io.read("Portfolio name")));
      return;
    }
    if (!Set.of("2","3","4","5","6","7","8","9","10","11").contains(choice)) {
      io.println("Please enter a valid input");
      return;
    }
    int id = Integer.parseInt(io.read("Portfolio id").trim());
    switch (choice) {
      case "2":
        PortfolioValuation valuation = user.getPortfolioValuation(id);
        io.println("Cash balance: " + valuation.portfolio().cashBalance());
        for (Holding holding : valuation.holdings()) {
          io.println(holding.symbol() + " | shares " + holding.shares() +
              " | last close " + holding.latestClose().map(Object::toString).orElse("unavailable") +
              " | market value " + holding.marketValue().map(Object::toString).orElse("unavailable"));
        }
        io.println("Total value: " + valuation.totalValue().map(Object::toString)
            .orElse("unavailable (some prices missing)"));
        break;
      case "3": io.result(user.deletePortfolio(id)); break;
      case "4": io.result(user.deposit(id, new BigDecimal(io.read("Amount").trim()))); break;
      case "5": io.result(user.withdraw(id, new BigDecimal(io.read("Amount").trim()))); break;
      case "6": io.result(user.buyStock(id, io.read("Symbol"), Integer.parseInt(io.read("Shares").trim()))); break;
      case "7": io.result(user.sellStock(id, io.read("Symbol"), Integer.parseInt(io.read("Shares").trim()))); break;
      case "8": io.result(user.transfer(id, Integer.parseInt(io.read("Destination portfolio id").trim()), new BigDecimal(io.read("Amount").trim()))); break;
      case "9": stockMenu.prices(false, id); break;
      case "10": stockMenu.prices(true, id); break;
      case "11": stockMenu.statistics(id, true); break;
      default: io.println("Please enter a valid input");
    }
  }
}
