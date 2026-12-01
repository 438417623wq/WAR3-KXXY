# Android ten same-process cycles — measured result

2026-12-01. APK SHA2565a0cc889fa32e17ea9bfc36f503e42063cc3299aff5041c359d04fe0eab0fb48, RedmiK60Pro.

Result diagnostics/lifecycle-android-first/result.json:
-10requested/10returned,completionmarkertrue,singlePID3192,eachmap300tickthenactualreturncleanup.
-Usedheapfirst184081664,last184350736bytes (~175.55->175.81MiB),difference269072 (~0.257MiB).
-Cycleusedsamplesrange17711688bytes (~16.89MiB),no claimallpointsequal. First3vslast3meandown~3.79MiB,lineartrendnegative; requestedGC is hint,notforcedexactcollection.
-SampledJavaAllocmaximum372416KiB (~363.69MiB),below400MiB at sampledpoints.4sapproxsampling doesnotproveexactpeak<400MiB. WholeprocessPSS/native/graphicsnotincluded.
-TestsareEchoIslesonly,not4v4ten-cycle,notfullcompatibility.
-Desktopfontfixedresult10cyclescleanexit0firsttolast+0.315MiBalreadyrecordedseparately. NoAndroidprocesscleanexitcriterionfromPIDabsence;completionmarker+samePID is evidence.

summarize_lifecycle.py writesseparatetrend JSON toavoidoverstatingmetrics. FinalphonePIDlogfilesretainedinoutputfolder.

## Follow-on active testing

Phoneoriginal12standardfailregressionnowrunningwithsameAPKhash,separateoutputandroid-standard-failure-regression,notrewritingold170results. Onlyactualpostfixmilestonescanupdatefailurestatus. Needuniformcurrent170laterfor95%fullstandardclaim.

## GPU tool preparation

OfficialRenderDoc1.47portablefromhttps://renderdoc.org/builds downloadURLhttps://renderdoc.org/stable/1.47/RenderDoc_1.47_64.zip . DownloadSHA256b51712e58d40066b34ca30c7869d15f72e4b5c001b2d92232f6783a636d5a3c1(observed,notupstreampublishedhash). Windowsrenderdoccmd.exeAuthenticodeValid signerBaldurScottKarlsson. Helpinspected. Vulkanlayerregistrationwarningnotmodified(systemconfiguntouched;engineusesGLES). NoactualAndroid/desktopframecapturedyet. Toolsunder.tools/renderdoc-1.47. DoNOTinterferephone/desktopbatchesforcaptureuntilcoordinatedpause.
