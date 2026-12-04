# CSCC43 Stock Social Network

Built on YifanTonyJu/CSCC43 main at b8ad3c8. The original 14 production Java
files, sql/schema.sql and sql/load_history.sql are unchanged. The application
adds authentication, social handlers, price plots and a console menu around
that portfolio and statistics module.

## Build and run

Use JDK 21 or newer and Maven. Compilation targets Java 21.

```sh
mvn -Dmaven.test.skip=true package
export CSCC43_DB_URL='jdbc:postgresql://localhost:5432/cscc43_project'
export CSCC43_DB_USER='your_database_user'
export CSCC43_DB_PASSWORD='your_database_password'
./runProgram.sh
```

For a new, empty local database, run sql/schema.sql followed by
social_schema.sql using psql. Both scripts define the submitted relations.
The shared VM already has these tables: do not reinitialize it.
sql/load_history.sql is Yifan's original history import script and expects
the course CSV at /data/SP500History.csv on the database server. Load history
before entering new prices.

Register creates an account and its default portfolio. Passwords use salted
PBKDF2 hashes. Use the menus for portfolios, friends, lists, reviews, actual
prices, historical plots and predictions. Portfolio and list menu option 11
runs Yifan's statistics calculation. Plot files are SVGs in plots/.

Predictions fit a linear regression of closing price against elapsed calendar
days and extend it after the last observation for the selected number of days.
They are never written to the actual-price tables.

## Integration decisions

- PortfolioHandler delegates creation, listing, cash changes, trading and
  valuation to the original classes. It adds atomic deletion while retaining
  at least one portfolio per account.
- User provides the logged-in user ID to the handlers. Statistics permissions
  are checked before consulting StockStatistics and its cache.
- Stock adds a previously unknown symbol atomically, then calls the original
  DailyPriceEntry.record method. Its existing validation is retained.
- Social handlers enforce ownership, review visibility, five-minute friendship
  cooldown and sharing revocation. The submitted unordered-pair index is kept.
- StockHistoryHandler checks portfolio ownership and holdings, and rejects
  missing, non-finite or conflicting observations before plotting/prediction.
  The original StockPrices API and its behavior are unchanged.
- No production framework or additional runtime dependency was introduced.
  PostgreSQL JDBC remains the original 42.7.12 dependency.

The course covers joins/subqueries and DML (Lecture 6), indexes (Lecture 7),
RETURNING (Lecture 8), and transactions/locking (Lecture 9). PostgreSQL conflict
handling, expression-index syntax and savepoint APIs are implementation details
beyond those examples. The original module already uses ON CONFLICT, CTEs,
window functions, row locks and savepoints. They are retained. New sharing
operations lock the same friendship row used by removal, and the unordered
index prevents simultaneous duplicate requests. Savepoints preserve
caller-owned transactions, matching PortfolioTrade.

## Branches and local tests

- submission/production: application and SQL, without test sources or test dependencies.
- local/integration-tests: the same application with the complete local test suite.
- integration/social-features: integration checkpoints retaining upstream tests.

To run all tests locally with Docker Desktop running:

```sh
git switch local/integration-tests
env -u CSCC43_TEST_JDBC_URL mvn test
```

Unsetting that variable prevents the original optional external-database test
from being selected. Our tests provision PostgreSQL 17.7 in Testcontainers,
initialize sql/schema.sql and social_schema.sql directly, and use a separate
schema for each test. The container is removed after the test JVM exits.
This differs from PostgreSQL 19 RC1 on the VM. No automated tests use the VM,
GCP credentials or SSH tunnels.

Validation: 224 tests passed, comprising 211 PostgreSQL tests and the original
13 SQLite tests. Coverage includes permissions, cooldowns, reversed requests,
sharing races, review visibility, rollback and caller-owned transactions,
cash/trade integrity, price entry, plots, predictions, authentication,
statistics/cache integration and console flows. The 13 original tests also
passed before integration. VM behavior and the full course CSV import have
not been tested in this integration.

The production branch removes tests from its current tree, not from Yifan's
existing Git history. New local test commits are not ancestors of that branch.
