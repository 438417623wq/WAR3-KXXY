"""Device transport faults must stop a batch, not become hundreds of map failures."""
import re
class TransportLost(RuntimeError):pass

def transport_fault(text):
 return bool(re.search(r"device ['\"]?.*not found|no devices/emulators found|device offline|device unauthorized|error: closed|protocol fault|cannot connect|transport error",text,re.I))
def current_pid_fatal(text,pid):
 # logcat threadtime PID is a separate whitespace-delimited field.
 return any('FATAL EXCEPTION' in line and re.search(r'\s'+re.escape(str(pid))+r'\s+\d+\s+[A-Z]\s+AndroidRuntime:',line)for line in text.splitlines())
