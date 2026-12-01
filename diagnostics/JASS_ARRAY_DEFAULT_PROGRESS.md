# Typed-null JASS array default fix — pending runtime regression

2026-12-01. Source-only, no active batch class mutation.

WormWar pre-fix fatal trace invokes arguments.get(0).visit(...) at SetUnitTimeScale and receivesJava-null. ArrayJassValue constructor only fillsinteger/real/boolean defaults, leaveshandle/string/codearrayentriesJava-null. set() already convertsnullable null to primitiveType.getNullValue, demonstrating intendedtypedrepresentation.

New constructor fillsnullableelementtypeswithtype.getNullValue. Doesnotignoreunitoperations/nativetriggersanddoesnotclaimthosemapsthennaturallyrun: nativecode mayneed properJASSnullargumentbehavior orobjectcreationfix.

IsolatedJassArrayDefaultTest testsunitarraydefaults at0,1,8191:typedasunit,visitorreturnsnullobject; primitiveINTEGERZERO/BOOLEANFALSEunchanged; explicitnullassignmenttyped. PASScompiledtests/jass-array-classes,notenginejars. Futurefullbuildneedsjassparserjarrefresh,exportRuntimeClasspathdependencyalreadyensures.

Currentphone12standardfailure-regression active,firstHearthglenHillspassed,otherresultsawaitcapture. Desktopall707active. Avoidrebuild/devicecaptureuntilcoordinatepause. Thisfixpending runtime, notusedforpost-fixcompatibilitystats.
