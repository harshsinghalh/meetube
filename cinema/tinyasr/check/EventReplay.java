package com.newtube.mobile.ui.hable;

import java.io.BufferedReader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.TreeMap;
import org.json.JSONArray;

/**
 * Replay private NativeStream fixture batches through the same word accumulator
 * as Android. Does not dispatch. Prints only counts, never transcripts.
 */
public final class EventReplay {
    private static final class Counts {
        int sessions, completed, accepted, duplicates;
        @Override public String toString() {
            return "passes="+sessions+" complete="+completed+" parseable="+accepted+
                " duplicate_finals="+duplicates;
        }
    }

    public static void main(String[] args) throws Exception {
        Map<String, Counts> totals = new TreeMap<>();
        Map<String, String> first = new HashMap<>();
        int both=0, same=0, draft=0, manual=0;
        try (BufferedReader input=Files.newBufferedReader(Path.of(args[0]))) {
            for (String line; (line=input.readLine())!=null; ) {
                String[] data=line.split("\\t",5);
                String key=data[0].split("-")[0]+"/"+data[1];
                Counts count=totals.computeIfAbsent(key,k->new Counts());
                count.sessions++;
                TinyWords words=new TinyWords();
                JSONArray events=new JSONArray(data[4]);
                for(int i=0;i<events.length();i++)words.accept(events.getJSONArray(i).toString());
                String text;
                try {
                    text=key.equals("MIX/hi")?words.finishAlternate():words.finish();
                } catch(IllegalStateException incomplete) {
                    continue;
                }
                count.completed++;
                if(Command.parse(text).kind!=Command.Kind.UNKNOWN)count.accepted++;
                try {
                    words.finish();
                    count.duplicates++;
                } catch(IllegalStateException expected) {}
                if(key.equals("MIX/en"))first.put(data[0],text);
                if(key.equals("MIX/hi") && first.containsKey(data[0])) {
                    both++;
                    String en=first.remove(data[0]);
                    if(Command.consensus(en,text).kind!=Command.Kind.UNKNOWN)same++;
                    else if(Command.review(en,text)!=null)draft++;
                    else if(Command.canCompare(en,text))manual++;
                }
            }
        }
        if(totals.size()!=4)throw new AssertionError("Missing language");
        totals.forEach((k,c)->{
            System.out.println(k+" "+c);
            if(c.sessions!=40 || c.duplicates!=0)throw new AssertionError("Bad replay");
        });
        System.out.println("Mixed pairs complete="+both+" same_intent="+same+" draft_only="+draft+" manual_compare="+manual);
    }
}
