// umbraLUT. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
package cam.umbra.intercept;

/** F5: whether an app could reach the memory of a photo directly, the old way or the new one. Looks for names in the file and loads nothing. */
final class FactsMapping extends Test {
 FactsMapping(){super("F5","Way to the photo's memory",'R',FACTS,0,4);}
 String decides(){return "Whether the look can be put into a photo directly, and in which way.";}
 void run(final Kit k)throws Throwable{
    if(!FactsLibraries.SEQUENCE.canRead()){k.put("names","cannot be read");k.note(FactsLibraries.SEQUENCE.getName()+" cannot be read");return;}
    boolean[] r=Facts.find(FactsLibraries.SEQUENCE,Facts.MEMORY,new Facts.Beat(){public void beat()throws Stopped{k.check();}});
    int n=0;for(int i=0;i<r.length;i++){k.put(Facts.MEMORY[i],Facts.yes(r[i]));if(i<4&&r[i])n++;}
    k.note(n<4?"Only "+n+" of the 4 names are there":r[4]?"All 5 names, the new way":"The first 4 names, the old way as on the a7");
 }
}
