package moi3.dashboard;

/** The shapes and letters of all pages; the colours are in Theme. Buttons have the same place in every look. HMI thread. */
final class Look {
    /** The key is what is stored, so it never changes. */
    final String key,name;
    /** A slanted frame around the centre with arrows, bars of blocks and buttons with cut corners. */
    boolean slanted;
    /** Cards, round buttons that are filled when chosen, bars with round ends. */
    boolean round;
    /** Large figures in the normal face instead of the heavy one, and words in capitals as Capitals. */
    boolean light;
    /** As little as possible: one figure per place, no surfaces, frames or lines, and quiet buttons of which only the active ones stand out. */
    boolean bare;
    private Look(String key,String name){this.key=key;this.name=name;}

    static final Look SPORT=new Look("sport","Sport"),MODERN=new Look("modern","Modern"),ZEN=new Look("zen","Zen");
    static{SPORT.slanted=true;MODERN.round=MODERN.light=true;ZEN.bare=ZEN.light=true;}
    /** The first is the default. */
    static final Look[] ALL={SPORT,MODERN,ZEN};
    static Look now=SPORT;

    private static final java.util.Map<String,String> SPOKEN=new java.util.HashMap<String,String>();
    /** The text as this look writes it. Short names such as AC stay as they are. */
    static String say(String text) {
        if(!now.light||text.length()<3&&!text.equals("ON"))return text;
        String known=SPOKEN.get(text);if(known!=null)return known;
        StringBuilder out=new StringBuilder(text);
        if(text.equals(text.toUpperCase(java.util.Locale.ROOT)))for(int i=1;i<out.length();i++)if(Character.isLetter(out.charAt(i-1)))out.setCharAt(i,Character.toLowerCase(out.charAt(i)));
        if(SPOKEN.size()>=200)SPOKEN.clear();
        known=out.toString();SPOKEN.put(text,known);return known;
    }
}
