# Random race bitmask root cause and standard Android cohort

2026-12-01. Root-cause tests pass; real-map post-fix regression running.

## Original map evidence

Extracted actualHearthglenHills/PhantomGroveJASS and player metadata to diagnostics/race-map-evidence,read-onlyStormLib. Both scripts callSetPlayerRacePreference(...RACE_PREF_RANDOM). Originalfullpatch common.j has:
- HUMAN1
- DEMON16
- RANDOM32
- USER_SELECTABLE64

CRaceManager.build computedrandomPrefId=maxplayablePrefId+1. Fourplayableraces max4 =>randomID5 =>bit16(incorrectDEMON). ConvertRacePref(32) createsplaceholderbecausecanonicalrandomnotfound; CBasePlayer useshandleidentity; CSimulation seesnorandom/noplayablerace =>null. MeleeUI dereferencesnull. Notafixbyassigninghuman.

FixrandomIDminimum6 (classic32),retainnextavailableIDforcustomhigherpreferenceIDs. PaddingpreferencearrayensuresgetById(6)canonical. IndependentRacePreferenceTest PASSclassic32/demonreserved/canonicalidentity/playablebits/customextendedset. CompiledAndroid+desktopv4-random-race-build.logsuccess.

Postfixactualmapregression jobsstartedbothdesktopandAndroid, separate outputdirectories diagnostics/map-compat/{android,desktop}-race-regression. Androidrunnernow accepts--build-id recordsAPKhashfornewresults; don'tretroactivelypretendoldercohorthashesrecorded. Needcollectbeforeclaim.

## Complete original Android standard candidate cohort

All170tested,158reached300ticks,12processexits. 92.94%milestonerate,belowV4>=95%. IncludesScenario. Keeporiginaldenominator/failedmaps. diagnostics/map-compat/standard-android-pre-fix-summary.json storesfailedfatalexcerpts.

Twooriginalracenullfailures+10Scenariofailures. Othernullstrings/JASSvalues/boundingboxerrorsneedclassificationandfix. Monolithalsoracenullpossiblysamefixbutnotyettested. DoNOTlabelall12asfixed.

Phonefirstbatchpwsh-b4330f005e1e4e83completedandcollected. Desktopoldresumepwsh-467a49f31b044e39pausedkilled+collectedforrebuild. NewjobsinV4status. Versionremains1noconditionalrelease.
