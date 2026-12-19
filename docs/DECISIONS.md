# Decision record

The five decisions that most shaped what got built, what else was on the table, and why I
went the way I did.

---

## 1. Rank by what a call can save, not by who is most disengaged

**Decision.** A member's priority is `probability they lapse without us` multiplied by
`how reachable they still are`, with the first number read from a lookup table measured off
the extract and the second a declared assumption about how far a conversation can reach.

**Alternatives considered.**

- *Rank by days since last activity.* This is roughly what scrolling a dashboard already
  produces. It puts the members who left three weeks ago at the top of every list, and they
  are the ones a call cannot reach: 0.5% of them come back.
- *Rank by lapse risk alone.* Better, and wrong in the same direction. Risk rises
  monotonically with silence, so the top of the list is still the people furthest gone.
- *Train a model on the eight weeks.* Tempting, and I decided against it on two grounds.
  The data shows no measurable effect from any intervention (`FINDINGS.md` §3), so a model
  would learn who lapses rather than who is worth calling — those are different targets, and
  optimising the first would tell coaches to call the unreachable. And a coach cannot argue
  with a gradient-boosted score. The coaching lead's warning was about trust, and an
  unarguable number is not a trustworthy one.

**Why this way.** The multiplication is the whole insight. Risk says who is in trouble;
reachability says whether anything can be done about it. A member silent four days at 67%
self-return outranks one silent three weeks at 0.5%, even though the second is far more
likely to be lost — because the first is the only one still in reach. Every row in the UI
shows both numbers and the arithmetic between them, so a coach who disagrees can say exactly
where.

**What it costs.** The reachability curve is an assumption, not a measurement, and I have
said so in the code and in the UI. If the holdout shows that calls to members silent eight
days do work, the curve is wrong and the ranking is wrong with it. That is the first thing I
would want to learn.

---

## 2. Do not fill the call list to capacity

**Decision.** A member has to clear a minimum score to earn a call. On 2026-11-30 that gives
375 calls across 40 coaches — a median of 10 each — with 825 of the 1,200 available slots
left deliberately empty.

**Alternatives considered.**

- *Take the top 30 per coach.* This was the first version, and running it against the real
  data is what killed it: 359 of the 1,200 members it scheduled had used the app **that same
  day**. A coach reaching row twelve and finding someone who logged breakfast that morning
  does not conclude that row twelve was a close call. They conclude the list is padded, and
  the coaching lead's "they'll stop using it within a week" arrives on day one.
- *Lower the bar until the slots fill.* Same outcome with extra steps.
- *Fill the remainder with a different kind of work* — new-member welcome calls, say.
  Probably right, and out of scope for three hours without knowing what else coaches do.

**Why this way.** The brief's premise is that coaches cannot reach everyone. On this data
that turns out to be false: the constraint is not capacity but knowing who to spend it on.
Most members who go quiet for a few days come back unaided, and for anyone past their first
fortnight a three-day gap is ordinary behaviour rather than a warning. Saying so plainly — and
showing the empty slots in the interface, with the reason — is more useful than manufacturing
work to fill them.

**What it costs.** It looks like under-delivery, and someone will ask why coaches are idle.
The home page answers that question before it is asked. If the real answer is that spare
capacity should go to deeper conversations or to a second tier of members, that is a decision
for the coaching lead, and the threshold is one line of configuration.

---

## 3. Ask the contact-policy service once per member, on one channel

**Decision.** The engine picks a single channel before asking, asks once, and accepts the
answer. It never tries email, then SMS, then push until something is permitted.

**Alternatives considered.**

- *Try channels in order until one is allowed.* The obvious design, and it is a trap. The
  service's own documentation says an allow counts as a send and assumes the message will go
  out. Probing four channels to find one that works would consume a member's 24-hour
  frequency window with three messages that never left the building — and the later,
  genuinely-wanted message would then be blocked by a limit we spent ourselves.
- *Ask speculatively to build a picture of who is contactable.* Same problem, at scale.

**Why this way.** The service is owned by another team and cannot be changed, so its
semantics are a constraint to design around rather than a detail to work around. Treating
`allow` as a commitment is the only reading that does not corrupt its state.

**Two consequences worth noting.** The engine filters out members it already knows are
opted out or have no timezone, instead of asking and receiving a certain block — at ten times
the member base that is tens of thousands of pointless requests a day against someone else's
service. And retries happen only on transport failures and 5xx, where the service states it
did not process the request; a 2xx is never retried in either direction. When the retries run
out, the member is skipped and recorded as `POLICY_UNAVAILABLE`. A message delayed a day is
recoverable; a message sent without clearance is not.

---

## 4. Message nearly everyone who is slipping, and stop at a fortnight

**Decision.** Automated outreach covers members silent 2 to 13 days who did not make a call
list, plus members who enrolled and never started. Past 13 days, nothing is sent.

**Alternatives considered.**

- *Touch everyone who is slipping, as the head of operations asked.* This is most of what
  got built — 936 members get a message on 2026-11-30 against 375 calls. The disagreement is
  only about the tail.
- *Include the 1,179 members silent over a fortnight.* They are 24% of the book, so including
  them would roughly triple the volume and look like a large win on any
  messages-sent dashboard. The extract says 0.5% of them return in a given week whether
  messaged or not, while 167 members have already replied STOP to SMS and 117 have
  unsubscribed from email. Those are permanent and they take the clinical messages with them.
  Trading a permanent channel for a 0.5% return is a bad trade made invisibly.

**Why this way.** The head of operations' instinct is right about coverage and wrong about
the tail, and the data is specific about where the line sits. Win-back messages still go to
members silent 6 to 13 days, at a slower cadence, because that population is cheap to reach
and not yet certainly lost. Past that the engine records the member as suppressed with the
reason, so the decision is visible on the outreach page rather than buried.

**What it costs.** Monthly message volume will fall, and if anyone is measured on messages
sent they will not like it. The client engagement page exists partly so that the conversation
can be had in terms of engagement rather than volume.

---

## 5. Hold back 10% of members now, so the six-week question has an answer

**Decision.** A deterministic hash of the member id assigns 10% of members to a holdout that
receives no automated outreach. Calls are included or not by configuration; the default
withholds only messages.

**Alternatives considered.**

- *No holdout; measure the before-and-after.* The standard approach and it would not survive
  contact with the facts. Engagement moves with cohort mix, client launches and seasonality,
  and two new employer clients start next quarter — any before-and-after comparison would be
  swamped by them.
- *Decide later, once the engine is running.* This is the one that actually destroys the
  measurement. A holdout chosen after someone has seen the early numbers is not a holdout. It
  has to be fixed before the treatment starts, which means now.
- *Hold back whole coaches or whole clients.* Cleaner against spillover between members, but
  40 coaches and 8 clients is far too few units for the comparison to mean anything, and
  withholding from a whole client is a conversation with that client.

**Why this way.** The head of product will ask in six weeks whether this worked, and
`FINDINGS.md` §3 shows the existing data cannot answer that question for the outreach already
running. Hashing rather than storing an assignment means the split is identical across
restarts and environments, with no state to drift.

**What it costs, and the part that needs a decision above my level.** Holding members back
from help has a real cost to those members, which is why the default withholds only automated
messages and never a coach's call — the weaker intervention, and the one the data gives least
reason to think is working. That also makes the measurement weaker, since the calls are the
thing most worth evaluating. Withholding calls too is one configuration value away, and it is
the coaching lead's and the clinical lead's call, not mine. Separately, the holdout will
depress the engagement number the account manager reports unless it is excluded from the
denominator; the client page says so on the page itself rather than in a footnote nobody
reads.

---

## Smaller decisions, briefly

- **GLP-1 members route to a human and never get automated weight or streak messaging.** A
  member who stops logging on GLP-1 may have stopped because of nausea, a dose change, or a
  prescription that never arrived. A cheerful nudge about their weigh-in is the wrong
  response to all three. Their suggested opener asks about the medication before it asks
  about the app, and sends the coach to the clinical team if that is where it goes.
- **An unanswered member message outranks everything.** 191 members last wrote into their
  coach thread and got no reply. That is our failure, not a retention signal, and the opener
  starts with the apology. For a GLP-1 member it does not stop there: an earlier version
  replaced the medication question with the apology, and two tests caught it by contradicting
  each other — one asserting the apology leads, the other that every GLP-1 opener raises the
  medication. Both were right. A member on GLP-1 who wrote in and heard nothing for a week is
  the most concerning row on the list, not the least, because the silence may be side effects
  and our not replying does not make that less likely. The coach apologises, answers what was
  asked, and still checks the medication before the call ends.
- **One reason per row, not four.** A list that gives a coach four explanations gives them
  none. The factors are all there behind a disclosure, for anyone who wants to argue.
- **Snapshot in the middle, not entities.** Scoring reads a flat immutable `EngagementSnapshot`
  and nothing else. With a tenfold increase in members coming, those figures will eventually
  be computed by a warehouse job rather than from CSVs in H2, and this way that swap does not
  touch the ranking, the API or the UI.
- **No learned model, no delivery system, no auth.** Three hours. The policy check is the part
  that had to be real, so it is.
