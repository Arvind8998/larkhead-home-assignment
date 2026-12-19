'use client';

import { useEffect, useState } from 'react';
import Link from 'next/link';
import { DEFAULT_DATE, describeError, fetchCoaches, fetchOverview, fetchStatus } from '@/lib/api';
import type { CoachSummary, DayOverview, IngestStatus } from '@/lib/types';

const REASON_LABELS: Record<string, string> = {
  SLIPPING: 'Activity dropping off',
  SILENT_IN_FRAGILE_WEEK: 'Quiet during the first week',
  CLINICAL_CHECK_IN: 'GLP-1 member stopped logging',
  AWAITING_COACH_REPLY: 'Waiting on a reply from us',
  WINDOW_CLOSING: 'Window about to close',
  AUTOMATION_EXHAUSTED: 'Automation already tried and failed',
  UNREACHABLE_BY_AUTOMATION: 'No automated message can reach them',
  NEVER_ACTIVATED: 'Never opened the app',
};

export default function HomePage() {
  const [coaches, setCoaches] = useState<CoachSummary[]>([]);
  const [overview, setOverview] = useState<DayOverview | null>(null);
  const [status, setStatus] = useState<IngestStatus | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [loading, setLoading] = useState(true);

  useEffect(() => {
    let cancelled = false;
    (async () => {
      try {
        const [c, o, s] = await Promise.all([
          fetchCoaches(DEFAULT_DATE),
          fetchOverview(DEFAULT_DATE),
          fetchStatus(),
        ]);
        if (cancelled) return;
        setCoaches(c);
        setOverview(o);
        setStatus(s);
      } catch (e) {
        if (!cancelled) setError(describeError(e));
      } finally {
        if (!cancelled) setLoading(false);
      }
    })();
    return () => {
      cancelled = true;
    };
  }, []);

  if (loading) return <div className="state">Loading {DEFAULT_DATE}…</div>;
  if (error) return <div className="state error">{error}</div>;
  if (!overview) return <div className="state">No data.</div>;

  const spare = overview.totalCallCapacity - overview.callsScheduled;

  return (
    <>
      <div className="page-head">
        <h1>Morning lists for {overview.date}</h1>
        <p>
          {overview.callsScheduled.toLocaleString()} calls across {overview.coaches} coaches, out of{' '}
          {overview.activeMembers.toLocaleString()} active members. Everyone not called is
          accounted for on their coach&rsquo;s page.
        </p>
      </div>

      <div className="stat-row">
        <div className="stat">
          <div className="value">{overview.callsScheduled.toLocaleString()}</div>
          <div className="label">Calls worth making</div>
          <div className="sub">
            of {overview.totalCallCapacity.toLocaleString()} slots available
          </div>
        </div>
        <div className="stat">
          <div className="value">{overview.inRecoverableWindow.toLocaleString()}</div>
          <div className="label">In the recoverable window</div>
          <div className="sub">Silent 3&ndash;5 days: at risk, still reachable</div>
        </div>
        <div className="stat">
          <div className="value">{overview.beyondRecovery.toLocaleString()}</div>
          <div className="label">Past recovery</div>
          <div className="sub">Over a fortnight silent; under 1% return</div>
        </div>
        <div className="stat">
          <div className="value">{overview.steady.toLocaleString()}</div>
          <div className="label">Steady</div>
          <div className="sub">Active in the last day; nothing needed</div>
        </div>
        <div className="stat">
          <div className="value">{overview.withoutTimezone.toLocaleString()}</div>
          <div className="label">No timezone on file</div>
          <div className="sub">Every automated message to them is blocked</div>
        </div>
      </div>

      {spare > 0 && (
        <>
          <div style={{ height: 16 }} />
          <div className="callout">
            <strong>{spare.toLocaleString()} call slots are deliberately unfilled.</strong> Only{' '}
            {overview.callsScheduled.toLocaleString()} members clear the bar for a call today.
            Most members who go quiet for a few days come back on their own — for anyone past
            their first fortnight, a three-day gap is ordinary behaviour, not a warning. Padding
            the lists to {overview.callCapacityPerCoach} each would mean calling people who used
            the app this morning, which is how a coach stops trusting the list. The spare time is
            better spent on longer conversations with the members who are on it.
          </div>
        </>
      )}

      <div className="section-head">
        <h2>Why today&rsquo;s calls are on the list</h2>
        <span className="note">one reason per member, the one that matters most</span>
      </div>
      <table className="grid">
        <thead>
          <tr>
            <th>Reason</th>
            <th className="num">Members</th>
          </tr>
        </thead>
        <tbody>
          {Object.entries(overview.callsByReason).map(([reason, count]) => (
            <tr key={reason}>
              <td>{REASON_LABELS[reason] ?? reason}</td>
              <td className="num">{count.toLocaleString()}</td>
            </tr>
          ))}
        </tbody>
      </table>

      <div className="section-head">
        <h2>Coaches</h2>
        <span className="note">most urgent work first</span>
      </div>
      <div className="coach-grid">
        {coaches.map((coach) => (
          <Link className="coach-tile" href={`/coach/${coach.coachId}`} key={coach.coachId}>
            <div className="cid">{coach.coachId}</div>
            <div className="cn">
              {coach.callsToday} {coach.callsToday === 1 ? 'call' : 'calls'} ·{' '}
              {coach.caseloadSize} members
            </div>
            {coach.urgentCount > 0 && (
              <span className="urgent-pill">{coach.urgentCount} urgent</span>
            )}
          </Link>
        ))}
      </div>

      {status && (
        <>
          <div className="section-head">
            <h2>System</h2>
          </div>
          <div className={`callout ${status.contactPolicyReachable ? '' : 'warn'}`}>
            {status.members.toLocaleString()} members, {status.appEvents.toLocaleString()} app
            events and {status.outreachRecords.toLocaleString()} prior outreach records loaded in{' '}
            {(status.loadMillis / 1000).toFixed(1)}s. Contact-policy service:{' '}
            <strong>{status.contactPolicyReachable ? 'reachable' : 'NOT REACHABLE'}</strong>
            {!status.contactPolicyReachable &&
              ' — start it with: python3 policy_stub/server.py --data ./data --port 8080'}
            {status.policyChecksMade > 0 &&
              ` · ${status.policyChecksMade.toLocaleString()} checks made, ${status.policyRetriesMade} retried`}
            .
          </div>
        </>
      )}
    </>
  );
}
