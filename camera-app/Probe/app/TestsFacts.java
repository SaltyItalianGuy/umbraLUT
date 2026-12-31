// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.umbra.intercept;
/** F, the facts. Class R and W only, opens no camera. The only list that other cameras see. */
final class TestsFacts {
 /** F17 comes last: on the a7 it tries names that may be refused. */
 static final Test[] ALL={new FactsBody(),new FactsProperties(),new FactsTables(),new FactsLibraries(),new FactsMapping(),new FactsClasses(),new FactsProcessor(),
   new FactsSpace(),new FactsProcesses(),new FactsFolders(),new FactsOtherApp(),new FactsTimers(),new FactsJournal(),new FactsListing(),new FactsNotes(),new FactsBlocks(),
   new FactsDials(),new FactsButtons(),new FactsFiles()};
 private TestsFacts(){}
}
