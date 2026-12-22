-- Place SP500History.csv in /data on the VM, as in the course dataset handout.
-- Run schema.sql first and load the history before users enter new prices.

-- Stop the import script if any command fails.
-- Reference: https://www.postgresql.org/docs/19/app-psql.html
\set ON_ERROR_STOP on

-- Start one transaction for the entire import so that either all actions happen, or none happen (Lecture 9, slide 12).
-- Reference: https://www.postgresql.org/docs/19/sql-begin.html
BEGIN;

CREATE TABLE HistoryImport (
    price_date DATE,
    open REAL,
    high REAL,
    low REAL,
    close REAL,
    volume INT,
    symbol VARCHAR(5),
    PRIMARY KEY (symbol, price_date)
);

COPY HistoryImport (price_date, open, high, low, close, volume, symbol)
FROM '/data/SP500History.csv' DELIMITER ',' CSV HEADER;

INSERT INTO Stock (symbol)
SELECT symbol FROM HistoryImport
EXCEPT
SELECT symbol FROM Stock;

INSERT INTO HistoricalDailyPrice (symbol, price_date, open, high, low, close, volume)
SELECT symbol, price_date, open, high, low, close, volume
FROM HistoryImport
EXCEPT
SELECT symbol, price_date, open, high, low, close, volume
FROM HistoricalDailyPrice;

DROP TABLE HistoryImport;

-- If a txn commits, its effects persist (Lecture 9, slide 12).
-- Reference: https://www.postgresql.org/docs/19/sql-commit.html
COMMIT;
