import pandas as pd, numpy as np
D=__import__('os').path.join(__import__('os').path.dirname(__file__),'..','data')+'/'
m=pd.read_csv(D+'members.csv',parse_dates=['enrolled_at'])
e=pd.read_csv(D+'app_events.csv',parse_dates=['occurred_at'])
out=pd.read_csv(D+'outreach_log.csv',parse_dates=['sent_at'])
END=pd.Timestamp('2026-11-30T00:00:00Z')
e['d']=e.occurred_at.dt.floor('D')
act=e.groupby(['member_id','d']).size().rename('n').reset_index()
m['enr_d']=m.enrolled_at.dt.floor('D')
act=act.merge(m[['member_id','enr_d']],on='member_id')
# For each member-day observation point t (where member enrolled and t<=END-8d),
# compute gap = days since last activity, and whether active in next 7 days.
days=pd.date_range('2026-10-05','2026-11-22',freq='D',tz='UTC')
amap={}
for mid,g in act.groupby('member_id'): amap[mid]=set(g.d)
enr=dict(zip(m.member_id,m.enr_d))
rows=[]
for mid,ds in amap.items():
    en=enr[mid]
    srt=sorted(ds)
    for t in days:
        if t< en+pd.Timedelta(days=1) or t>END-pd.Timedelta(days=8): continue
        past=[x for x in srt if x<=t]
        if not past: continue
        gap=(t-past[-1]).days
        fut=any(en2>t and en2<=t+pd.Timedelta(days=7) for en2 in srt)
        rows.append((gap,fut,(t-en).days))
df=pd.DataFrame(rows,columns=['gap','returns7','tenure'])
print('observations',len(df))
print('\nP(active in next 7 days) by days-since-last-activity:')
g=df.groupby(df.gap.clip(0,14)).returns7.agg(['mean','size'])
for i,r in g.iterrows(): print(f'  gap {int(i):>2}{"+" if i==14 else " "} : {r["mean"]*100:5.1f}%  (n={int(r["size"]):>6})')
print('\nSame, split by tenure bucket:')
df['tb']=pd.cut(df.tenure,[-1,3,7,14,30,99],labels=['0-3','4-7','8-14','15-30','31+'])
p=df.pivot_table(index=df.gap.clip(0,10),columns='tb',values='returns7',aggfunc='mean',observed=True)*100
print(p.round(1))
