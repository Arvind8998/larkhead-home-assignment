'use client';

import { useEffect, useState } from 'react';
import { DEFAULT_DATE, describeError, fetchOutreachRuns, runOutreach } from '@/lib/api';
import type { OutreachRun } from '@/lib/types';

const OUTCOME_LABELS: Record<string, string> = {
  SENT: 'Cleared by policy and sent',
  BLOCKED_BY_POLICY: 'Blocked by the policy service',
  SUPPRESSED_BY_ENGINE: 'We decided not to ask',
  HELD_OUT: 'Held back for measurement',
  POLICY_UNAVAILABLE: 'Policy service unreachable — nothing sent',
  PLANNED: 'Planned (dry run, policy not called)',
};

const POLICY_REASON_LABELS: Record<string, string> = {
  quiet_hours: 'Quiet hours in the member’s timezone',
  frequency_limit: 'Already contacted within 24 hours',
  opted_out: 'Opted out of that channel',
  member_not_active: 'No longer an active member',
  timezone_unknown: 'No timezone on file',
  // Our own codes, when the service never gave an answer.
  no_response: 'No answer from the policy service — nothing sent',
  circuit_open: 'Policy service was down; we stopped calling it',
  request_rejected: 'Policy service rejected our request',
};

function CountTable({ title, counts }: { title: string; counts: Record<string, number> }) {
  const entries = Object.entries(counts);
  if (entries.length === 0) return null;
  return (
    <>
      <div className="section-head">
        <h2>{title}</h2>
      </div>
      <table className="grid">
        <tbody>
          {entries.map(([key, value]) => (
            <tr key={key}>
              <td>{POLICY_REASON_LABELS[key] ?? OUTCOME_LABELS[key] ?? key}</td>
              <td className="num">{value.toLocaleString()}</td>
            </tr>
          ))}
        </tbody>
      </table>
    </>
  );
}

export default function OutreachPage() {
  const [runs, setRuns] = useState<OutreachRun[]>([]);
  const [latest, setLatest] = useState<OutreachRun | null>(null);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    fetchOutreachRuns()
      .then((r) => {
        setRuns(r);
        if (r.length > 0) setLatest(r[0]);
      })
      .catch((e) => setError(describeError(e)));
  }, []);

  async function trigger(dryRun: boolean) {
    setBusy(true);
    setError(null);
    try {
      const run = await runOutreach(DEFAULT_DATE, dryRun);
      setLatest(run);
      setRuns(await fetchOutreachRuns());
    } catch (e) {
      setError(describeError(e));
    } finally {
      setBusy(false);
    }
  }

  return (
    <>
      <div className="page-head">
        <h1>Automated outreach</h1>
        <p>
          For members who did not make a coach&rsquo;s list and are still worth reaching. Every
          message is checked with the contact-policy service before anything is sent — one check
          per member, on the single channel we actually intend to use, because that service counts
          an <code>allow</code> as a send.
        </p>
      </div>

      <div className="controls">
        <button className="btn secondary" disabled={busy} onClick={() => trigger(true)}>
          Dry run (no policy calls)
        </button>
        <button className="btn" disabled={busy} onClick={() => trigger(false)}>
          Run for {DEFAULT_DATE}
        </button>
        {busy && <span className="muted">Working through the caseload…</span>}
      </div>

      {error && <div className="callout warn">{error}</div>}

      {latest && (
        <>
          <div className="stat-row">
            <div className="stat">
              <div className="value">{latest.plansMade.toLocaleString()}</div>
              <div className="label">Members considered for a message</div>
              <div className="sub">
                from {latest.candidatesConsidered.toLocaleString()} active members
              </div>
            </div>
            <div className="stat">
              <div className="value">{(latest.outcomeCounts.SENT ?? 0).toLocaleString()}</div>
              <div className="label">Cleared and sent</div>
            </div>
            <div className="stat">
              <div className="value">
                {(latest.outcomeCounts.BLOCKED_BY_POLICY ?? 0).toLocaleString()}
              </div>
              <div className="label">Blocked by policy</div>
            </div>
            <div className="stat">
              <div className="value">
                {(latest.outcomeCounts.SUPPRESSED_BY_ENGINE ?? 0).toLocaleString()}
              </div>
              <div className="label">We chose not to ask</div>
              <div className="sub">Saves a pointless call on a certain block</div>
            </div>
            <div className="stat">
              <div className="value">{(latest.outcomeCounts.HELD_OUT ?? 0).toLocaleString()}</div>
              <div className="label">Held back for measurement</div>
            </div>
          </div>

          {latest.dryRun && (
            <>
              <div style={{ height: 16 }} />
              <div className="callout">
                This was a dry run, so the policy service was never called. Nothing was sent and
                no member&rsquo;s frequency window was consumed.
              </div>
            </>
          )}

          <CountTable title="Outcomes" counts={latest.outcomeCounts} />
          <CountTable title="Why messages were not cleared" counts={latest.policyBlockReasons} />
          <CountTable title="Why we did not ask" counts={latest.engineSuppressionReasons} />
          <CountTable title="Channels chosen" counts={latest.channelCounts} />
          <CountTable title="Templates used" counts={latest.templateCounts} />
        </>
      )}

      {runs.length > 1 && (
        <>
          <div className="section-head">
            <h2>Previous runs</h2>
          </div>
          <table className="grid">
            <thead>
              <tr>
                <th>Run</th>
                <th>Date</th>
                <th>Mode</th>
                <th className="num">Considered</th>
                <th className="num">Sent</th>
                <th className="num">Blocked</th>
              </tr>
            </thead>
            <tbody>
              {runs.map((run) => (
                <tr key={run.id}>
                  <td>#{run.id}</td>
                  <td>{run.targetDate}</td>
                  <td>{run.dryRun ? 'dry run' : 'live'}</td>
                  <td className="num">{run.plansMade}</td>
                  <td className="num">{run.outcomeCounts.SENT ?? 0}</td>
                  <td className="num">{run.outcomeCounts.BLOCKED_BY_POLICY ?? 0}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </>
      )}
    </>
  );
}
