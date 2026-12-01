import json,re,collections
from pathlib import Path
root=Path(__file__).resolve().parent.parent/'diagnostics/map-compat';folder=root/'android-smoke'
rows=[json.loads(s)for s in(folder/'results.jsonl').read_text(encoding='utf8').splitlines()];cases=[]
import hashlib
for row in rows:
 if row['runtime_300_ticks']:continue
 token=hashlib.sha256(row['map'].encode()).hexdigest()[:20];log=folder/token/'runtime.log';text=log.read_text(encoding='utf8',errors='replace')if log.exists()else''
 fatal=re.findall(r'[^\n]*(?:FATAL EXCEPTION|Caused by:| E AndroidRuntime: java\.| E AndroidRuntime: com\.)[^\n]*',text)
 cases.append({'map':row['map'],'status':row['status'],'evidence':str(log),'fatal_excerpt':fatal[-8:],'classification':'NEEDS_REVIEW'})
result={'tested_standard_candidates':len(rows),'runtime_300_tick_milestones':sum(r['runtime_300_ticks']for r in rows),'exited_or_failed':len(cases),'milestone_rate':sum(r['runtime_300_ticks']for r in rows)/len(rows),'note':'Pre-race-fix version; directory-based standard candidates include scenarios. NOT full compatibility/visual/combat acceptance. V4>=95% not reached on this cohort.','failures':cases}
(root/'standard-android-pre-fix-summary.json').write_text(json.dumps(result,indent=2,ensure_ascii=False),encoding='utf8');print('Standard cohort:',len(rows),'milestones',result['runtime_300_tick_milestones'],'failed',len(cases))
