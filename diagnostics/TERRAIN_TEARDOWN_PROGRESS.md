# Terrain / map exit cleanup integration

2026-12-01. Full APK+desktop build succeeds; actual same-process exit cycles still NOT tested.

Implemented owner-specific teardown:
- GroundTexture deletes owned texture ID.
- CliffMesh deletes five owned buffers once, zeros handles, releases renderJobs buffer reference.
- SplatModel deletes its own batchvertex/facebuffers idempotently, clears instances; does not delete sharedviewertexture or mutate caller-ownedlocations list.
- Terrain deletes its10namedtextureobjects/testbuffers,groundtextures/cliffmeshes and unique splatmodels; clearsCPUshadow/fog references and model caches. Shaderprograms/viewer-loadedshadowtextures owned byviewer, notdeletedtwice.
- removeSplatBatchModel now disposes removedmodelbuffers rather than merely losingreference.
- War3MapViewer.dispose owns terrain/superviewer/dynamicshadow and maparchive. BasegameDataSource onlyclosed when explicitownsGameDataSourceflag set. MenuUI.internalStartMap createsfreshcodebase and marksowned; existingmenu/sharedconstructorusersdefaultnonowned.
- MapScreen callback posts returnToMenu onGLrunnable, switches to retainedmenu then disposes oldmap. MapScreen.dispose now callsviewerdispose, idempotent and noGameUIduplicate release.

Important remaining risks: cleanup exceptions abort laterGPUsteps (nativearchives in finally); directUnitSound/UItextures maynotallregistered inviewerresources; tilesetderivedDataSource mayneedownership beyond base; static/sharedShapes mustnotdeletepermap; scenechildren crossownershipstillneedrealtimeverification. Idempotent hooks preventrepeatdelete but notproof allGLresources released.

Tests/build:
- isolated test_gl_ownership.py compiles chain including Terrain/Splat/War3MapViewer/MenuUI.
- mockGL test asserts5cliffbuffers deletedonce,emptysplatownsnone,existingdata/client/shadowcounts PASS.
- v4-teardown-integrated-build.log AndroidassembleDebug+desktopclasspath successful includingmandatory58shaderpairs.
- Noinstallationwhilephonebatchactive. Desktopbatchpwsh-41dc8da55d16460d explicitlykilled+collected toavoidclassesrecompile race; results preserved93completed91RUN3002EXITWITHOUT(HearthglenHills,PhantomGrove). Needinspectactualerrors.
- Latestphone105completed103RUN3002PROCESSEXITED, stillactivepwsh-b4330f005e1e4e83. Nofullcompatibilitypercentclaim.

Immediate next: desktop sameprocesscyclecontroller/returnToMenu tests withmapready+300tick hook, run10cycles memorysamplesthenphoneafterbatchcoordinated. Sourcebuiltbutruntimeteardownnotaccepted.
