# Integration consistency review

Baseline: production commit 14ab861, including the user's committed menu split
and relocation of social_schema.sql. Reference: YifanTonyJu/CSCC43 main b8ad3c8.
All 14 original production files were read before this review.

## Reference conventions

The actual reference uses two-space indentation, camelCase Java locals, explicit
imports, ordinary classes with private fields/accessors, and SQL string literals
with leading + continuations. It does not use text blocks or Java record
declarations in these 14 files. It uses Javadoc descriptions and explicit
try/finally JDBC cleanup.

For our contributions, the requested ordinary method block comments take
precedence over copying Javadoc. Existing try-with-resources remains: changing
resource-management syntax adds risk without improving integration.

## Audit and decisions

| Category | Files/classes | Inconsistency or question | Reference evidence | Modification and justification | Risk |
| --- | --- | --- | --- | --- | --- |
| Clear remnants | FriendshipHandler, StockListHandler, ReviewHandler, User, StockHistoryHandler, PortfolioHandler | sql_get_* Java names and trailing + SQL layout inherited from the old integration | Portfolio/PortfolioTrade use sql, lookup and camelCase locals. Query continuations have leading + | Use descriptive camelCase SQL locals, statement/rows names and clause-oriented continuations. Actual SQL string values and parameter binding order are preserved. | Low (SQL comparison and PostgreSQL tests) |
| Formatting/comments | All non-original database handlers, PricePlot, Passwords, data classes | Mixed indentation, abbreviated/wildcard imports and method-comment syntax | Original files consistently use two-space indentation and explicit imports | Normalize affected files and use requested ordinary block method comments. Keep // explanations inside methods. | Low (normalized token comparison) |
| Useful modularity | StockPredictionHandler | Creates a new history handler for several operations on the same connection | StockStatistics already owns connection-specific state. Application handlers use composition | Store one final StockHistoryHandler initialized by the existing constructor. No new class or public method. | Low (price/prediction tests) |
| Preserve | Main, ConsoleIO, PortfolioMenu, StockListMenu, FriendMenu, StockMenu | Recently extracted CLI boundaries | Original DailyPriceEntry separates record and prompt. Portfolio classes expose operations to callers | Retain the user's split, prompts, menu choices and exception routing. Only imports required cleanup. | Low (existing menu tests) |
| Optional, not taken | User | Authentication, session identity and many delegation methods | Existing handlers accept a connection and explicit user IDs. The current facade supplies the authenticated ID | Retain facade and requireLogin. Delegation is simple. Splitting authentication into another service would add indirection for little benefit. | Avoids authorization/API changes |
| Optional, not taken | Friend, FriendRequest, StockList, StockListItem, Review, StockPrice | Public mutable fields differ from original private-field classes | ClosingPrice, Holding, StockResult and PairResult use private final fields/accessors | Keep existing field API used by callers/tests. These data carriers were our earlier choice, not the wrong repository's table model. Normalize indentation only. | Avoids breaking callers |
| Optional, not taken | StockHistoryHandler | Some overlap with StockPrices | Original getPrices skips NULL closes and lacks the portfolio ownership join | Keep stricter invalid/conflicting observation checks and per-operation ownership checks. Replacing it with StockPrices would change behavior. | Avoids access/data validation regressions |
| Optional, not taken | Stock | Overlap with DailyPriceEntry | Original record refuses unknown symbols and accepts float prices | Retain atomic symbol registration, double-range checks and stock row lock, then delegate actual insertion. | Avoids price-entry regressions |
| Optional, not taken | PortfolioHandler | Instance wrapper around static original operations | Original PortfolioCash/PortfolioTrade/PortfolioValuation already implement those operations | Keep thin delegation, current-price lookup and last-portfolio deletion rule. Do not duplicate original calculations. | Avoids unnecessary API churn |
| Optional, not taken | Transaction blocks and list access predicates | Similar code occurs in multiple operations | Original PortfolioTrade uses savepoints and distinct transaction decisions | Retain tested operation-specific transactions and standalone permission queries. No generic transaction/repository abstraction. | Avoids atomicity and race regressions |
| Optional, not taken | PricePlot and StockMenu | Rendering loops and separate table/plot requests | Plot rendering is separate from JDBC and CLI | Keep working algorithms and APIs. No new chart classes, dependencies or calculation paths. | Avoids unrelated behavior changes |
| Tooling/docs | DEMO.md, private export-submission.txt, test pom.xml | Old 32-source count and old schema resource path | Current committed tree has 37 Java files and sql/social_schema.sql | Update count, export allowlist and test resource location. Test sources/dependencies stay outside production ZIP. | Low (export/build and fixture initialization) |

## Verification

- Baseline menu split: 226 tests passed.
- Final refactor: 226 tests passed, zero failures/errors/skips.
- Existing test sources were not changed or weakened.
- Production compilation passed with Java 21 release targeting.
- Installed compiler/runtime is JDK 25.0.2. Execution on a native JDK 21 runtime
  was not performed. No new dependency or framework was introduced.
- All 14 original Java files and both original SQL files match origin/main
  byte-for-byte. The relocated social schema also matches the baseline bytes.
- SQL query string values are identical. A normalized Java token comparison
  (ignoring imports, comments, layout and the declared local renames) matches
  the baseline in every file except StockPredictionHandler's declared composition
  change.
- Public APIs are unchanged. The authenticated facade, field APIs, SQL algorithms,
  transaction behavior, CLI prompts and choices are retained.
- No shared-VM tests or database modifications were performed in this review.

## Size and scope

Against 14ab861: 37 production Java files before and after. Total Java lines:
2,873 before and 3,026 after (+153). Java diff: 18 files, 727 insertions and
574 deletions, predominantly formatting. The earlier increase from 32 to 37
files belongs to the user's menu split, not this cleanup.

This review is private development documentation and is excluded from the
submission export. The submission contains production sources, build/launch
files, the three SQL scripts and its standalone README only.
