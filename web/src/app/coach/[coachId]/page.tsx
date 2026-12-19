'use client';

import { use, useEffect, useState } from 'react';
import Link from 'next/link';
import CallRow from '@/components/CallRow';
import { DEFAULT_DATE, describeError, fetchMorningList } from '@/lib/api';
import type { MorningList } from '@/lib/types';

export default function CoachPage({ params }: { params: Promise<{ coachId: string }> }) {
  const { coachId } = use(params);
  const [list, setList] = useState<MorningList | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [loading, setLoading] = useState(true);
  const [showNext, setShowNext] = useState(false);

  useEffect(() => {
    let cancelled = false;
    setLoading(true);
    (async () => {
      try {
        const data = await fetchMorningList(coachId, DEFAULT_DATE);
        if (!cancelled) setList(data);
      } catch (e) {
        if (!cancelled) setError(describeError(e));
      } finally {
        if (!cancelled) setLoading(false);
      }
    })();
    return () => {
      cancelled = true;
    };
  }, [coachId]);

  if (loading) return <div className="state">Loading {coachId}&rsquo;s list…</div>;
  if (error) return <div className="state error">{error}</div>;
  if (!list) return <div className="state">No list.</div>;

  return (
    <>
      <div className="page-head">
        <h1>
          {list.coachId} &middot; {list.calls.length}{' '}
          {list.calls.length === 1 ? 'call' : 'calls'} today
        </h1>
        <p>
          {list.date} &middot; caseload of {list.caseloadSize} members &middot; room for{' '}
          {list.callCapacity} calls. Ordered by how many members the call is likely to keep, not
          by how disengaged they are.
        </p>
      </div>

      {list.spareCapacity > 0 && (
        <div className="callout" style={{ marginBottom: 18 }}>
          <strong>{list.spareCapacity} of your {list.callCapacity} slots are free.</strong> Nobody
          else on your caseload clears the bar for a call today. The rest are either steady, being
          messaged automatically, or past the point where contact brings them back — the breakdown
          is at the bottom of this page.
        </div>
      )}

      {list.calls.length === 0 ? (
        <div className="callout">Nothing on your caseload needs a call today.</div>
      ) : (
        <div className="calls">
          {list.calls.map((candidate) => (
            <CallRow candidate={candidate} key={candidate.member.memberId} />
          ))}
        </div>
      )}

      {list.nextInLine.length > 0 && (
        <>
          <div className="section-head">
            <h2>Next in line</h2>
            <span className="note">
              below the bar — only worth calling if you have time to spare
            </span>
          </div>
          {!showNext ? (
            <button className="btn secondary" onClick={() => setShowNext(true)}>
              Show {list.nextInLine.length} more
            </button>
          ) : (
            <div className="calls">
              {list.nextInLine.map((candidate) => (
                <CallRow candidate={candidate} key={candidate.member.memberId} />
              ))}
            </div>
          )}
        </>
      )}

      <div className="section-head">
        <h2>Everyone you are not calling</h2>
        <span className="note">so the list has nothing hidden in it</span>
      </div>
      <div className="leftoff">
        <div>
          <div className="n">{list.notCalled.steady}</div>
          <div className="k">Steady — active in the last day</div>
        </div>
        <div>
          <div className="n">{list.notCalled.atRiskHandedToAutomation}</div>
          <div className="k">Slipping — handed to automated outreach</div>
        </div>
        <div>
          <div className="n">{list.notCalled.beyondRecovery}</div>
          <div className="k">Over a fortnight silent — past recovery</div>
        </div>
        <div>
          <div className="n">{list.notCalled.inMeasurementHoldout}</div>
          <div className="k">Held back to measure whether any of this works</div>
        </div>
      </div>

      <p className="muted" style={{ fontSize: 13, marginTop: 14 }}>
        Members below a priority of {list.callThreshold.toFixed(2)} are not listed as calls.{' '}
        <Link href="/">Back to all coaches</Link>
      </p>
    </>
  );
}
