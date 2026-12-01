"""Summarize lifecycle evidence without turning sampled memory into exact-peak acceptance."""
import argparse,json,statistics
from pathlib import Path
p=argparse.ArgumentParser();p.add_argument('--directory',required=True);p.add_argument('--output',required=True);a=p.parse_args();folder=Path(a.directory)
result_file=folder/'result.json'
if result_file.exists():
 run=json.loads(result_file.read_text(encoding='utf8'));rows=run.get('cycle_samples',run.get('samples',[]))
 # desktop samples are cycle snapshots; Android samples are meminfo polling.
 if not rows or 'cycle'not in rows[0]:rows=run.get('cycle_samples',[])
else:
 run={};file=folder/'cycles-latest.jsonl'
 if not file.exists():file=folder/'diag/lifecycle/cycles.jsonl'
 rows=[json.loads(line)for line in file.read_text(encoding='utf8').splitlines()]
values=[r['java_used_bytes']for r in rows];n=len(values)
summary={'completed_result_available':result_file.exists(),'cycle_samples':n,'requested_cycles':run.get('requested_cycles'),'one_pid':run.get('single_process',run.get('mode')=='same_process_desktop' if run else None),'cycle_completion_marker':run.get('complete_marker'),'first_used_bytes':values[0]if n else None,'last_used_bytes':values[-1]if n else None,'first_last_growth_bytes':values[-1]-values[0]if n else None,'sample_range_bytes':max(values)-min(values)if n else None,'sampled_java_alloc_max_kib':run.get('sampled_java_alloc_max_kib'),'peak_measurement_exact':False,'note':'Post-requested-GC cycle snapshots. Small range does not prove zero retention. Never substitute committed heap/PSS for used bytes or infer Android from desktop.'}
if n>=2:
 xmean=(n+1)/2;mean=statistics.mean(values);denom=sum((i+1-xmean)**2 for i in range(n));summary['linear_slope_bytes_per_cycle']=sum((i+1-xmean)*(v-mean)for i,v in enumerate(values))/denom
if n>=6:summary['last_three_mean_minus_first_three_bytes']=statistics.mean(values[-3:])-statistics.mean(values[:3])
Path(a.output).write_text(json.dumps(summary,indent=2),encoding='utf8');print(json.dumps(summary))
