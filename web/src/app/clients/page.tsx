'use client';

import { useEffect, useState } from 'react';
import { DEFAULT_DATE, describeError, fetchClientEngagement } from '@/lib/api';
import type { ClientEngagement } from '@/lib/types';

export default function ClientsPage() {
  const [rows, setRows] = useState<ClientEngagement[]>([]);
  const [error, setError] = useState<string | null>(null);
  const [loading, setLoading] = useState(true);

  useEffect(() => {
    fetchClientEngagement(DEFAULT_DATE)
      .then(setRows)
      .catch((e) => setError(describeError(e)))
      .finally(() => setLoading(false));
  }, []);

  if (loading) return <div className="state">Loading…</div>;
  if (error) return <div className="state error">{error}</div>;

  const totalMembers = rows.reduce((sum, r) => sum + r.activeMembers, 0);
  const totalEngaged = rows.reduce((sum, r) => sum + r.engagedLast7Days, 0);
  const totalHoldout = rows.reduce((sum, r) => sum + r.inMeasurementHoldout, 0);

  return (
    <>
      <div className="page-head">
        <h1>Client engagement</h1>
        <p>
          Renewals hang on these numbers, so any change to how members are contacted has to be
          visible per client before it reaches a renewal conversation rather than after.
        </p>
      </div>

      <div className="stat-row">
        <div className="stat">
          <div className="value">
            {totalMembers > 0 ? `${Math.round((totalEngaged / totalMembers) * 100)}%` : '—'}
          </div>
          <div className="label">Engaged in the last 7 days</div>
          <div className="sub">
            {totalEngaged.toLocaleString()} of {totalMembers.toLocaleString()} active members
          </div>
        </div>
        <div className="stat">
          <div className="value">{rows.length}</div>
          <div className="label">Clients</div>
          <div className="sub">Two more start next quarter</div>
        </div>
        <div className="stat">
          <div className="value">{totalHoldout.toLocaleString()}</div>
          <div className="label">In the measurement holdout</div>
          <div className="sub">Report engagement excluding these</div>
        </div>
      </div>

      <div className="section-head">
        <h2>By client</h2>
        <span className="note">engagement means any app activity in the window</span>
      </div>
      <table className="grid">
        <thead>
          <tr>
            <th>Client</th>
            <th className="num">Active members</th>
            <th className="num">Engaged (7d)</th>
            <th className="num">Rate (7d)</th>
            <th className="num">Rate (14d)</th>
            <th className="num">At risk</th>
            <th className="num">Holdout</th>
          </tr>
        </thead>
        <tbody>
          {rows.map((row) => (
            <tr key={row.clientId}>
              <td>{row.clientName}</td>
              <td className="num">{row.activeMembers.toLocaleString()}</td>
              <td className="num">{row.engagedLast7Days.toLocaleString()}</td>
              <td className="num">{(row.engagementRateLast7Days * 100).toFixed(1)}%</td>
              <td className="num">{(row.engagementRateLast14Days * 100).toFixed(1)}%</td>
              <td className="num">{row.atRisk.toLocaleString()}</td>
              <td className="num">{row.inMeasurementHoldout.toLocaleString()}</td>
            </tr>
          ))}
        </tbody>
      </table>

      <div style={{ height: 18 }} />
      <div className="callout">
        <strong>A note on the monthly report.</strong> The holdout is {totalHoldout.toLocaleString()}{' '}
        members who are deliberately receiving no automated outreach, so including them in the
        engagement denominator would show up as a dip nobody intended. Report the treatment group
        and state the holdout separately; the comparison between the two is the only thing that
        will answer whether this work made a difference.
      </div>
    </>
  );
}
