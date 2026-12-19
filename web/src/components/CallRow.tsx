'use client';

import type { CallCandidate } from '@/lib/types';

const URGENT_REASONS = new Set(['AWAITING_COACH_REPLY', 'SILENT_IN_FRAGILE_WEEK']);

function windowLabel(candidate: CallCandidate): { text: string; tone: string } {
  const left = candidate.daysLeftInWindow;
  if (left === null || left === undefined) {
    return { text: 'No window', tone: 'closing' };
  }
  if (left <= 0) {
    return { text: 'Window shut', tone: 'closing' };
  }
  if (left === 1) {
    return { text: '1 day left', tone: 'closing' };
  }
  return { text: `${left} days left`, tone: left <= 2 ? 'closing' : 'open' };
}

function lastSeen(candidate: CallCandidate): string {
  const days = candidate.member.daysSinceLastActivity;
  if (days === null || days === undefined) {
    return 'never used the app';
  }
  if (days === 0) {
    return 'active today';
  }
  return days === 1 ? 'last active yesterday' : `last active ${days} days ago`;
}

export default function CallRow({ candidate }: { candidate: CallCandidate }) {
  const win = windowLabel(candidate);
  const tone = candidate.clinicalHandling
    ? 'clinical'
    : URGENT_REASONS.has(candidate.reasonCode)
      ? 'urgent'
      : '';

  return (
    <article className={`call ${tone}`}>
      <div className="call-top">
        <div className="rank">{candidate.rank}</div>

        <div>
          <div className="call-id">
            <span className="member-id">{candidate.member.memberId}</span>
            <span className={`tag program-${candidate.member.program}`}>
              {candidate.member.programLabel}
            </span>
            <span className="tag plain">day {candidate.member.tenureDays}</span>
            {candidate.member.heldOut && <span className="tag plain">holdout</span>}
          </div>

          <p className="headline">{candidate.reasonHeadline}</p>

          <p className="meta">
            {candidate.member.clientName} · {lastSeen(candidate)} ·{' '}
            {candidate.member.activeDaysLast7} active {candidate.member.activeDaysLast7 === 1 ? 'day' : 'days'} in
            the last week
            {candidate.member.automatedTouchesLast14 > 0 &&
              ` · ${candidate.member.automatedTouchesLast14} automated ${
                candidate.member.automatedTouchesLast14 === 1 ? 'message' : 'messages'
              } in a fortnight`}
          </p>
        </div>

        <div className="call-right">
          <span className={`window ${win.tone}`}>{win.text}</span>
          <span className="risk">{Math.round(candidate.lapseRisk * 100)}% lapse risk</span>
        </div>
      </div>

      <div className="opener">
        <span className="opener-label">How to open</span>
        {candidate.suggestedOpener}
      </div>

      <details className="why">
        <summary>Why this member, and why here in the order</summary>
        <div className="factors">
          {candidate.factors.map((factor, index) => (
            <div className="factor" key={`${factor.label}-${index}`}>
              <div>
                <div className="flabel">{factor.label}</div>
                <div className="fdetail">{factor.detail}</div>
              </div>
              <div className="fvalue">
                {factor.contribution !== 0
                  ? `${factor.contribution > 0 ? '+' : ''}${factor.contribution.toFixed(2)}`
                  : `×${factor.multiplier.toFixed(2)}`}
              </div>
            </div>
          ))}
          <div className="factor">
            <div>
              <div className="flabel">Priority</div>
              <div className="fdetail">{candidate.reasonDetail}</div>
            </div>
            <div className="fvalue">{candidate.score.toFixed(3)}</div>
          </div>
        </div>
      </details>
    </article>
  );
}
