# CSCC43 Stock Social Network

Requirements:
JDK 21+
Maven
PostgreSQL

## Setup
CSV needs to be at "/data/SP500History.csv" on the database server.
```sh
createdb cscc43_project
psql -X -v ON_ERROR_STOP=1 -d cscc43_project -f sql/schema.sql
psql -X -v ON_ERROR_STOP=1 -d cscc43_project -f sql/social_schema.sql
psql -X -v ON_ERROR_STOP=1 -d cscc43_project -f sql/load_history.sql
```

## Run

```bash
export CSCC43_DB_URL='jdbc:postgresql://localhost:5432/cscc43_project'
export CSCC43_DB_USER='your_login_role'
read -rs -p 'Database password: ' CSCC43_DB_PASSWORD
echo
export CSCC43_DB_PASSWORD
./runProgram.sh
```

Menus are depth-first with some flattening for the accept reject friend requests case.
SVG plots are saved in `plots/`. Restart the application after any direct edits to stored prices.

Please see report for more details.