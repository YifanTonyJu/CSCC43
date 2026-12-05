# Demonstration and requirement checklist

Requirements checked against Project (2).pdf and Final_CSCC43_Project_Tasks.pdf:
registration/default portfolio, the eleven submitted relations, mutual
friendships and cooldown, list/review permissions, actual-price union, valuation,
database statistics/cache, and historical/predicted plots. All have application
menu paths below. The valuation display omission is fixed. No other missing
required application function was identified in the code and local-test review.

This is a manual procedure, not a claim that the shared-VM demonstration has run.
Complete VM_CHECKS.md first. Do not use another user's accounts or alter their data.

## Initial conditions

Register three fresh accounts using a unique suffix, for example
c43demo_20261204_A, _B and _C, with matching unique @example.test emails and
passwords you choose. Record their default portfolio IDs, and later list/review IDs.
All examples use placeholders A, B, C, P (A's default portfolio), Q (A's second
portfolio), L (A's list), and R (B's review). Enter the real names and IDs.

Choose two unused five-character test symbols, for example ZQ43A and ZQ43B.
Confirm both are absent with the query in VM_CHECKS.md. Substitute fresh symbols
if either exists. New prices are global market data: use only these reserved
symbols for synthetic entries, never overwrite real market data.

Menu notation: 1 > 4 means main menu Portfolio, then Deposit. Each action returns
to the main menu. Re-enter the submenu for the next action.

## Ordered demonstration

| Step | Menu selections and inputs | Expected result and SQL to show |
| --- | --- | --- |
| 1. Accounts | Register A, B and C with option 2. Log out, try a wrong password, then sign in as A with option 1. Attempt a duplicate username/email. | Registration creates a default portfolio. Wrong passwords and duplicate accounts are refused. Show the parameterized User INSERT/SELECT and default Portfolio INSERT in User.register/login. Passwords hashes/verifies locally. |
| 2. Actual data | Main 4: ZQ43A on 2024-01-01 with O/H/L/C all 10, volume 100. Use 12 for all four prices on Jan 2 and 14 on Jan 3. For ZQ43B use 20, 24, 28 on the same dates. Repeat one entry. | Six new rows, duplicate refused. Stock.addStockEntry delegates to DailyPriceEntry.record, which checks HistoricalDailyPrice before INSERT into NewDailyPrice. |
| 3. Cash and valuation | A: 1 > 4, P, 1000. Use 1 > 6 to buy 2 ZQ43A in P, then buy 1 ZQ43B. Then 1 > 2, P. | Cash 944.00, holdings 28.00 each, total 1000.00. Show PortfolioTrade.buy, PortfolioValuation.forUser and Holding.marketValue. Main uses the returned values. |
| 4. Cash operations | 1 > 1 create Q. 1 > 8 transfer 100 from P to Q. 1 > 5 withdraw 25 from Q. Try withdrawing 100 from Q. Sell one ZQ43A via 1 > 7. | P cash 858.00 and remaining holdings worth 42.00, Q cash 75.00. Insufficient withdrawal refused. Show PortfolioCash.deposit/withdraw/transfer and PortfolioTrade.sell transaction SQL. |
| 5. Portfolio permissions/deletion | As B try to view/change P. As A delete Q via 1 > 3, then try deleting P. | B cannot change P. A can delete Q and must keep the last portfolio, P. PortfolioHandler.deletePortfolio locks owner/portfolio and deletes holdings and portfolio atomically. |
| 6. History and prediction | A: 1 > 9, P, ZQ43A, Jan 1-Jan 3, then 1 > 10 with the same range and horizon 2. Repeat through main 5/6. | Three actual rows and history SVG. Predictions Jan 4=16, Jan 5=18 and separate actual/predicted SVG series. Show StockHistoryHandler queries against AllDailyPrice, portfolio ownership JOIN, StockPredictionHandler.calculatePrediction and PricePlot.draw. No forecast INSERT. |
| 7. Portfolio statistics | 1 > 11, P, Jan 1-Jan 3. Repeat the identical selection without restarting. | CV for both stocks = 1/6. Beta uses all market stocks (1 for both if only these demo returns exist on those dates). Matrix entries AA=4, AB=BA=8, BB=16. All correlations equal 1. StockStatistics.calculate runs CTE/window/aggregate SQL in PostgreSQL. Pairs are printed as labeled matrix entries rather than a grid. See cache procedure below. |
| 8. Friends | A requests B with 3 > 1. Check A's outgoing 3 > 4 and B's incoming 3 > 3. Repeat/reverse the pending request. B accepts with 3 > 5. Both use 3 > 2. | Duplicate requests in either direction are refused. After acceptance, each account sees the other in its own friend list. FriendshipHandler.makeRequest/acceptRequest/getFriends/getIncomingRequests/getOutgoingRequests. |
| 9. Lists | A: 2 > 1 to create L, then 2 > 4 to add ZQ43A=2 and ZQ43B=1. 2 > 5 update a quantity, then 2 > 6 to remove/re-add a stock. Try B reading/modifying private L. Set SHARED via 2 > 7 and grant B via 2 > 8. | Only A can change L. B cannot open a PRIVATE list. Access to a SHARED list requires both friendship and an explicit grant. Show StockListHandler creator/access predicates, shareWithFriend row lock and INSERT. |
| 10. Shared statistics/reviews | B: 2 > 11, L, Jan 1-Jan 3, then 2 > 10, L, 1 to create R. Repeat review creation, then use action 2 to edit R. C tries reading L/reviews. | Expect the statistics from step 7. Each author can write one review per list and edit their own review. Only the author and list creator can see reviews on private or shared lists. ReviewHandler.createReview/editReview/getVisibleReviews. User.getListStatistics checks access before cache. |
| 11. Visibility and revocation | A sets L PUBLIC, then C views and reviews it. Switch L back to SHARED: B sees only B's review and A sees all. Set PRIVATE and try B's contents/statistics. Return to SHARED. Unshare B via 2 > 9, verify denial, then regrant. | Visibility tags update. C can access a public list without a friendship. Private visibility overrides grants. Review and statistics permissions follow the submitted design. |
| 12. Friendship removal | While L is SHARED, A removes B with 3 > 7. B tries contents/statistics, then uses remembered L in 2 > 10 to read/edit R. Immediately resend friendship. | B loses list access and can still read their own review. The immediate request is refused. FriendshipHandler.removeFriend updates connection and deletes both-direction grants atomically. |
| 13. Cooldown/rejection | Wait five real minutes while doing step 14, then resend in reverse and accept. Verify L still inaccessible until explicitly reshared. Have A request C, C reject with 3 > 6, then retry immediately, then after five minutes. | The reversed request reuses the same connection row. Old grants stay revoked. Rejection and deletion both impose cooldown. Do not edit timestamps on the VM. |
| 14. Full historical data | On A's account create a separate portfolio or list holding two symbols found in VM_CHECKS.md (e.g. AAPL/MSFT if present). Use small quantities and sufficient deposits. Request statistics for one year, then the dataset's full interval. Repeat both requests. Plot a held symbol's history and prediction. | Queries include actual historical data and new prices through AllDailyPrice. Check the query results and open both SVGs. Verify full-dataset results on the VM. |
| 15. Deletion | Author deletes a review with 2 > 10 action 3. Recreate it and have A delete it as list creator. Recreate again and delete L via 2 > 3. | Both deletions succeed. A third user cannot delete the review. List deletion cascades to items, grants and reviews. Show ReviewHandler.deleteReview and sql/social_schema.sql foreign keys. |

Undefined statistics (one observation, zero variance or zero mean as applicable)
are null, not a query failure. Missing-close and cash-only portfolio displays are
covered by MainIntegrationTest. Do not damage real prices to force that case on
the VM. Empty history creates a labeled empty SVG. Prediction needs two dates.

## Caching and invalidation

Run Main under the IDE debugger with the same environment variables and set a
breakpoint in StockStatistics.calculate. Do not alter source code.

1. Run step 7: the calculation breakpoint is reached.
2. Resume and repeat identical symbols/dates: it is not reached. The lightweight
   NewDailyPrice COUNT query still runs. Show the cache lookup in getStatistics.
3. Use an interval ending 2024-01-04, warm that cache, then add ZQ43A at Jan 4 with
   O/H/L/C all 20 and volume 100 via main 4. Repeat exactly that interval.
   Calculation is reached again and statistics change.
4. Warm B's shared-list statistics, then remove B's access. B's next request is
   rejected before cache lookup. CombinedModulesTest also checks this behavior.

Timing alone is not proof of a cache hit. Cache keys normalize symbols plus date
range. New-price count changes invalidate results. History must remain read-only
and new prices append-only. Administrative updates/deletions that preserve the
count need an application restart.

## Submission checks

- The code ZIP has 38 Java files, pom.xml, runProgram.sh, the two core SQL scripts,
  sql/social_schema.sql, and README.md.
- Yifan's 14 original Java files and both SQL files are unchanged.
- sql/social_schema.sql is unchanged from the original pre-merge project.
- All required menu routes above exist. Optional GUI, live quote feeds, alternative
  prediction models and trading strategies are outside the required scope.
- The final report PDF is a separate Quercus deliverable (six-page body limit,
  excluding references/appendices).
