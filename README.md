# Larkfield Health — keeping members past week one

A coach morning list and a policy-checked automated outreach path, built against the
synthetic eight-week extract. The list is built for **2026-11-30**, the day after the data
ends.

- **The plan**, written before any code: [`PLAN.md`](PLAN.md)
- **What the data says**: [`docs/FINDINGS.md`](docs/FINDINGS.md)
- **The five decisions that shaped it**: [`docs/DECISIONS.md`](docs/DECISIONS.md)
- **AI session logs**: [`docs/ai-session-log.md`](docs/ai-session-log.md)

---

## The one-paragraph proposal: change the first week in the app

**Replace the open-ended first week with a three-day setup that ends in a scheduled
commitment.** The data says the drop-off is not in week two — it is between day three and day
six, where daily activity falls from 82% to 40%, and after day seven the curve is flat
forever (`FINDINGS.md` §1). Almost everything the current app does to re-engage someone
arrives after that cliff. What I would change: make days 0–3 a visibly finite setup sequence
with an end — three or four concrete steps, a progress indicator that can be completed, and
the member's first coach conversation booked *inside* it rather than offered afterwards —
so that the moment a new member currently drifts away is instead the moment they have
something already in the diary. The mechanism matters as much as the content: today the app
asks members to keep choosing to come back, and the data shows that choice failing en masse
on day four, so the fix is to spend the three days of high engagement we reliably get
converting attention into a commitment that survives the fourth. I would ship it to half of
new enrolments and read day-7 activity against the other half; the effect should be visible
in under a fortnight, which also makes it the fastest honest answer available to "did this
work?". Worth stating plainly: this is a hypothesis drawn from when members leave, not from
evidence about what holds them — the extract shows no measurable effect from any existing
intervention (`FINDINGS.md` §3), which is exactly why it ships behind a split rather than to
everyone.

---

## What it does

**The morning list.** Every active member is scored by how many of them a call today would
actually keep: `risk of lapsing` × `how reachable they still are`. A member silent four days
outranks one silent three weeks, because the second is past reach — 0.5% of members silent a
fortnight come back, whether or not anyone calls. Each row carries the one reason that put
the member there, how long the window stays open, a suggested opener, and the arithmetic
behind the priority.

On 2026-11-30 that produces **375 calls across 40 coaches** — a median of 10 each, against a
capacity of 30. The remaining 825 slots are deliberately empty, and the interface says so and
says why. 94% of the calls are to members in their first fortnight.

**Automated outreach.** Everyone who did not make a list and is still worth reaching. Every
message is checked with the contact-policy service first, once per member, on the single
channel we actually intend to use, because that service counts an `allow` as a send. Members
silent more than a fortnight get nothing: they do not come back, and messaging them trades a
permanent opt-out for a 0.5% return.

A live run against the stub for 2026-11-30, end to end:

| | Members |
|---|---|
| Considered | 2,271 |
| **Cleared by policy and sent** | **817** |
| Blocked by policy (quiet hours, frequency, opt-outs) | 119 |
| Suppressed by the engine before asking | 1,229 |
| Held back for measurement | 106 |

936 members were put to the policy service and 13% of those were blocked. Together with the
375 calls, **1,192 of 4,910 active members are contacted** — and every one of the other 3,718
is accounted for by a stated reason rather than by omission.

`analysis/verify_scoring.py` reaches the same 936 candidates and the same 1,229 suppressions
from the extract alone, without touching the application. Expect the sent and blocked figures
to move by a member or two between runs: the stub returns a 503 on 2% of checks, and which
members that lands on depends on call order.

**Measurement.** 10% of members are held back from automated outreach, assigned by a
deterministic hash so the split is identical across restarts. Without it, the head of
product's six-week question has no answer — the extract shows no measurable lift from the
outreach already running (`FINDINGS.md` §3).

---

## Running it

Three processes. Java 21, Maven 3.9+, Node 20+.

### 1. The contact-policy stub — port 8080

```bash
python3 policy_stub/server.py --data ./data --port 8080
```

It is a Python `BaseHTTPRequestHandler` on HTTP/1.0, which reads exactly `Content-Length`
bytes and does not understand chunked encoding. Anything calling it must set that header or
the service reads an empty body and rejects every request — see `ContactPolicyClient`.

### 2. The API — port 8081

```bash
mvn spring-boot:run
```

Loads the seven CSVs from `./data` into in-memory H2 at startup (about 250,000 rows, a few
seconds). Check it came up:

```bash
curl -s localhost:8081/api/metrics/status | python3 -m json.tool
```

`contactPolicyReachable` should be `true`. API docs at
<http://localhost:8081/swagger-ui.html>.

### 3. The coach web view — port 3000

```bash
cd web
npm install
npm run dev
```

Open <http://localhost:3000>. The API base URL is configurable:

```bash
cp web/.env.local.example web/.env.local   # NEXT_PUBLIC_API_BASE_URL=http://localhost:8081
```

### Tests

```bash
mvn test          # unit tests plus integration tests against the real extract
cd web && npm run typecheck
```

The integration tests run the outreach path as a **dry run** only. A live run would call the
policy service, and that service treats every `allow` as a message actually sent — a test
suite is not entitled to consume members' contact allowance, and CI should not depend on
another team's uptime. The policy client's own retry and failure behaviour is covered against
a mock server in `ContactPolicyClientTest`.

### Trying the outreach path for real

With the stub running, from the web view's **Automated outreach** page, or:

```bash
# Dry run: plans everything, never calls the policy service
curl -s -X POST "localhost:8081/api/outreach/runs?date=2026-11-30&dryRun=true" | python3 -m json.tool

# Live: calls the policy service for every member it intends to message
curl -s -X POST "localhost:8081/api/outreach/runs?date=2026-11-30&dryRun=false" | python3 -m json.tool
```

The response breaks down what policy allowed, what it blocked and on which of its reasons,
and what the engine suppressed before asking.

---

## How it is put together

```
src/main/java/health/larkfield/retention/
  ingest/        CSVs → H2. Batched JDBC for the three large tables.
  engagement/    EngagementSnapshot: one flat, immutable view of a member on a day.
  scoring/       ReturnProbabilityTable (measured) × ReachabilityCurve (assumed)
                 → RulesRetentionScorer → MorningListService.
  outreach/      Who gets a message, on what channel, when it should land.
  policy/        The only route to the contact-policy service.
  measurement/   The holdout.
  metrics/       Client engagement, holdout balance, day overview.
  web/           Controllers, DTOs, MapStruct mappers, error handling.
web/             Next.js 15 + TypeScript + axios coach view.
analysis/        The Python that produced docs/FINDINGS.md, plus an independent
                 reimplementation of the ranking used to cross-check the Java.
```

Scoring reads the snapshot and nothing else. With ten times the members coming, those figures
will eventually be computed by a warehouse job rather than from CSVs in H2, and that swap
should not touch the ranking, the API or the UI — so the boundary is there now.

Every scoring weight and threshold is in `application.yml` under `larkfield.*`. These are the
numbers that will change weekly once coaches start giving feedback, and they should not need
a code change.

### API

| | |
|---|---|
| `GET /api/coaches` | Coaches, most urgent work first |
| `GET /api/coaches/{id}/morning-list?date=` | One coach's list, with everyone left off accounted for |
| `GET /api/members/{id}?date=` | One member, their assessment, and recent history |
| `GET /api/overview?date=` | The whole book on one day |
| `POST /api/outreach/runs?date=&dryRun=` | Run the outreach path |
| `GET /api/outreach/runs`, `/runs/{id}?includeAttempts=` | What was sent, blocked and suppressed |
| `GET /api/metrics/clients?date=` | Engagement per employer or health plan |
| `GET /api/metrics/measurement?date=` | Holdout size and balance |
| `GET /api/metrics/status` | What loaded, and whether policy is reachable |

---


### Re-running outreach: restart the policy stub first

The contact-policy stub is stateful, and a check is not read-only. In
`policy_stub/server.py`, a decision of `allow` appends the send time to the member's
history before returning:

```python
recent = [s for s in self.sent.get(mid, []) if t - timedelta(hours=24) < s <= t + timedelta(hours=24)]
if recent:
    return 200, self._res("block", "frequency_limit")
self.sent.setdefault(mid, []).append(t)   # asking, and being allowed, counts as a send
```

So a second live run for the same date against the same stub process blocks everything the
first run sent, with `frequency_limit`. A run reporting `0 sent, 936 blocked by policy`
straight after one reporting `817 sent` is both services behaving correctly, not a fault:
those members have already had their message for that 24-hour window.

Restart the stub to run again from a clean state:

```bash
python3 policy_stub/server.py --data ./data --port 8080
```

Two consequences worth stating, because they shaped the design rather than being noticed
afterwards:

- **Asking is spending.** There is no way to ask speculatively, so the engine decides
  entirely on its own data and asks the policy service once per member, on one channel, only
  for messages it has already committed to sending. Checking several channels to pick the
  best would burn the member's allowance on the channels it then discarded.
- **A dry run must not reach the service**, or it would spend every planned member's
  allowance and leave the real run blocked. `OutreachService.execute` returns before the
  check when `dryRun` is set, and `OutreachServiceIntegrationTest` holds that in place by
  reading `ContactPolicyClient.checksMade()` before and after the run and asserting it has
  not moved. That counter is incremented by the production code itself, on every attempt,
  before the request goes out.

  A mocked bean would be the obvious way to assert this and does not work here: Mockito's
  inline mock maker instruments bytecode through Byte Buddy, and the version Spring Boot
  3.4.1 pins supports up to Java 24, so on a Java 25 toolchain the mock cannot be created
  and the application context fails to load. Reading the real counter costs nothing and is
  independent of the JDK the reviewer happens to run.

## What is missing

**Known gaps, in the order I would close them.**

1. **No delivery.** A cleared message is logged, not sent. `OutreachService.deliver` is the
   single place a real sender plugs in.
2. **The reachability curve is an assumption.** The lapse-risk table is measured from the
   extract; the curve that discounts it by how reachable a member still is, is not — nothing
   in the data can measure it, because nothing in the data shows a measurable effect from any
   intervention. It is the first thing the holdout should replace.
3. **No coach feedback loop.** Coaches should be able to mark a call as reached, not reached,
   or not worth making, and that is the signal that would make a learned model possible in
   three months. Nothing captures it today.
4. **No auth, no roles.** Any caller can read any coach's caseload, which is member health
   data. This would not ship.
5. **In-memory H2, reloaded on every restart.** Fine for 5,000 members and an exercise; the
   10x growth in the brief needs a real database and the snapshot computed upstream.
6. **One run per day, triggered by hand.** It should be scheduled, idempotent per member per
   day, and resumable — a crash halfway through 936 members currently leaves no way to tell
   what was already cleared with the policy service. Re-running the same day creates a second
   set of attempt rows rather than reconciling with the first.
7. **`GET /api/outreach/runs` loads every attempt to count them.** Each run holds ~2,300
   attempt rows and the history endpoint walks them all to produce five numbers. It is fast
   enough at this size and wrong at any real size; it wants a grouped count query.
8. **The 138 members with no timezone** are surfaced to coaches but nothing fixes the root
   cause. They are invisible to every automated system Larkfield runs.
9. **Thin frontend tests.** Typechecked, not tested.

**Things I left out on purpose**, with reasons in `docs/DECISIONS.md`: a learned ranking
model, filling the call list to capacity, and messaging members silent over a fortnight.

---

## Time spent

About three and a half hours.

| | |
|---|---|
| Reading the brief, the data README and the policy stub | 20 min |
| Data analysis — the four questions in `PLAN.md` | 45 min |
| Backend: domain, ingest, snapshot, scoring, outreach, policy client | 70 min |
| Next.js coach view | 35 min |
| Tests | 25 min |
| Writing: plan, findings, decisions, this file | 35 min |

The analysis was worth the 45 minutes several times over. The day-four cliff and the
five-day recoverability window are what the whole design turns on, and both contradict the
framing in the brief — I would have built the wrong thing without them. Running the first
version of the ranking against the real data is also what caught it scheduling 359 calls to
members who had used the app that morning, which no amount of unit testing would have found.

## A note on the environment

The backend was written against Java 21 / Spring Boot 3.4 in a sandbox where **Maven Central
was blocked**, so it could not be compiled or run there. It has since been built and run on a
normal machine: it starts, loads the extract in about 1.5s, serves the morning lists, and
completes a live outreach run against the stub with the figures above. Being straight about
what is and is not verified:

- **The Next.js app builds and typechecks clean.** `npm run build` and `tsc --noEmit` both pass.
- **The Java parses clean.** Running `javac` without the dependencies still does full lexing,
  parsing and flow analysis, so I compiled all 87 source files and read every error that was
  not a cascade from a missing jar. That caught two real ones: an illegal multi-catch
  (`ZoneRulesException` is a subclass of `DateTimeException`) and a generic-inference failure
  in a comparator chain. Both are fixed. What remains is zero syntax errors, zero duplicate
  definitions, zero unreachable code.
- **It compiles, starts and runs.** MapStruct generates, the JPA queries execute, Spring
  wires up, and both the morning list and the outreach path produce the numbers quoted here.
- **The test suite passes: 73 tests, no failures.** That run used JDK 25 with
  `-Dlombok.version=1.18.42`, because the pinned Lombok 1.18.36 does not compile on JDK 25.
  The suite has not been run on JDK 21, the version the project targets.
- **The numbers quoted above are real.** They come from `analysis/verify_scoring.py`, an
  independent reimplementation of the same ranking rules, run against the real extract.
