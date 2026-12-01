# BLP0 external mip and nonzero mip decoder progress

2026-12-01. Format/reference tests passed; real BLP0 map/device validation pending.

## Verified layout

Desktop plugin ExternalMipmapManager resolves `<stem>.b%02d`, e.g texture.blp ->texture.b00,texture.b01. BLP0 main header is28bytes followed by format metadata (JPEGshared header length+bytes or1024palette); it has no BLP1 internal16offset/16lengthtable. Desktop reader requires File/Path to resolve siblings, cannot decode BLP0 InputStream alone. javap references diagnostics/blp0-external-reference.txt and blp-reader-reference.txt.

## Implementation

ClassicBlp.decode(data,level,ExternalMip) supports BLP0 external chunk resolution and BLP1 selected mip0–15. Bounds/length checks, dimensions max(1,base>>level), missing mip rejects. BLP0 metadata+external payload is normalized into internal representation to reuse validated JPEG/palette decoder; merely changing magic is not used.

ImageIO accepts explicit external resolver, recognizes BLP0 instead of feeding it into BitmapFactory/TGA fallback. BlpSourceReader resolves sibling through same DataSource precedence, bounded stream copy, try-with-resources. mobile-core generator wires BlpTexture,BlpGdxTexture and util.ImageUtils BLP stream into resolver. Resource-dependent pathing bypasses not all migrated yet; no global all-image-path claim.

## Tests

Six real BLP1 assets converted to format-equivalent BLP0+.b00 fixtures, decoded by desktop plugin File reader vs portable decoder:
-000terrain,012tree,024paletteUI,033palettealpha,040teamcolor,093zeroheaderalphaJPEG.
- MaximumRGBAerror1or0 across all six. These are generated format fixtures from actual texture payloads, NOT evidence that an existing installed map uses BLP0.
- Missing resolver rejects, explicit embedded mip1/mip2 dimensions verified.
-122realBLP1reference regression allpassed error<=1.
-Standalone Blp0SourceTest verifies exactTextures\\000.b00 lookup once and streamclose once. Androidadapter javac succeeds withSDK35stub/coreclasspath, output tests/classes only.

No APK rebuild/install this round because phone/desktop batches active; integration generator changes need Gradlebuild and device validation when coordinated. tests compile only in isolated tests/classes.

## Existing engine constraints

BLP0 claimed in V4 as RoC map compatibility; actual content must be inventoried instead of assuming all RoC maps use this format. CurrentAndroidRoCmaps can run without reaching BLP0. JPEGprogressive/lossless arithmetic unsupported, subsampling behavior needs broaderfixtures. Nonzero mip selection API exists but engine memorypolicy still usesmip0, so no memoryreduction claim.

## Concurrent batches

Latest saved52Android and13desktop formal300tickmilestones, no failures recorded in completedrecords at thispoint. Both170standard runs active; counts stale untilnextinspection. V4 remains incomplete.
