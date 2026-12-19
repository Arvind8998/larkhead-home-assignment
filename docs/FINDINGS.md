# What the data says

Everything below comes from the eight-week extract (2026-10-05 to 2026-11-29, 5,000 members,
198,184 app events). The scripts are in `analysis/`. Figures are rounded.

---

## 1. The drop-off is on day four, not in week two

The brief describes members who are "active for their first few days and gone by the end of
their second week". The second half is right; the first half hides the important part.

Share of members active on each day after enrolling, among members with enough tenure to
have reached that day:

| Day | 0 | 1 | 2 | 3 | **4** | **5** | **6** | 7 | 10 | 14 | 21 | 28 |
|---|---|---|---|---|---|---|---|---|---|---|---|---|
| Active | 95% | 89% | 88% | 82% | **56%** | **46%** | **40%** | 37% | 32% | 29% | 28% | 26% |

The cliff is between day three and day six. Activity falls 26 points in a single day, and
another 26 over the two days after. By day seven the curve has already flattened at around a
third, and it barely moves again for the next three weeks.

**So the window for doing anything useful is roughly days 3 to 6.** An intervention aimed at
week two is aimed at people who already left. This is the single finding that shapes
everything else here, including the first-week proposal in the README.

---

## 2. A lapse stops being recoverable after about five days

For every member-day in the extract, I measured how long the member had been silent and
whether they did anything in the following seven days.

| Days silent | 0 | 1 | 2 | 3 | 4 | **5** | **6** | **7** | 8 | 10 | 14+ |
|---|---|---|---|---|---|---|---|---|---|---|---|
| Return unaided within 7 days | 96% | 89% | 83% | 76% | 67% | **50%** | **22%** | **10%** | 8% | 4% | 0.5% |
| Observations | 41,064 | 14,734 | 8,844 | 6,047 | 4,218 | 2,737 | 1,706 | 1,430 | 1,347 | 1,228 | 16,671 |

Self-return halves between day five and day six, halves again by day seven, and is
effectively zero after a fortnight — out of 16,671 observations at 14+ days, one in two
hundred came back.

This is why the ranking is not "most disengaged first". Risk keeps rising as someone drifts
away, but the chance of doing anything about it collapses long before. Ranking by risk alone
sends coaches after the people furthest beyond reach.

### The same silence means different things at different tenures

Return rate within 7 days, by days silent and how long the member has been enrolled:

| Days silent | Tenure 0–3 | **Tenure 4–7** | Tenure 8–14 | Tenure 15–30 | Tenure 31+ |
|---|---|---|---|---|---|
| 1 | 92% | **64%** | 92% | 99% | 99% |
| 2 | 82% | **48%** | 82% | 99% | 99% |
| 3 | 76% | **37%** | 66% | 98% | 99% |
| 4 | 67% | **37%** | 41% | 97% | 99% |
| 5 | 50% | **37%** | 21% | 91% | 98% |

These are the fitted figures, not the raw cell means. Some cells rest on a dozen
observations — a member in their first week silent for seven days is nearly a contradiction
in terms — and the noise in them made the raw curve *rise* with longer silence, which cannot
be true. Thin cells are pooled to the all-tenure curve and each column is fitted
non-increasing; `analysis/rebuild_table.py` shows the support behind every cell and does the
work. It moves the day's call list by three members.

Three quiet days means a 2% chance of loss for someone two months in, and a 63% chance of
loss for someone on day five. Same behaviour, thirty times the risk. Any list that treats a
three-day gap as a three-day gap will spend most of its calls on people who were always going
to come back.

---

## 3. Neither calls nor automated messages show any measurable effect

Return rate within seven days, split by whether the member was contacted that day, matched on
how long they had already been silent:

| Days silent | No call | Coach called | No message | Message sent |
|---|---|---|---|---|
| 2 | 83% | 79% | 83% | 83% |
| 3 | 76% | 70% | 76% | 76% |
| 4 | 66% | 73% | 66% | 67% |
| 5 | 50% | 38% | 50% | 50% |
| 6 | 22% | 29% | 22% | 23% |

Automated messaging tracks the no-message column almost exactly — differences under one point
across thousands of observations. Coach calls bounce around in both directions on samples of
30 to 350, which is noise, not a signal.

This does **not** show that coaching does not work. Who gets called is not random, and in
synthetic data an effect may simply not have been modelled. What it does show is that **the
existing data cannot answer whether any of this works**, which matters a great deal given the
head of product's question. Six weeks from now, the only way to have an answer is to have
withheld something deliberately, starting now. Hence the holdout.

---

## 4. The quiet ones are already being messaged a great deal

Touches per member in the last fortnight of the extract:

| | Median | Mean | 75th | Max |
|---|---|---|---|---|
| Messages per member / 14 days | 3 | 3.6 | 5 | 11 |

758 members received six or more messages in a fortnight. Set against finding #3, the
head of operations' "more touches means more engagement" already has a partial test in the
data, and it did not produce more engagement. Meanwhile 167 members have replied STOP to SMS
and 117 have used an email unsubscribe link. Those are permanent, and they take the clinical
messages with them.

This is why the engine escalates heavily-messaged members to a human instead of sending them
a seventh nudge, and why it stops messaging past the point the data says nothing comes back.

---

## 5. Capacity is not the binding constraint — targeting is

On 2026-11-30, across 4,910 contactable members and 40 coaches:

| | Members |
|---|---|
| Active in the last day | 2,739 |
| Silent 3–5 days (the recoverable window) | 629 |
| Silent 6 days | 63 |
| Silent 7–13 days | 266 |
| Silent 14+ days | 1,179 |
| Never opened the app | 33 |
| No timezone on file | 138 |

629 members in the recoverable window across 40 coaches is about **16 per coach**, against a
capacity of 30. The brief's framing — "coaches can't reach everyone" — turns out not to be the
problem. Coaches have the capacity; what they lack is a way to tell which sixteen.

Once tenure is taken into account the number falls further, because a four-day gap for a
member two months in is not a risk at all. Ranking the whole book and taking everyone worth a
call gives **375 calls across 40 coaches** — a median of 10 each, with 825 of 1,200 slots
deliberately unfilled.

The 138 members with no timezone are a separate, fixable problem: the contact-policy service
blocks every automated message to them, so they are invisible to the entire outreach system
and nobody has noticed.

---

## What this implies

1. Target days 3–6 of silence, and weight heavily toward members in their first fortnight.
2. Do not chase members silent more than about a fortnight. They do not come back, and
   messaging them costs opt-outs that are permanent.
3. Do not fill the call list to capacity. There are not 30 calls a day worth making per coach,
   and padding the list is how a coach learns to ignore it.
4. Withhold a holdout group now, or the "did this work?" question has no answer in six weeks.
5. Fix the missing timezones. 138 members are unreachable by automation and nothing flags it.
