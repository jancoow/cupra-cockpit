package moi3.dashboard;

/** Shortens song texts to the room they have, and writes track times. */
final class SongText {
    /** Widths of the characters from space to ~ in the two faces, in hundredths of the size. */
    private static final int[] HEAVY={21,34,55,93,81,121,86,30,45,45,67,62,32,47,32,59,80,52,69,67,73,69,75,61,72,75,32,32,59,62,59,66,120,78,69,76,79,57,56,83,76,33,57,71,53,93,78,86,70,86,71,71,64,77,73,110,74,72,63,52,59,52,61,61,43,70,70,58,70,67,43,70,67,32,34,62,38,97,66,68,70,70,48,51,47,66,63,90,61,63,55,52,47,52,62},
        PLAIN={22,25,36,79,70,87,72,20,35,35,56,56,24,43,23,44,69,38,56,58,63,61,65,53,63,65,23,24,56,56,56,56,103,63,61,75,76,56,52,80,66,23,46,60,49,86,69,84,63,84,63,64,59,67,62,98,59,59,55,38,44,38,50,61,34,62,62,52,62,58,33,62,57,22,23,49,27,86,57,60,62,62,36,47,34,56,51,79,48,51,44,45,33,45,59};
    private SongText(){}
    static String time(long millis) {
        long seconds=millis/1000;
        return seconds>=3600?String.format(java.util.Locale.ROOT,"%d:%02d:%02d",seconds/3600,seconds/60%60,seconds%60):String.format(java.util.Locale.ROOT,"%d:%02d",seconds/60,seconds%60);
    }
    /** Estimated width; an accented letter counts as its plain letter and any other script as a full square. */
    private static float width(int[] face,String text,float size) {
        int width=0;String plain=java.text.Normalizer.normalize(text,java.text.Normalizer.Form.NFD);
        for(int i=0;i<plain.length();i++) {
            char c=plain.charAt(i);
            if(Character.getType(c)==Character.NON_SPACING_MARK)continue;
            width+=c>=' '&&c<='~'?face[c-' ']:c=='\u2019'||c=='\u2018'?30:100;
        }
        return width*size/100;
    }
    /** Shortened with an ellipsis, never in the middle of a surrogate pair. */
    private static String cut(int[] face,String text,float width,float size) {
        if(width(face,text,size)<=width)return text;
        int end=text.length();
        while(end>1&&width(face,text.substring(0,end)+"\u2026",size)>width)end--;
        if(Character.isHighSurrogate(text.charAt(end-1))&&end>1)end--;
        return text.substring(0,end).replaceAll("[\\s,;:(\"-]+$","")+"\u2026";
    }
    static String plainCut(String text,float width,float size){return cut(PLAIN,text,width,size);}
    static String heavyCut(String text,float width,float size){return cut(HEAVY,text,width,size);}
}
