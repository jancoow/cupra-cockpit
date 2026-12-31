package moi3.dashboard;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

public final class TranslationTest {
    public static void main(String[] args)throws Exception {
        Properties dutch=new Properties();try(InputStream in=T.class.getResourceAsStream("i18n/nl.properties")){dutch.load(new InputStreamReader(in,StandardCharsets.UTF_8));}
        yes("loaded",dutch.size()>200);
        for(String key:dutch.stringPropertyNames()) {
            String text=dutch.getProperty(key);yes("empty: "+key,!text.trim().isEmpty());
            for(int i=0;i<3;i++)yes("argument "+i+" in: "+key,key.contains("{"+i+"}")==text.contains("{"+i+"}"));
        }
        yes("English without a translation",T.t("No such text").equals("No such text")&&T.t("no.such.key","English").equals("English")&&T.f("{0} of {1}",3,"x").equals("3 of x"));
        for(String key:new String[]{"Engine oil","No map yet","{0} left","view.figures","language.tag"})yes("found: "+key,dutch.containsKey(key));
        System.out.println("TranslationTest passed");
    }
    private static void yes(String what,boolean ok){if(!ok)throw new AssertionError(what);}
}
