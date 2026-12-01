import csv,json
from pathlib import Path
root=Path(__file__).resolve().parent.parent
matrix=root/'diagnostics/map-compat/map-matrix.csv'
rows=list(csv.DictReader(matrix.open(encoding='utf-8-sig')))
matched=0
for row in rows:
 if row['path']=='Maps/FrozenThrone/(2)Amazonia.w3x':
  row['android_stage']='RUNNING_300_TICKS_OBSERVED';row['runtime_300_ticks']='ANDROID_ONLY';row['failure_class']='NOT_FULL_COMPATIBILITY_ACCEPTED';matched+=1
if matched!=1:raise SystemExit('Amazonia inventory match was not unique')
with matrix.open('w',newline='',encoding='utf-8-sig') as f:
 writer=csv.DictWriter(f,fieldnames=rows[0].keys());writer.writeheader();writer.writerows(rows)
evidence={'map':'Maps/FrozenThrone/(2)Amazonia.w3x','device':'2d77a485','pid':27416,'request_log':'v4-picker-amazonia-start.log','runtime_log':'v4-picker-amazonia-runtime.log','observed_ticks':[1894,3815],'unit_count':108,'source':'real native picker launch, not batch','desktop_tested':False,'note':'Runtime milestone only; script errors/assets/combat/sound/peak memory not accepted. Does not establish 95% standard map compatibility.'}
(root/'diagnostics/map-compat/amazonia-runtime-evidence.json').write_text(json.dumps(evidence,indent=2),encoding='utf8')
print('Recorded one observed Android map runtime; remaining entries retain PENDING')
