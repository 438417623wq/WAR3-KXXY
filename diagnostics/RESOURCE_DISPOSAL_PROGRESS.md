# Resource disposal primitives — not yet wired to full map exit

2026-12-01.

Resource now implements Disposable with final idempotent dispose and overridable disposeResource hook. Flags disposed before invoking hook, ok=false; loading after disposal rejected. Callers must own the resource and run on GL thread. Failed hook is not retried automatically to avoid duplicate partial native deletes; caller needs error reporting and remaining resource cleanup.

Subclasses:
- RawOpenGLTextureResource deletes ownedGLtexturehandle and clears CPUbytebuffer.
- GdxTextureResource disposes ownedLibGDXTexture and clearsreference.
- MdxModel deletes array/elementbuffers and clears pendinginstances; referenced textures/sounds remain owned by viewerresources, notrecursivelydisposed.
- GenericResource disposes payload ifDisposable then nulls parseddata; assumes genericcallback transfers ownership to resource, don'tsharepayloadbetweenownerswithoutrefcounts.

Isolated test compilation tests/disposal-classes (not active engineclasses) validates Resource/Generic exactlyonce, load-after-free rejection, typed texture/modelclasses compile. test_resource_disposal.py PASS. This is NOT actualGLnativehandle deletion integrationverification; needs mockedGLorrealcontext test and shutdown cycle.

No viewer/mapexit hook yet. Missing ownership handling remains for scenes/emitterinstances/boneDataTextures/lighttextures/terrainarrays/shadowframebuffers/splats/shaderprograms and UI-ownedtextures/sounds. Avoid claiming completecleanup. No APKbuild/install thisround because activephone+desktopbatches continue.

Current persistedmapmilestones63Android30desktop300tick records. Both still170standardcandidate isolatedprocessruns, notsameprocesscycles. GPUdispose primitives cannot justify ten-cyclepass until explicitly wired/tested.
