# Analysis

The Python behind `docs/FINDINGS.md`. Not part of the application — kept in the repo so the
figures quoted in the README and the numbers baked into `ReturnProbabilityTable` can be
checked rather than taken on trust.

```bash
pip install pandas
python3 profile.py          # shape of each file: counts, ranges, distributions
python3 retention.py        # activity by tenure day — finds the day-4 cliff
python3 gap.py              # return probability by days silent — the recoverability window
python3 predict.py          # which first-3-day behaviours predict week-2 retention
python3 sizing.py           # how many members are in each state on 2026-11-30
python3 verify_scoring.py   # independent reimplementation of the ranking
```

`verify_scoring.py` is the important one. It reimplements `RulesRetentionScorer` and
`OutreachPlanner` from the same specification, in a different language, and runs them against
the real extract. Every figure in the README comes from it, and the expectations in
`MorningListIntegrationTest` are set against its output — so if the Java and the Python
disagree, one of them has a bug and it has to be found.
