# Desktop evidence integrity correction

2026-12-01. Earlier journal row counts must NOT be used as unique-map coverage.

A strict classifier rejected duplicate SpiderFalls records. Windows process inspection found TWO desktop_map_batch.py processes writing desktop-runtime-smoke simultaneously, one surviving a canceled parent job. Both verified process trees were stopped; current process inspection confirmed only the intended Android runner remained before recovery began. The managed job and legacy notification job were collected.

Audit of original untouched directory:
-830journal rows,702unique maps and702durable result.json directories.
-213durable RUN300,489EXITWITHOUT300 are directory snapshots, not certified acceptance counts.
-128maps have repeated/mismatched journal/durable evidence; log/screenshot may have been overwritten. Needfreshindependent rerun,evenifstatusesmatch.
-5maps have no result.

Originalrecordsnotdeleted/deduplicatedinplace. tests/reconcile_runtime_evidence.py writesdurable snapshot plus explicitintegritywarning,fullissues andpending/retryCSVs. Recovery outputdiagnostics/map-compat/desktop-evidence-recovery. Duplicate-oldbuilds/conflictsremainvisible. Earlierrowbased613/673etc narrationisnottrustworthyuniquecoverage; useintegrityreport.

Newoutput_lock.py usesOSfilelocks,notPIDexistenceflag; processdeathreleasesownership. tests/test_output_lock.pyPASSsecondprocessrejectedandnormalreleaseallowsnewowner. desktop_map_batch nowlocksoutputdirbeforeartifactfingerprint/readorwrite andkillsactivechildonKeyboardInterrupt/SystemExit. Hardtoolkillmaystillleavechild; process tree verificationneededbeforelaterbuilds. Cancellationcannotbeassumedrecursive.

Freshrecoverycohort133maps(128integrityaffected+5pending),newdirectorydesktop-integrity-rerun,lockedrunnerjobtrackedV4status. Nooldresultoverwrite. ExistingconflictedresultsnotpromotedtoPASS. Currentenginecompiledno-artfix,ParseUtils+AudioCachelatestsourceNOTyetbuilt; don'trecompilewhiletestactive.

PhoneAndroidremainingrunnerhasoneverifiedprocess,notimplicatedindesktopduplicates;itcontinuesits537cohort. FutureAndroidrunnerlockshouldbeaddedatnextrestart(coordinatebeforemutatingitscode/device). Uniqueevidenceclassificationsmustbecheckedbeforefinal707matrixclaim.
