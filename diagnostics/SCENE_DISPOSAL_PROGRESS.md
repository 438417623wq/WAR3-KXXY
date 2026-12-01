# Viewer/scene/instance GPU teardown — source integration progress

2026-12-01. Not yet connected to actual map exit or accepted10cycles.

New ownership methods:
- DataTexture implementsDisposable, exactly-once texturedelete,zero dimensions/handle, bind/update/reserve afterdispose rejected.
- ClientBuffer implementsDisposable, exactly-onceGLbufferdelete and clears directbuffer/views; useafterdispose rejected.
- DynamicShadowManager releases depthtexture+framebuffer idempotently.
- SceneLightManager defaultdispose interface, world/portrait managers release ownedDataTextures and CPUlightbuffer refs.
- ModelInstance finalidempotentdispose clears emittedobjects,recursivelydisposes children,detaches,then subclasshook. MdxComplexInstance releases boneDataTexture.
- Scene finalidempotentdispose enumerates full ownedinstances (SimpleScene.allInstances,WorldScene.grid),not just visible list; identitydedup,disposes,clearsbatches/emittedrefs/lightmanager/shadow and stopsaudio.
- ModelViewer.dispose releases scenes/resources/cache/buffer/rectbuffer/WebGL, deliberately nevercloses suppliedsharedDataSource.
- WebGL.dispose owns distinctcompiledShaderPrograms+emptytexture; construction also disposes temporaryPixmap afterupload.
- MapScreen.dispose idempotent, removes duplicateGameUI.dispose since meleeUI alreadyownsroot; doesNOTyetcall viewerdispose pending terrain/splatowners.

Independent tests compileallnewclasses intotests/gl-disposal-classes,noactiveengineclassoutputs. GlOwnershipTest mockedGL30 asserts exactly2texturedelete(1data1shadow),1bufferdelete,1framebufferdelete across repeateddispose; checksCPUreferenceclear/useafterfree. PASS. Fullscene/viewerchaincompiles, but actualdriver/runtimeteardownnotverified.

Remaining: terrain textures/buffers/ground/cliffmeshes,SplatModel and static/sharedbuffers,scene-specificUItextures/unit-sounds, light/removalcallbacks. Review any non-treechildrelationship. Wire viewerdispose andmapownedarchive close onlyafterownershipcomplete; verifyframesnotusingdisposedresourcesand10actualsameprocesscycles. Failure duringdisposecurrentlyabortsremainingsteps; need aggregatefailurecleanup beforeproductionclaim.

NofullGradlebuild/install whileactivebatchclassesinuse. BLP0/audio/folder/disposal source changes accumulate fornextcoordinatedbuild. Phone75desktop50formal300tickrecords mostrecentinspection; nofullcompatibilityclaim.
