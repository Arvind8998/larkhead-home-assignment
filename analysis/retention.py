import pandas as pd, numpy as np
D=__import__('os').path.join(__import__('os').path.dirname(__file__),'..','data')+'/'
m=pd.read_csv(D+'members.csv',parse_dates=['enrolled_at'])
e=pd.read_csv(D+'app_events.csv',parse_dates=['occurred_at'])
AS_OF=pd.Timestamp('2026-11-30T00:00:00Z')
print('events on/after 11-30:',(e.occurred_at>=AS_OF).sum(),'of',len(e))
print('members enrolled on/after 11-30:',(m.enrolled_at>=AS_OF).sum())

ev=e.merge(m[['member_id','enrolled_at','program']],on='member_id')
ev['day']=((ev.occurred_at-ev.enrolled_at).dt.total_seconds()//86400).astype(int)
ev=ev[ev.day>=0]
# tenure available per member as of cutoff
m['tenure']=((AS_OF-m.enrolled_at).dt.total_seconds()//86400).astype(int)
print('\ntenure distribution'); print(m.tenure.describe())

# retention: of members with tenure>=d, fraction active on day d (any event)
act=ev.groupby(['member_id','day']).size().unstack(fill_value=0)
print('\nDay-by-day activation rate (members with enough tenure):')
rows=[]
for d in range(0,29):
    elig=m[m.tenure>d].member_id
    if len(elig)==0: continue
    sub=act.reindex(elig).fillna(0)
    rate=(sub.get(d,pd.Series(0,index=sub.index))>0).mean() if d in sub.columns else 0
    rows.append((d,len(elig),round(rate*100,1)))
for r in rows: print(f'day {r[0]:>2}  eligible {r[1]:>5}  active {r[2]:>5}%')
