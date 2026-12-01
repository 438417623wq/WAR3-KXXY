from prepare_map_retry import select
matrix=[{'path':'Maps/A.w3x','sha256':'aaa'},{'path':'Maps/B.w3x','sha256':'bbb'},{'path':'Maps/C.w3x','sha256':'ccc'}]
records=[{'map':'Maps/A.w3x','sha256':'aaa','status':'HARNESS_ERROR','runtime_300_ticks':False},{'map':'Maps/B.w3x','sha256':'bbb','status':'TIMEOUT','runtime_300_ticks':False},{'map':'Maps/C.w3x','sha256':'ccc','status':'RUN_300_TICKS','runtime_300_ticks':True}]
assert [r['path']for r in select(matrix,records,{'HARNESS_ERROR'})]==['Maps/A.w3x']
assert len(select(matrix,records,{'HARNESS_ERROR','TIMEOUT'}))==2
for bad in ([dict(records[0],sha256='changed')],[records[0],records[0]],[dict(records[0],runtime_300_ticks=True)]):
 try:select(matrix,bad,{'HARNESS_ERROR'});raise AssertionError('Invalid evidence accepted')
 except ValueError:pass
assert records[0]['status']=='HARNESS_ERROR','Source evidence mutated'
print('PASS: retry selection isolates requested failures, preserves originals, rejects changed hashes, duplicates and contradictory milestones')
