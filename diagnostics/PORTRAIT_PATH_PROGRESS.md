# Grand Prix optional portrait path correction

2026-12-01. Source fix/unit tests/build complete; actual runtime regression pending.

Actual Scenario crash stack RenderItemTypeData -> RenderWidgetTypeData.getPortraitModel path.substring(0,path.length()-4). Item path may already be extensionless (item loader removesMDL/MDX first); emptyfile path givesnegativeend. Thus not solelymissingmodeldata: commonportraitfunction wrongly assumesfourcharactersuffix.

Fix:
- null/empty/_ optionalmodelname returnsprovidedmodel fallback without queryingDataSource orloadingphantomportrait;
- striponlyrecognizedMDL/MDX(case-insensitive),extensionlessstemunchanged;
- try `<stem>_portrait.mdx` ifpresent,otherwiseprovidedmodel.

No newvisiblemodel/fakegameobjectinstantiated,nosimulationnativeignored. Existingmissingmodelreportstaysvisible. Optionalportraitlookupcrashpreventiondoesnotprovebaseitemmodelrenderscorrectly.

PortraitPathTestisolatedtests/portrait-classesPASSabsentpathsnonquery,MDL/MDX/extensionlesssameexpectedportrait,onecharstemnottruncated. Fullbuildv4-portrait-build.log desktop+AndroidPASS58shaderpairs. APKnotinstalledphone(ongoingremainingbatch).

ACTIVEactualdesktopGrandPrixprobe outputdesktop-portrait-regression,jobV4status,timeout120. Needcollectoutcome/nextfatalbeforemapclaim. Phone537remainingcontinues98completed30RUN30068exitlastsaved; don'tassumetheseallincompatibility,classificationneeded.
