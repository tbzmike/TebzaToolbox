# Everyday workbenches

The 31 existing Everyday routes and deep-link IDs remain unchanged. Every route
has a dedicated schema, labels/units, a validated calculation, real result
metrics, an explanation and a sample. The 55 result modes run entirely locally.
Currency selection is formatting only; a manually entered exchange rate is
never presented as a live quote. Drafts are stored per mode and per tool.
Explicitly saved calculations can be restored or individually cleared, with
a bounded 20-record history per tool. Data remains in local app storage.
The ordinary Toolbox favourite, copy, launch shortcut and deep-link UI remains.

| Utility | Workbench refinements |
|---|---|
| Percentage | Portion and signed increase/decrease modes; decimal multiplier, remainder and valid part/whole visualization. |
| Percentage change | Signed previous/new values, absolute difference, forecast mode; zero baseline rejected. |
| Find percentage | Part/whole and inverse whole calculation, remaining quantity and complement. |
| Discount | Single or sequential stacked discounts, quantity, presets, effective discount and savings. |
| VAT | Editable rate and quantity, net/tax/gross totals, per-item gross and zero rate. |
| Remove VAT | Included tax extraction with reverse formula and net/gross breakdown. |
| Split bill | Percentage or fixed tip, exact currency-minor-unit distribution by remainder, all-inclusive total. |
| Unit price | Price per item, mass, volume or length; common-unit normalization and extra precision. |
| Compare prices | Separate Pack A/B input groups, compatible mixed units, winner, per-unit and relative savings. |
| Overtime pay | Editable rate, hours and multiplier, ordinary portion/premium, gross-only explanation. |
| Shift allowance | Percentage or fixed-per-shift methods, eligible shift count and hours, base plus allowance. |
| Monthly budget | Quick and itemized budgets with savings, surplus/shortfall, allocation chart, category CSV. |
| Savings goal | Months required or rounded required monthly savings; projected amount and gap, zero-gap handling. |
| Compound growth | Annual scenario or monthly contribution/compounding, contributed vs growth, yearly table/CSV. |
| Simple interest | Years or days (365-day basis), interest and total without compounding. |
| Loan payment | Fixed nominal annual rate, regular instalment, optional extra principal payments, payoff duration, interest saved, amortization table/CSV, zero rate. |
| Profit margin | Actual gross margin/profit and target margin pricing, margin versus markup distinction. |
| Markup | Selling price or inverse markup, gross margin and gross profit. |
| Break even | Contribution margin, target profit option, rounded whole sales, revenue/cost/profit. |
| Exchange rate | Manually entered direct or inverse rate, source/target currency, fee and reciprocal; no network. |
| Fuel cost | One-way/return and repeated journeys, litres and per-km cost; measured economy mode. |
| Trip time | Moving and stop time, estimated arrival from an optional departure, next-day indicator. |
| Average speed | One or two journey aggregation, moving/overall speed, km/h and mph. |
| Running pace | Measured pace or target pace, min:sec per km/mile, finish time, 5/10/21.1 km reference estimates. |
| Download time | MB/GB and MiB/GiB, Mbps vs MB/s, ideal and user-adjusted effective throughput. |
| Electricity cost | One or more identical devices, multiple billing days and energy/cost, compare two power ratings. |
| Battery runtime | Wh or mAh/nominal-voltage input, usable energy/efficiency, runtime estimate. |
| Battery energy | Bidirectional mAh/Wh conversion, kWh, joules and nominal voltage. |
| DC power | Find watts, current or voltage, one-hour energy; steady DC scope only. |
| Ohms law | Find current, resistance or voltage from any valid paired measurements; dissipated power. |
| Parallel resistance | Two-to-four independent branches or identical branches, series comparison, ideal short-circuit rule. |

## Verification
- `node everyday_test.js`: all 31 identifiers and 55 mode schemas, example
  computations, missing/invalid/range validation and independent reference
  calculations across every route. Checks include signed/zero values, 100%
  discount, fractional people rejection, zero VAT, cent distribution,
  JPY whole-unit distribution, cross-unit comparisons and incompatible-unit
  rejection, deficit, already-reached savings goals, zero/negative growth,
  loan principal and final balance, extra repayment, next-day trip arrival,
  effective throughput, day-hour limits and zero-ohm branches.
- `CHROME=/path/to/chromium python everyday_ui_test.py`: actual packaged HTML
  entry points across 360×740 light, 320×680 dark and 740×360 dark viewports;
  all 55 mode examples per viewport (165 cases), no horizontal page overflow,
  visible metrics and enabled save buttons, switching currency and restoring
  drafts/history, copying results, incompatible units, loan table pagination,
  real exported CSV contents and faster repayment scenario.
- No new app permissions or ongoing background computations. All calculation
  work is event-driven by explicit input and button taps.
- These are host numerical/browser tests. Native phone keyboard, physical
  device performance, and local device-storage persistence across actual
  Android process restarts still require device verification. Financial tools
  are planning estimates, not binding tax, lender, investment or exchange
  quotes. Electrical estimations are idealized, not equipment safety ratings.

### Release Android confirmation
Both Android 15 and 16 emulator jobs passed in the [exact signed upgrade and runtime suite](https://github.com/tbzmike/TebzaToolbox/actions/runs/52646883002). Actual Android WebView opened all 31 routes and all 55 example modes with valid results and viewport sizing, saved draft/history persisted after activity recreation, and the loan amortization table rendered. The [browser verification](https://github.com/tbzmike/TebzaToolbox/actions/runs/52647193970) passed the 165 Everyday layout cases and interaction/CSV checks (a later transfer test harness was corrected and rerun separately). Physical devices and actual on-screen keyboard behavior still need hands-on testing.
