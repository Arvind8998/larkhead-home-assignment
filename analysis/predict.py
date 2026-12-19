import pandas as pd, numpy as np
D=__import__('os').path.join(__import__('os').path.dirname(__file__),'..','data')+'/'
m=pd.read_csv(D+'members.csv',parse_dates=['enrolled_at'])
e=pd.read_csv(D+'app_events.csv',parse_dates=['occurred_at'])
msg=pd.read_csv(D+'messages.csv',parse_dates=['sent_at'])
out=pd.read_csv(D+'outreach_log.csv',parse_dates=['sent_at'])
AS_OF=pd.Timestamp('2026-11-30T00:00:00Z')
m['tenure']=((AS_OF-m.enrolled_at).dt.total_seconds()//86400).astype(int)
ev=e.merge(m[['member_id','enrolled_at']],on='member_id')
ev['day']=((ev.occurred_at-ev.enrolled_at).dt.total_seconds()//86400).astype(int)
ev=ev[ev.day>=0]

# cohort: members with >=21 days tenure
coh=m[(m.tenure>=21)&(m.status=='active')].copy()
sub=ev[ev.member_id.isin(coh.member_id)]
# outcome: active in days 14-20
alive=sub[(sub.day>=14)&(sub.day<=20)].groupby('member_id').size()
coh['retained']=coh.member_id.map(alive).fillna(0)>0
print('cohort',len(coh),'retained rate',round(coh.retained.mean()*100,1),'%')

early=sub[sub.day<=3]
def feat(name,series):
    coh[name]=coh.member_id.map(series).fillna(0)
piv=early.pivot_table(index='member_id',columns='event_type',values='day',aggfunc='count').fillna(0)
for c in piv.columns: feat('e_'+c,piv[c])
feat('e_days',early.groupby('member_id').day.nunique())
feat('e_total',early.groupby('member_id').size())
# messages in first 3 days from member
mm=msg.merge(m[['member_id','enrolled_at']],on='member_id'); mm['day']=((mm.sent_at-mm.enrolled_at).dt.total_seconds()//86400).astype(int)
feat('e_member_msgs',mm[(mm.day<=3)&(mm.sender_type=='member')].groupby('member_id').size())
feat('e_coach_msgs',mm[(mm.day<=3)&(mm.sender_type=='coach')].groupby('member_id').size())
feat('e_ai_msgs',mm[(mm.day<=3)&(mm.sender_type=='ai_assistant')].groupby('member_id').size())

print('\nRetention rate by first-3-day behaviour:')
for c in [c for c in coh.columns if c.startswith('e_')]:
    g=coh.groupby(coh[c].clip(0,3))['retained'].agg(['mean','size'])
    print(f'\n-- {c}')
    for idx,row in g.iterrows():
        print(f'   {int(idx)}{"+" if idx==3 else " "}: {row["mean"]*100:5.1f}%  (n={int(row["size"])})')
print('\nby program'); print(coh.groupby('program').retained.agg(['mean','size']))
print('\nby device'); print(coh.groupby('device_os').retained.agg(['mean','size']))
print('\ntz missing'); print(coh.groupby(coh.timezone.isna()).retained.agg(['mean','size']))
