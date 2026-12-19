# Plan — keeping members past week one

Written before building. Committed first.

## The problem, as I read it

Coaches have 30 calls a day against 125 members each. The question is not "who is
disengaged" — it is **"which call today changes an outcome"**. Those are different lists,
and the difference is the whole product.

## What I will check in the data first (30 min)

1. **When does the drop happen?** Activity rate by tenure day. If the cliff is week 2, the
   intervention is week 2. If it is day 4, everything downstream changes.
2. **Is a lapse recoverable?** For a member silent for N days, what is the chance they come
   back on their own within 7 days? This gives me the window where a call can matter.
3. **Does outreach already work?** Compare return rates for members who got a call or an
   automated nudge against those who did not, matched on how long they had been silent.
4. **How much noise is already going out?** Touches per member per fortnight, and how many
   members are already being heavily messaged while still drifting away.

These four answers decide the ranking. I am not going to invent a score and then justify it.

## What I will build

**1. Morning list (web view).** One page per coach. Ranked by *expected members saved*,
not by how disengaged someone is — a member who has been gone 14 days is more disengaged
and less worth a call than one who went quiet on Tuesday. Each row carries: the member, the
one fact that put them on the list, how long the window stays open, and a suggested opener.
Capped at the real capacity (30). Below the cap, the list says plainly who it is *not*
asking the coach to call and what happens to them instead — a list is only trusted if its
omissions are visible.

**2. Automated outreach** for everyone who did not make the cut and is still reachable.
Every message goes through `POST /check` first. The policy service treats an `allow` as a
send, so I check **once per member per day, for the single channel I actually intend to
use** — no probing channels until one says yes. Decisions and block reasons are all
recorded, because "we sent 400 and 120 were blocked on quiet hours" is the thing operations
will ask about in week two.

**3. First-week proposal** (one paragraph, in the README), driven by finding #1.

## Architecture

Java 21 / Spring Boot 3 + React (TypeScript) front end. Layered, with DTOs at the edges and
MapStruct mappers between entity and DTO — the scoring rules are the part of this that will
change weekly, so they live behind an interface with the thresholds in configuration rather
than scattered through services. CSVs load into in-memory H2 at startup: the brief's 10x
growth means the ingest and the scoring must not assume one machine forever, so scoring runs
off a per-member snapshot that could come from a warehouse later without the ranking code
changing.

## The disagreements in the brief, and where I will land

- **Coaching lead (a list they trust)** — this one wins. A list that is wrong twice loses the
  coach permanently, so I rank for precision and show the reason for every row.
- **Head of operations (touch everyone)** — partly. I will send to everyone who is still
  reachable, and I will stop at the point where the data says a message changes nothing. If
  the analysis shows a group that does not come back regardless, messaging them buys opt-outs,
  not engagement, and opt-outs are permanent.
- **Clinical lead (GLP-1)** — a GLP-1 member who stops logging may have stopped because of
  side effects. That is a human conversation, not a streak nudge. GLP-1 members route to a
  coach by preference and never receive automated cheerleading about weight.
- **Account manager (report can't drop)** — I will expose per-client engagement so the change
  is measurable per client before it reaches a renewal conversation.
- **Head of product (did this work?)** — a holdout from day one. If check #3 shows the current
  outreach has no measurable effect, then the only way to answer him in six weeks is to have
  withheld something deliberately, and that has to be decided now, not in week five.

## Scope, and what I am deliberately leaving out

Three hours. In: the ranked list, the web view, the outreach path with real policy calls,
tests on the scoring and the policy client, the proposal. Out: auth, a real database,
message delivery (the send is logged, not sent), coach feedback capture, and a learned model
— the ranking is an explicit rules model, because a coach has to be able to argue with it,
and 8 weeks of synthetic data would not support a trustworthy learned one anyway.

## Order of work

1. This plan. 2. Data analysis → write findings down. 3. Ingest + domain + snapshot.
4. Scoring + morning list API. 5. Web view. 6. Outreach + policy client. 7. Tests.
8. README, decision record, AI logs.
