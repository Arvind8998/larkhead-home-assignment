import pandas as pd, numpy as np
D=__import__('os').path.join(__import__('os').path.dirname(__file__),'..','data')+'/'
m=pd.read_csv(D+'members.csv',parse_dates=['enrolled_at'])
e=pd.read_csv(D+'app_events.csv',parse_dates=['occurred_at'])
out=pd.read_csv(D+'outreach_log.csv',parse_dates=['sent_at'])
ca=pd.read_csv(D+'coach_assignments.csv',parse_dates=['effective_from'])
AS=pd.Timestamp('2026-11-30T00:00:00Z')
e=e[e.occurred_at<AS]; out=out[out.sent_at<AS]
last=e.groupby('member_id').occurred_at.max()
m['gap']=((AS-m.member_id.map(last)).dt.total_seconds()//86400)
m['tenure']=((AS-m.enrolled_at).dt.total_seconds()//86400).astype(int)
act=m[(m.status=='active')&(m.tenure>=0)]
print('active members with tenure>=0:',len(act))
print('\nGap distribution on 2026-11-30 (NaN = never active):')
print(act.gap.fillna(-1).clip(-1,15).value_counts().sort_index())
print('\nIn recoverable window gap 3-5:',((act.gap>=3)&(act.gap<=5)).sum())
print('gap 3-5 AND tenure<=14:',((act.gap>=3)&(act.gap<=5)&(act.tenure<=14)).sum())
print('gap>=7 (likely lost):',(act.gap>=7).sum())
print('gap 0-2 (fine):',(act.gap<=2).sum())
# outreach volume in last 14d
recent=out[out.sent_at>=AS-pd.Timedelta(days=14)]
v=recent.groupby('member_id').size()
print('\nAutomated+coach touches per member, last 14d:'); print(v.describe())
print('members with >=6 touches in 14d:',(v>=6).sum())
# coaches
lastca=ca.sort_values('effective_from').groupby('member_id').tail(1)
act=act.merge(lastca[['member_id','coach_id']],on='member_id',how='left')
w=act[(act.gap>=3)&(act.gap<=5)].groupby('coach_id').size()
print('\nPer-coach count in recoverable window:'); print(w.describe())
print('\n40 coaches x 30 calls = 1200 call capacity/day')
