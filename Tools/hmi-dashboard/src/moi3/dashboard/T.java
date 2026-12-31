package moi3.dashboard;

import moi3.i18n.HmiLanguage;

/** Texts in the language of the car. The English text is the key, so a missing translation shows English. */
final class T {
    private T(){}
    static String t(String english){return HmiLanguage.text("dashboard",english,english);}
    /** For an English text that needs different translations in different places. */
    static String t(String key,String english){return HmiLanguage.text("dashboard",key,english);}
    /** {0} and {1} are replaced by the arguments. */
    static String f(String english,Object... arguments){String text=t(english);for(int i=0;i<arguments.length;i++)text=text.replace("{"+i+"}",String.valueOf(arguments[i]));return text;}
}
