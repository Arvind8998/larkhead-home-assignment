# AI session log

The brief asks for transcripts or logs from the AI tools used. This project was built in a
single working session with **Claude (Opus 5)** in an agentic setup — the model had shell
access, ran the analysis itself, and wrote the files directly, so there is no chat transcript
in the usual sense. What follows is the honest record of how the work went: what was asked,
what the model did, where it was wrong, and what I changed.

**Tool used:** Claude (Opus 5), agentic session with filesystem and shell access.
**Everything else:** none. No Copilot, no Cursor.

---

## How the session ran

### 1. Brief and data (20 min)

Read the PDF, pulled the Google Drive link out of its link annotations, downloaded and
unpacked the zip, read the data README and the policy stub's source.

Reading `policy_stub/server.py` rather than only its documentation was the single most
useful ten minutes of the session. Three things in it changed the design and are not
obvious from the README prose:

- `self.sent.setdefault(mid, []).append(t)` on the allow path — an allow mutates state. The
  README says "an allow counts as a send"; the source shows it is recorded immediately and
  closes a ±24-hour window. This is why the engine asks once, on one channel.
- `if self.rng.random() < 0.02: return 503` — the failure is injected *before* any policy
  logic, so a 503 genuinely means nothing was processed and is safe to retry. A 2xx is not.
- Quiet hours are `local.hour >= 21 or local.hour < 8`, and `timezone_unknown` blocks
  unconditionally. Hence scheduling sends at 09:30 local, and treating the 138 members with
  no timezone as a coach problem rather than a message problem.

### 2. Analysis (45 min)

I asked for four specific questions to be answered before any design — they are listed in
`PLAN.md`, written and committed first. The model wrote the pandas for each and I read the
output.

Two results changed the brief's framing, and both are in `docs/FINDINGS.md`:

- The drop-off is day 3→6, not week two. The brief says "gone by the end of their second
  week", which is true but describes the aftermath rather than the event.
- Self-return collapses at 5–7 days of silence. This is what makes "most disengaged first"
  the wrong sort.

The third result I nearly did not ask for and am glad I did: **no measurable lift from
either calls or automated messages**, matched on how long the member had been silent. That
negative finding is what motivated the holdout, and it is the thing I would have missed by
going straight to building.

### 3. Building (105 min)

Backend first, then the Next.js app. The model wrote most of the code; I directed the
architecture and the product decisions.

### 4. Writing and packaging (35 min)

---

## Where the AI got it wrong, and what I changed

**The call list filled to capacity, and that was wrong.** The first ranking took the top 30
per coach. Running it against the real data showed 1,200 calls scheduled — of which **359
were to members who had used the app that same day**. The model had produced a list that
technically ranked correctly and would have destroyed coach trust in a week, which is the
exact failure the coaching lead warned about in the brief.

The fix was a minimum score to earn a call, which drops the day to 375 calls and leaves 825
slots deliberately empty. That is now the thing the home page leads with. Worth being clear
that neither the model nor I spotted this by reading the code — it surfaced only because the
ranking was run against the real 5,000 members and the output was examined. Unit tests would
not have caught it; every individual score was correct.

**The reachability curve was presented as if measured.** Early drafts of the scoring
comments described the curve that discounts risk by recoverability as though it came from the
data. It does not — nothing in the extract can measure it, precisely because of the
no-lift finding. I had the code, the UI and the README changed to label it as an assumption
and to name it as the first thing the holdout should replace.

**GLP-1 handling was initially cosmetic.** The first version added a score multiplier for
GLP-1 members and called the clinical lead's note addressed. A multiplier is not thoughtful
treatment. What the note actually implies is that silence on that programme may be a
medication problem, so: the openers lead with how the medication is sitting with the member
before anything about logging, the coach is told to hand over to the clinical team if that is
where it goes, and the automated template set excludes every meal, weight and streak message.

**Five bugs, every one found by running it.** The static review — reading the code, checking
every MapStruct mapping by hand, compiling without a classpath to catch syntax errors — found
two genuine compile errors and nothing else. Running the thing found: a lazy-loading failure
on a live endpoint; a missing circuit breaker that turned a dead dependency into a
twenty-two-minute run; a diagnostic string two characters longer than its column, which
aborted a whole run; a reason code that would have made the run summary useless; and finally a
missing `Content-Length` header.

The last one is the instructive one. The code read correctly, the request matched the
service's documented contract field for field, and `curl` with the identical body succeeded.
The bug was that the body went out chunked — and the service is a Python HTTP/1.0 handler with
no chunked support, so it read zero bytes and rejected every member identically. Nothing short
of putting it on the wire would have found that. Worth stating plainly, because an AI will
tell you code looks right, and looking right is not the same as working.

**Early drafts over-claimed in prose.** A README that said the system "identifies at-risk
members and drives re-engagement" was rewritten to say what is measured, what is assumed, and
what is not known. The brief's hardest question is the head of product's, and it deserves an
honest answer rather than a confident one.

---

## What the AI was genuinely good at

- Reading the policy stub's source and drawing out the behavioural constraints before any
  code was written.
- Turning four analysis questions into correct pandas quickly, so the measurement happened
  before the design rather than after it.
- Writing the independent reimplementation of the ranking (`analysis/verify_scoring.py`) that
  cross-checks the Java and produced every figure quoted in the README. Having two
  implementations from the same spec caught two sign errors in the scoring.
- Volume of boilerplate: entities, DTOs, mappers, repositories.

## What still needed a human

Every decision in `docs/DECISIONS.md`. The model will happily rank, fill the list, and
produce something that looks finished. Deciding *not* to fill 825 call slots, *not* to
message a quarter of the book, and to hold 10% of members back from help are product calls
with costs attached, and they are the ones the brief is actually about.

---

## A note on the environment

The first build ran in a sandbox whose network policy blocked `repo.maven.apache.org`, so Maven
never resolved a dependency and **the Java could not be compiled or run there**. The Next.js
app was built and typechecked normally.

What I did instead, rather than shipping unexamined code: ran `javac` over all 87 source
files with no classpath at all. Every external type fails to resolve, but lexing, parsing and
flow analysis still run, so filtering the 908 errors down to the ones that were not cascades
from a missing jar is a real check. It found two genuine bugs the model had written and I had
read past:

- an illegal multi-catch in `OutreachPlanner` — `ZoneRulesException` extends
  `DateTimeException`, so catching both is a compile error;
- a generic-inference failure in a `Comparator.comparingLong(...).reversed().thenComparing(...)`
  chain in `EngagementMetricsService`.

I also checked every MapStruct mapping by hand against the record components on both sides,
since the build sets `unmappedTargetPolicy=ERROR` and a missed field would fail the build.

That left everything requiring the dependencies — annotation processing, the JPA queries,
Spring wiring, the test suite — unverified at that point. The project has since been built and
run on a normal machine, which is where the runtime bugs described above were found, and the
test suite passes there: 73 tests, no failures, on JDK 25 with Lombok overridden to 1.18.42.
The README records the same status.
