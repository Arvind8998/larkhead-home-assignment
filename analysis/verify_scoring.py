"""Reference implementation of the ranking, run against the real extract.

Mirrors RulesRetentionScorer / OutreachPlanner so the numbers quoted in the README and
FINDINGS are measured rather than guessed, and so the Java unit tests have expected values
that came from somewhere. Not part of the shipped application.
"""
import hashlib
import json
import os
from collections import Counter, defaultdict

import pandas as pd

HERE = os.path.dirname(os.path.abspath(__file__))
D = os.path.join(HERE, '..', 'data') + '/'
AS_OF = pd.Timestamp('2026-11-30T00:00:00Z')

RETURN = [
    [0.969, 0.881, 0.974, 0.995, 0.987],
    [0.923, 0.643, 0.918, 0.992, 0.985],
    [0.818, 0.477, 0.818, 0.986, 0.985],
    [0.758, 0.373, 0.656, 0.980, 0.985],
    [0.665, 0.373, 0.409, 0.967, 0.985],
    [0.498, 0.373, 0.207, 0.908, 0.984],
    [0.220, 0.373, 0.071, 0.590, 0.947],
    [0.101, 0.101, 0.045, 0.254, 0.101],
    [0.076, 0.076, 0.042, 0.138, 0.076],
    [0.060, 0.060, 0.037, 0.089, 0.060],
    [0.041, 0.041, 0.037, 0.029, 0.041],
    [0.030, 0.030, 0.037, 0.016, 0.030],
    [0.025, 0.025, 0.037, 0.013, 0.025],
    [0.021, 0.021, 0.021, 0.013, 0.021],
    [0.005, 0.005, 0.005, 0.005, 0.005],
]
REACH = [0.55, 0.70, 0.88, 1.00, 1.00, 0.95, 0.60, 0.35, 0.22, 0.15, 0.10, 0.07, 0.05, 0.04]

CAPACITY = 30
THRESHOLD = 0.25
HOLDOUT_PCT = 10
SALT = 'larkfield-retention-2026'


def tenure_bucket(t):
    return 0 if t <= 3 else 1 if t <= 7 else 2 if t <= 14 else 3 if t <= 30 else 4


def reach(gap):
    return REACH[gap] if 0 <= gap < len(REACH) else 0.0


def held_out(member_id):
    d = hashlib.sha256(f'{SALT}:{member_id}'.encode()).digest()
    return ((d[0] << 16) | (d[1] << 8) | d[2]) % 100 < HOLDOUT_PCT


def load():
    m = pd.read_csv(D + 'members.csv', parse_dates=['enrolled_at'])
    e = pd.read_csv(D + 'app_events.csv', parse_dates=['occurred_at'])
    ca = pd.read_csv(D + 'coach_assignments.csv', parse_dates=['effective_from'])
    msg = pd.read_csv(D + 'messages.csv', parse_dates=['sent_at'])
    out = pd.read_csv(D + 'outreach_log.csv', parse_dates=['sent_at'])
    cons = pd.read_csv(D + 'consent_events.csv', parse_dates=['occurred_at'])
    e = e[e.occurred_at < AS_OF]
    msg = msg[msg.sent_at < AS_OF]
    out = out[out.sent_at < AS_OF]
    cons = cons[cons.occurred_at <= AS_OF]
    return m, e, ca, msg, out, cons


def build_snapshots():
    m, e, ca, msg, out, cons = load()
    m = m[(m.status == 'active') & (m.enrolled_at < AS_OF)].copy()

    last_act = e.groupby('member_id').occurred_at.max()
    ca_cur = ca[ca.effective_from <= AS_OF].sort_values('effective_from').groupby('member_id').tail(1)
    coach = dict(zip(ca_cur.member_id, ca_cur.coach_id))

    co = msg[msg.thread_id.str.endswith('coach')]
    last_msg = co.sort_values('sent_at').groupby('member_id').tail(1)
    awaiting = {r.member_id: r.sent_at for r in last_msg.itertuples() if r.sender_type == 'member'}

    auto = out[out.source_system != 'coach']
    touches14 = auto[auto.sent_at >= AS_OF - pd.Timedelta(days=14)].groupby('member_id').size()
    calls = out[out.source_system == 'coach'].groupby('member_id').sent_at.max()

    act7 = e[e.occurred_at >= AS_OF - pd.Timedelta(days=7)].copy()
    act7['d'] = act7.occurred_at.dt.floor('D')
    days7 = act7.groupby('member_id').d.nunique()
    act14 = e[e.occurred_at >= AS_OF - pd.Timedelta(days=14)].copy()
    act14['d'] = act14.occurred_at.dt.floor('D')
    days14 = act14.groupby('member_id').d.nunique()

    optout = defaultdict(set)
    latest = cons.sort_values('occurred_at').groupby(['member_id', 'channel']).tail(1)
    for r in latest.itertuples():
        if r.event == 'opt_out':
            optout[r.member_id].add(r.channel)

    snaps = []
    for r in m.itertuples():
        la = last_act.get(r.member_id)
        gap = None if pd.isna(la) else (AS_OF - la).days
        aw = awaiting.get(r.member_id)
        cc = calls.get(r.member_id)
        snaps.append({
            'member_id': r.member_id, 'client_id': r.client_id, 'program': r.program,
            'tenure': (AS_OF - r.enrolled_at).days,
            'gap': gap,
            'tz': None if pd.isna(r.timezone) else r.timezone,
            'device': None if pd.isna(r.device_os) else r.device_os,
            'coach': coach.get(r.member_id),
            'days_awaiting': None if aw is None else (AS_OF - aw).days,
            'days_since_call': None if pd.isna(cc) else (AS_OF - cc).days,
            'touches14': int(touches14.get(r.member_id, 0)),
            'days7': int(days7.get(r.member_id, 0)),
            'days14': int(days14.get(r.member_id, 0)),
            'optout': optout.get(r.member_id, set()),
            'held_out': held_out(r.member_id),
        })
    return snaps


def score(s):
    if s['gap'] is None:
        sc = 0.72 if s['tenure'] >= 1 else 0.0
        if s['tenure'] > 10:
            sc *= 0.4
        return sc, 'NEVER_ACTIVATED'

    gap, ten = s['gap'], s['tenure']
    risk = 1 - RETURN[min(gap, 14)][tenure_bucket(ten)]
    sc = risk * reach(gap)

    fragile = 4 <= ten <= 7
    if fragile:
        sc *= 1.35
    clinical = s['program'] == 'GLP1'
    if clinical:
        sc *= 1.15
    exhausted = s['touches14'] >= 5 and gap >= 3
    if exhausted:
        sc *= 1.20
    no_tz = not s['tz']
    if no_tz:
        sc *= 1.25
    awaiting = s['days_awaiting'] is not None and s['days_awaiting'] <= 10
    if awaiting:
        sc += 0.45
    if s['days_since_call'] is not None and s['days_since_call'] < 3:
        sc *= 0.35

    if awaiting:
        reason = 'AWAITING_COACH_REPLY'
    elif fragile and gap >= 2:
        reason = 'SILENT_IN_FRAGILE_WEEK'
    elif clinical and gap >= 4:
        reason = 'CLINICAL_CHECK_IN'
    elif no_tz and gap >= 3:
        reason = 'UNREACHABLE_BY_AUTOMATION'
    elif exhausted:
        reason = 'AUTOMATION_EXHAUSTED'
    elif gap >= 5:
        reason = 'WINDOW_CLOSING'
    else:
        reason = 'SLIPPING'
    return sc, reason


def main():
    snaps = build_snapshots()
    for s in snaps:
        s['score'], s['reason'] = score(s)

    by_coach = defaultdict(list)
    for s in snaps:
        if s['coach']:
            by_coach[s['coach']].append(s)

    called, reasons = set(), Counter()
    per_coach_calls = {}
    for c, members in by_coach.items():
        ranked = sorted([x for x in members if x['score'] >= THRESHOLD],
                        key=lambda x: (-x['score'], x['member_id']))[:CAPACITY]
        per_coach_calls[c] = len(ranked)
        for x in ranked:
            called.add(x['member_id'])
            reasons[x['reason']] += 1

    print(f'Active members scored: {len(snaps)}')
    print(f'Coaches: {len(by_coach)}   call capacity: {len(by_coach) * CAPACITY}')
    print(f'Calls scheduled: {len(called)}')
    print(f'Spare call slots left unfilled: {len(by_coach) * CAPACITY - len(called)}')
    print(f'Median calls per coach: {sorted(per_coach_calls.values())[len(per_coach_calls)//2]}')
    print('\nCalls by primary reason:')
    for r, n in reasons.most_common():
        print(f'  {r:<28} {n:>5}')

    called_snaps = [s for s in snaps if s['member_id'] in called]
    gaps = Counter(min(s['gap'], 15) if s['gap'] is not None else -1 for s in called_snaps)
    print('\nCalled members by days silent (-1 = never activated):')
    for g in sorted(gaps):
        print(f'  {g:>3}: {gaps[g]:>5}')

    print('\nMean lapse risk of called members: '
          f'{sum(1 - RETURN[min(s["gap"],14)][tenure_bucket(s["tenure"])] for s in called_snaps if s["gap"] is not None) / max(1, sum(1 for s in called_snaps if s["gap"] is not None)):.3f}')

    # Outreach sizing
    eligible, suppressed = 0, Counter()
    for s in snaps:
        if s['member_id'] in called:
            continue
        gap = s['gap'] if s['gap'] is not None else s['tenure']
        activation = s['gap'] is None and s['tenure'] <= 5
        if not activation:
            if gap < 2:
                continue
            if gap > 13:
                suppressed['beyond recovery (>13 days silent)'] += 1
                continue
        if s['held_out']:
            suppressed['measurement holdout'] += 1
            continue
        if not s['tz']:
            suppressed['no timezone: policy would block'] += 1
            continue
        avail = [c for c in ('push', 'in_app', 'email', 'sms') if c not in s['optout']]
        if s['device'] is None and 'push' in avail:
            avail.remove('push')
        if not avail:
            suppressed['opted out of every channel'] += 1
            continue
        eligible += 1

    print(f'\nAutomated outreach candidates on 2026-11-30: {eligible}')
    print('Suppressed before asking policy:')
    for k, v in suppressed.most_common():
        print(f'  {k:<38} {v:>5}')
    print(f'\nTotal contacted today (calls + messages): {len(called) + eligible}'
          f'  of {len(snaps)} active members')

    summary = {
        'active_members': len(snaps),
        'coaches': len(by_coach),
        'calls_scheduled': len(called),
        'outreach_candidates': eligible,
        'reasons': dict(reasons),
        'suppressed': dict(suppressed),
    }
    with open(os.path.join(HERE, 'expected_2026-11-30.json'), 'w') as f:
        json.dump(summary, f, indent=2)


if __name__ == '__main__':
    main()
