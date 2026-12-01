"""Evidence-only failure signatures. No 'unsupported map' or speculative root-cause verdicts."""
import re

RULES=(
 ('HOST_PAGING_ERROR',r'WinError 1455|paging file|页面文件太小'),
 ('JAVA_OUT_OF_MEMORY',r'OutOfMemoryError|Failed to allocate a .* allocation'),
 ('SHADER_COMPILE_FAILURE',r'Bad shader|shader.*compilation.*failed'),
 ('MISSING_CONFIG_ENTRY',r'Unable to spawn jass thread for function name: config'),
 ('NULL_RACE_QUERY',r'CRace\.getId|because "race" is null'),
 ('JAVA_NULL_JASS_VALUE',r'JassValue\.visit|because the return value of "java\.util\.List\.get\(int\)" is null'),
 ('NULL_RENDER_MODEL',r'RenderItemType\.getModel\(\).*null|because "renderPeer" is null|because "this\.boundingBox" is null'),
 ('MISSING_NAMED_NATIVE',r'Undefined native|Unknown native|No native named|Unregistered native'),
 ('ARCHIVE_READ_ERROR',r'StormLib entry read error=|sector explode exception|MPQException'),
 ('NULL_SIMULATION_OBJECT',r'CUnit\.[^\n]*null|CItem\.[^\n]*null|Trigger\.execute[^\n]*null|because "(?:whichUnit|whichItem|whichWidget|player|group)" is null'),
 ('NULL_TEXT_OR_PATH',r'String\.indexOf[^\n]*null|StringIndexOutOfBoundsException|Cannot invoke "(?:int|boolean|java\.lang\.String) java\.lang\.String\.'),
)

def classify_record(record,text):
 if record.get('runtime_300_ticks'):
  return {'outcome':'RUNTIME_MILESTONE','observed_signatures':[], 'reason':'300 simulated ticks recorded; warning-free gameplay not implied'}
 if record.get('status')=='HARNESS_ERROR':
  combined=str(record.get('error',''))+'\n'+text
  signatures=[name for name,pattern in RULES if re.search(pattern,combined,re.I)]
  return {'outcome':'INFRASTRUCTURE_ERROR','observed_signatures':signatures,'reason':'Harness error retained separately from map failure'}
 # Warnings during loading are not necessarily fatal. Use the uncaught exception suffix.
 anchors=list(re.finditer(r'Exception in thread|FATAL EXCEPTION',text))
 fatal=text[anchors[-1].start():] if anchors else ''
 signatures=[name for name,pattern in RULES if re.search(pattern,fatal,re.I)]
 if not fatal:
  return {'outcome':'TIMEOUT_UNCLASSIFIED' if record.get('status')=='TIMEOUT' else 'EXIT_UNCLASSIFIED','observed_signatures':[],'reason':'No captured uncaught-failure suffix; do not infer incompatibility from warnings'}
 return {'outcome':'CAPTURED_RUNTIME_FAILURE','observed_signatures':signatures or ['UNCLASSIFIED_FATAL'],'reason':'Signatures from captured uncaught exception, not an unsupported-map verdict'}
