import json
from pathlib import Path
root=Path(__file__).resolve().parent.parent/'diagnostics/map-compat'
java={r['map']:r for r in (json.loads(s) for s in (root/'desktop-metadata.jsonl').read_text(encoding='utf8').splitlines())}
storm={r['map']:r for r in (json.loads(s) for s in (root/'storm-desktop/desktop-metadata.jsonl').read_text(encoding='utf8').splitlines())}
if java.keys()!=storm.keys():raise SystemExit('Baseline map inventories differ')
differences=[]
for name,left in java.items():
 right=storm[name]
 if (left['metadataComplete'],left['lastStage'],left['failedStage'])!=(right['metadataComplete'],right['lastStage'],right['failedStage']):differences.append({'map':name,'java':left,'storm':right})
result={'maps':len(java),'different_stage_outcomes':len(differences),'differences':differences,'java_metadata_complete':sum(r['metadataComplete'] for r in java.values()),'storm_metadata_complete':sum(r['metadataComplete'] for r in storm.values()),'note':'Stage parity only. Parsed values not byte-compared and neither baseline renders or executes JASS.'}
(root/'backend-metadata-comparison.json').write_text(json.dumps(result,indent=2,ensure_ascii=False),encoding='utf8');print({k:v for k,v in result.items() if k!='differences'})
