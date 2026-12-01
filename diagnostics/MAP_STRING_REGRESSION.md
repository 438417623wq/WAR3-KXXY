# Map string stream correctness — isolated regression

2026-12-01. Source-only parser fixes, full installed APK unchanged.

ParseUtils.readString(stream,recycledBuffer) used one InputStream.read, which permits short reads. Fixed-width fields must use readFully; otherwise recycled bytes and wrong stream offsets can corrupt parsing. ParseUtils.readUntilNull previously returned partial data as normal atEOF; now unterminated fields throw EOFException. This does not claim all timeouts were caused by string parsing.

MapStringReadTest deliberately restricts underlying bulk reads to one byte; verifies complete fixed reads and trailing field alignment, truncated fixed field rejection, UTF8 names, empty terminators and unterminated string rejection. PASS. Compiled only tests/map-string-classes, not live engine classes.

All707map metadata regression through StormLib with ParseUtils isolated-classpath override (tests/strict_string_metadata_probe.py):674metadata complete33UNITSfail. Compared with prior StormLib707 baseline:0stageoutcome changes, evidence diagnostics/map-compat/strict-string-metadata/comparison.json. This is parser-stage regression only, not runtime map validation. Current APK/fullbuild has not incorporated ParseUtils modifications.

ActivePHONEpwsh-0637adaaafbf4a2b remaining537 snapshot125complete30RUN30081exit12timeout2harnesserrors; ACTIVEDESKTOPpwsh-0dfeb4ba4919477a full707 snapshot673complete212RUN300461exit. Desktop cohort versions mixed/historicalfailures not overwritten; no aggregate latest-version acceptance. Infrastructure retry2cases still pending. New standaloneprobe265a0436e3ac4660 finished+collected, no extraactivejobs.

Pending fullV4:remainingAndroidruntime+sameversionstandard170,exact/4v4memory,realGPUcapture/audio/externalstorage/version2. ParseUtils fullbuild should be coordinated after active desktop batch finishes/pauses.
