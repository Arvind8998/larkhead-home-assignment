"""Rebuild ReturnProbabilityTable from the extract: support counts, pooling, isotonic fit.

The shipped table was transcribed straight from measured cells. Several sit on a handful of
observations, and that noise made the curve rise as silence lengthened — a member silent five
days in their first week scoring likelier to return than one silent four days. That cannot be
true. It is noise read as signal, and it distorts the ranking exactly where the product cares
most. A unit test caught five such inversions.

Three corrections, in order:

1. Cells with thin support fall back to the all-tenure curve for that level of silence, which
   has thousands of observations behind it. A cell with eight observations should not override
   one with four thousand.
2. Structurally impossible cells — silent longer than the tenure bucket allows — carry the
   last real value forward rather than reading as zero. "Cannot happen" is not "never returns".
3. Each column is then fitted non-increasing by pool-adjacent-violators, weighted by support,
   so any residual wobble is resolved toward the better-supported neighbour.
"""
import os

import pandas as pd

D = os.path.join(os.path.dirname(__file__), '..', 'data') + '/'
BUCKETS = ['0-3', '4-7', '8-14', '15-30', '31+']
BUCKET_MAX_TENURE = [3, 7, 14, 30, 10_000]
MIN_SUPPORT = 50


def tenure_bucket(t):
    return 0 if t <= 3 else 1 if t <= 7 else 2 if t <= 14 else 3 if t <= 30 else 4


def observations():
    m = pd.read_csv(D + 'members.csv', parse_dates=['enrolled_at'])
    e = pd.read_csv(D + 'app_events.csv', parse_dates=['occurred_at'])
    e['d'] = e.occurred_at.dt.floor('D')
    acts = {mid: sorted(set(g.d)) for mid, g in e.groupby('member_id')}
    enr = dict(zip(m.member_id, m.enrolled_at.dt.floor('D')))
    rows = []
    for t in pd.date_range('2026-10-05', '2026-11-22', freq='D', tz='UTC'):
        horizon = t + pd.Timedelta(days=7)
        for mid, days in acts.items():
            en = enr[mid]
            if t < en:
                continue
            past = [x for x in days if x <= t]
            if not past:
                continue
            rows.append(((t - past[-1]).days, tenure_bucket((t - en).days),
                         any(t < x <= horizon for x in days)))
    return pd.DataFrame(rows, columns=['silent', 'bucket', 'returned'])


def pava(values, weights):
    """Nearest non-increasing fit, weighted. Pool adjacent violators."""
    blocks = []
    for v, w in zip(values, weights):
        blocks.append([v * w, w, 1])
        while len(blocks) > 1 and blocks[-2][0] / blocks[-2][1] < blocks[-1][0] / blocks[-1][1] - 1e-12:
            a, b = blocks.pop(), blocks.pop()
            blocks.append([a[0] + b[0], a[1] + b[1], a[2] + b[2]])
    out = []
    for total, weight, length in blocks:
        out.extend([total / weight] * length)
    return out


def main():
    df = observations()
    df['silent'] = df.silent.clip(0, 14)

    overall = df.groupby('silent').returned.agg(['mean', 'size'])
    raw = df.groupby(['silent', 'bucket']).returned.agg(['mean', 'size'])

    print(f'All-tenure curve (the well-supported prior):')
    for s in range(15):
        print(f'  silent {s:>2}: {overall.loc[s, "mean"]:.3f}  (n={int(overall.loc[s, "size"]):,})')

    pooled, weights, notes = {}, {}, []
    for b in range(5):
        for s in range(15):
            n = int(raw.loc[(s, b), 'size']) if (s, b) in raw.index else 0
            if s > BUCKET_MAX_TENURE[b]:
                # Unreachable: a member cannot have been silent longer than they have been
                # enrolled. Carrying the last real value forward would leave a confusingly
                # high number sitting in a cell nobody can land on; the population curve is
                # the honest "we have no information here" answer.
                pooled[(s, b)] = overall.loc[s, 'mean']
                weights[(s, b)] = 1
                notes.append((s, b, n, 'unreachable: silent longer than enrolled'))
            elif n >= MIN_SUPPORT:
                pooled[(s, b)] = raw.loc[(s, b), 'mean']
                weights[(s, b)] = n
            else:
                pooled[(s, b)] = overall.loc[s, 'mean']
                weights[(s, b)] = max(n, 1)
                notes.append((s, b, n, f'thin (n={n}): pooled to the all-tenure curve'))

    print(f'\nCells not taken at face value ({len(notes)} of 75):')
    for s, b, n, why in notes[:14]:
        print(f'  silent {s:>2}, tenure {BUCKETS[b]:>5}: {why}')
    if len(notes) > 14:
        print(f'  ... and {len(notes) - 14} more')

    fitted = {}
    for b in range(5):
        fit = pava([pooled[(s, b)] for s in range(15)], [weights[(s, b)] for s in range(15)])
        for s in range(15):
            fitted[(s, b)] = fit[s]

    assert all(fitted[(s, b)] <= fitted[(s - 1, b)] + 1e-9
               for b in range(5) for s in range(1, 15)), 'still not monotonic'

    print('\nFinal table:')
    print(f'{"silent":>7} ' + ''.join(f'{n:>9}' for n in BUCKETS))
    for s in range(15):
        print(f'{s:>7} ' + ''.join(f'{fitted[(s, b)]:>9.3f}' for b in range(5)))

    labels = ['silent 0 days'] + [str(i) for i in range(1, 14)] + ['14 or more']
    print('\nJava literal:')
    for s in range(15):
        cells = ', '.join(f'{fitted[(s, b)]:.3f}' for b in range(5))
        print(f'            {{{cells}}}, // {labels[s]}')
    print('\nmonotonic: OK')


if __name__ == '__main__':
    main()
