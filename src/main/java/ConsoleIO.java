import java.io.Console;
import java.io.PrintStream;
import java.util.Arrays;
import java.util.NoSuchElementException;
import java.util.Scanner;

class ConsoleIO {
  private final Scanner scanner;
  private final PrintStream out;
  private final Console console;

  ConsoleIO(Scanner scanner, PrintStream out, Console console) {
    this.scanner = scanner;
    this.out = out;
    this.console = console;
  }

  void println(String message) {
    out.println(message);
  }

  String read(String prompt) {
    String value = readLine(prompt);
    if (value.equals("exit")) throw new NoSuchElementException();
    if (value.equals("logout")) throw new LoggedOut();
    return value;
  }

  String readUsername(String prompt) {
    return readLine(prompt);
  }

  private String readLine(String prompt) {
    out.println(prompt + ":");
    return scanner.nextLine();
  }

  String readPassword() {
    if (console == null) return read("Password");
    char[] password = console.readPassword("Password: ");
    if (password == null) throw new NoSuchElementException();
    try { return new String(password); }
    finally { Arrays.fill(password, '\0'); }
  }

  void result(boolean success) {
    out.println(success ? "Done" : "No change: check permissions, current state or available funds");
  }

  static class LoggedOut extends RuntimeException {}
}
