# CSCC43 Stock Social Network

Java/JDBC application for portfolios, stock statistics, friendships, shared stock
lists and reviews, with historical price plots and linear-regression predictions.

## Prerequisites

- JDK 21 or newer, Maven, and PostgreSQL.
- A database login with access to the project tables, view and identity sequences.
- Docker Desktop only for the local automated tests.

## Database and startup

For a **new, empty database**, apply the schema in this order using your psql
connection settings:

```sh
psql -X -v ON_ERROR_STOP=1 -d cscc43_project -f sql/schema.sql
psql -X -v ON_ERROR_STOP=1 -d cscc43_project -f sql/social_schema.sql
```

The shared VM already has the schema. Do not run these scripts there.
For a fresh installation, sql/load_history.sql imports the course CSV from
/data/SP500History.csv on the database server. Load it once, before new price
entry. See [VM checks](VM_CHECKS.md) for existing-database verification.

Set the following variables (bash example, password is not saved in shell history):

```sh
export CSCC43_DB_URL='jdbc:postgresql://localhost:5432/cscc43_project'
export CSCC43_DB_USER='your_login_role'
read -r -s -p 'Database password: ' CSCC43_DB_PASSWORD
echo
export CSCC43_DB_PASSWORD
mvn -Dmaven.test.skip=true package
./runProgram.sh
```

The script builds with a Java 21 target and runs Main. Credentials are supplied
through the environment; .env files are not loaded automatically.

## Usage and assumptions

Register creates a default portfolio. Passwords need 8-1024 characters. Menus
accept the displayed IDs; enter logout or exit at any normal prompt.
Portfolio and stock-list option 11 shows statistics for an inclusive date range.
Historical/prediction menus print date-price rows and save SVG plots in plots/.

Predictions extend the last available observation by the requested number of
calendar days, using at least two observations. They never become actual prices.
Cash/holding values use the last available closing price. Missing prices are
reported as unavailable. Undefined statistics appear as null.

History is read-only after import and new prices are append-only through the
application. Statistics are cached per application connection and invalidated
when the new-price row count changes. Restart after out-of-band data corrections.

## Tests and demonstration

In a local development checkout, switch to local/integration-tests and run
`env -u CSCC43_TEST_JDBC_URL mvn test` with Docker running. The production ZIP
excludes tests and test dependencies. Never run automated tests against the VM.

The final local run passed 226 tests (213 PostgreSQL tests and Yifan's 13 original
SQLite tests). Testcontainers uses PostgreSQL 17.7; the VM reports 19 RC1.
See [demonstration and requirement checklist](DEMO.md) and [VM checks](VM_CHECKS.md).
