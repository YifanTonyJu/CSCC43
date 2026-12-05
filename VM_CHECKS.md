# Shared VM verification

Observed on 2026-12-04: SSH works, Java 25.0.5.1 and Maven 3.9.12 are installed,
and psql reports PostgreSQL 19 RC1. Database access was blocked: cscc43_dev is a
NOLOGIN role and the default SSH-user database role does not exist. These checks
have therefore not yet validated deployed relations, prices, application
permissions, full-dataset statistics or the application menus on the VM.

Use the existing authorized database LOGIN role. Do not change cscc43_dev merely
because it owns the database, and do not reset or reinitialize the shared schema.

## Connect and inspect

From your machine:

```sh
gcloud compute ssh cscc43-db --project=booming-landing-430222-b7 --zone=us-central1-a
```

On the VM (bash), enter the application login role and let psql prompt for its
password. Use the same host/port as the application's JDBC URL.

```sh
read -r -p 'Database login role: ' CSCC43_DB_USER
export CSCC43_DB_USER
/data/pg19/bin/psql -X -v ON_ERROR_STOP=1 -h localhost -p 5432 -U "$CSCC43_DB_USER" -d cscc43_project
```

In psql run these read-only checks:

```sql
BEGIN READ ONLY;
SELECT version(), current_database(), current_user;
SHOW search_path;
SELECT has_database_privilege(current_user, current_database(), 'CONNECT') AS connect,
       has_schema_privilege(current_user, 'public', 'USAGE') AS schema_usage;
\d public."User"
\d public.stock
\d public.portfolio
\d public.portfolioholding
\d public.historicaldailyprice
\d public.newdailyprice
\d public.connection
\d public.stocklist
\d public.stocklistitem
\d public.stocklistaccess
\d public.review
SELECT pg_get_viewdef('public.alldailyprice'::regclass, true);
SELECT indexdef FROM pg_indexes
 WHERE schemaname = 'public' AND tablename = 'connection';
SELECT c.relname,
       has_table_privilege(current_user,c.oid,'SELECT') AS can_select,
       has_table_privilege(current_user,c.oid,'INSERT') AS can_insert,
       has_table_privilege(current_user,c.oid,'UPDATE') AS can_update,
       has_table_privilege(current_user,c.oid,'DELETE') AS can_delete
 FROM pg_class c JOIN pg_namespace n ON n.oid=c.relnamespace
 WHERE n.nspname='public' AND c.relname IN
 ('User','stock','portfolio','portfolioholding','historicaldailyprice',
  'newdailyprice','connection','stocklist','stocklistitem','stocklistaccess',
  'review','alldailyprice')
 ORDER BY c.relname;
SELECT name, pg_get_serial_sequence(name, id_column) AS sequence,
       has_sequence_privilege(current_user,
           pg_get_serial_sequence(name,id_column),'USAGE') AS can_generate_id
 FROM (VALUES ('public."User"','user_id'),('public.portfolio','portfolio_id'),
              ('public.stocklist','list_id'),('public.review','review_id'))
 AS ids(name,id_column);
SELECT 'historical' AS source, COUNT(*), COUNT(DISTINCT symbol),
       MIN(price_date), MAX(price_date) FROM historicaldailyprice
 UNION ALL
 SELECT 'new', COUNT(*), COUNT(DISTINCT symbol),
       MIN(price_date), MAX(price_date) FROM newdailyprice;
SELECT COUNT(*) AS combined_rows FROM alldailyprice;
SELECT COUNT(*) AS cross_source_duplicates
 FROM historicaldailyprice h JOIN newdailyprice n USING(symbol,price_date);
SELECT COUNT(*) AS unusable_closes FROM alldailyprice
 WHERE close IS NULL OR close::text IN ('NaN','Infinity','-Infinity');
SELECT symbol, COUNT(*), MIN(price_date), MAX(price_date)
 FROM historicaldailyprice WHERE symbol IN ('AAPL','MSFT') GROUP BY symbol;
SELECT * FROM alldailyprice WHERE symbol='AAPL' ORDER BY price_date DESC LIMIT 5;
SELECT * FROM stock WHERE symbol IN ('ZQ43A','ZQ43B');
ROLLBACK;
\q
```

Compare columns/types/keys against sql/schema.sql and sql/social_schema.sql. Expect all
eleven relations, the UNION view, the unordered unique connection index, positive
share/cash constraints, identity IDs, review uniqueness/length constraints and
stock-list child cascades. Application SQL uses the normal search path.

SELECT is needed on all project tables/view. Account, portfolio and social
operations need their shown INSERT/UPDATE/DELETE privileges; stock/new-price
entry needs INSERT, and explicit FOR UPDATE locks need the appropriate UPDATE
privilege on locked tables. All four identity sequences need USAGE. Historical
prices need SELECT only; no application operation writes them.

Expect populated five-year history and zero cross-source duplicates. Compare row
count, date bounds and a few stock/date/close samples with the supplied CSV/dataset
handout; a nonempty table alone does not prove a correct import. Combined count
should equal historical plus new counts when their keys are disjoint. Investigate
unusable closes before the demonstration. Reserved demo symbols must return no
rows; otherwise choose fresh names. These commands do not change data.

## Deploy and run without replacing an existing checkout

Copy the final code archive from your machine:

```sh
gcloud compute scp cscc43-submission.zip cscc43-db:~/cscc43-submission.zip --project=booming-landing-430222-b7 --zone=us-central1-a
```

On the VM, extract into a new directory (if that name exists, choose another):

```sh
mkdir ~/cscc43-final-demo
unzip ~/cscc43-submission.zip -d ~/cscc43-final-demo
cd ~/cscc43-final-demo
export CSCC43_DB_URL='jdbc:postgresql://localhost:5432/cscc43_project'
read -r -p 'Database login role: ' CSCC43_DB_USER
export CSCC43_DB_USER
read -r -s -p 'Database password: ' CSCC43_DB_PASSWORD
echo
export CSCC43_DB_PASSWORD
mvn -Dmaven.test.skip=true package
./runProgram.sh
```

Build requires Maven dependency access or an already populated Maven cache.
Do not run schema/import scripts, mvn test, test containers or SSH test tunnels
against this database. Follow DEMO.md using newly registered demo accounts only.
Record success/failure for every menu group, both short/full-history statistics
and repeat/cache checks. Verify the new holding-value display and denial cases.

SVG files are written to plots/. On your local machine copy them for viewing:

```sh
gcloud compute scp --recurse cscc43-db:~/cscc43-final-demo/plots ./cscc43-demo-plots --project=booming-landing-430222-b7 --zone=us-central1-a
open ./cscc43-demo-plots
```

Open an actual SVG in a browser and inspect dates, price labels and actual versus
prediction series. Do not count file creation alone as a visual verification.
Log out and unset CSCC43_DB_PASSWORD after the run. Keep a record of the demo
accounts/symbols; do not bulk-delete shared rows or change cooldown timestamps.
