from runtime_failure_signatures import classify_record
base={'status':'EXIT_WITHOUT_300_TICKS','runtime_300_ticks':False}
r=classify_record(base,'Warning: Bad shader\nUnable to spawn jass thread for function name: abilities_main')
assert r['outcome']=='EXIT_UNCLASSIFIED'and not r['observed_signatures'],'Nonfatal warning misclassified'
r=classify_record(base,'Warning: Bad shader\nException in thread "LWJGL Application" java.lang.NullPointerException\nCannot invoke "CItem.getX()" because "whichWidget" is null')
assert 'NULL_SIMULATION_OBJECT'in r['observed_signatures']and 'SHADER_COMPILE_FAILURE'not in r['observed_signatures']
r=classify_record({'status':'HARNESS_ERROR','error':'[WinError 1455] 页面文件太小','runtime_300_ticks':False},'')
assert r['outcome']=='INFRASTRUCTURE_ERROR'and 'HOST_PAGING_ERROR'in r['observed_signatures']
r=classify_record({'status':'TIMEOUT','runtime_300_ticks':False},'')
assert r['outcome']=='TIMEOUT_UNCLASSIFIED'
r=classify_record(dict(base,runtime_300_ticks=True),'Exception in thread old warning')
assert r['outcome']=='RUNTIME_MILESTONE','Captured milestone silently replaced by log speculation'
r=classify_record(base,'Exception in thread "main" Unable to spawn jass thread for function name: config')
assert r['observed_signatures']==['MISSING_CONFIG_ENTRY']
print('PASS: nonfatal warnings excluded, fatal suffix classified, infrastructure/timeouts separate and milestone evidence preserved')
