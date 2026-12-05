# CSCC43 Stock Social Network

A Java terminal application for managing portfolios, sharing stock lists, writing
reviews and analyzing stock prices. Requires JDK 21 or newer, Maven and PostgreSQL.

## Database setup

On a new, empty database, run the following commands from the project root.
The import reads the course-supplied CSV at `/data/SP500History.csv` on the
database server. The importing role needs permission to read that file.

```sh
psql -X -v ON_ERROR_STOP=1 -d cscc43_project -f sql/schema.sql
psql -X -v ON_ERROR_STOP=1 -d cscc43_project -f sql/social_schema.sql
psql -X -v ON_ERROR_STOP=1 -d cscc43_project -f sql/load_history.sql
```

Skip setup on the initialized course VM. History is loaded before manual price
entry and stays read-only. The application appends new prices. Restart application
sessions after an administrator corrects stored prices outside the application.

## Build and run

Use a database role with access to the tables, identity sequences and
`alldailyprice` view. From Bash, set the connection details and start the menu.

```bash
export CSCC43_DB_URL='jdbc:postgresql://localhost:5432/cscc43_project'
export CSCC43_DB_USER='your_login_role'
read -rs -p 'Database password: ' CSCC43_DB_PASSWORD
echo
export CSCC43_DB_PASSWORD
./runProgram.sh
```

The launcher builds the project and starts `Main`. To compile only, run
`mvn compile`. Register to create an account and its default portfolio.
Select portfolios, lists and reviews by ID, and friends by username.
Portfolio and stock-list option 11 computes statistics over inclusive dates.
History and prediction menus print closing prices and save SVGs under `plots/`.
Forecast horizons count calendar days after the last available observation.
