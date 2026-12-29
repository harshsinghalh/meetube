package com.newtube.mobile.ui.hable;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** One native decoder, one turn. Nothing here is a command callback. */
final class TinyWords {
    private final StringBuilder stable = new StringBuilder();
    private String provisional = "";
    private Boolean ended;
    private boolean consumed;

    void accept(String events) throws JSONException {
        if (consumed || events == null || events.length() > 65536) throw new JSONException("Invalid speech event");
        JSONArray batch = new JSONArray(events);
        for (int i=0; i<batch.length(); i++) {
            JSONObject e=batch.getJSONObject(i);
            switch (e.getString("type")) {
                case "replace":
                    stable.setLength(0);
                    append(stable,e.getJSONArray("words"));
                    provisional="";
                    break;
                case "commit":
                    append(stable,e.getJSONArray("words"));
                    provisional="";
                    break;
                case "partial":
                    StringBuilder open=new StringBuilder(stable);
                    append(open,e.getJSONArray("open"));
                    append(open,e.getJSONArray("tail"));
                    provisional=open.substring(stable.length());
                    if (!provisional.isEmpty()) ended=null;
                    break;
                case "eou":
                    double p=e.getDouble("p");
                    if (!(p>=0 && p<=1)) throw new JSONException("Invalid endpoint");
                    ended=p>.5;
                    break;
                default: throw new JSONException("Unexpected speech event");
            }
        }
    }

    private static void append(StringBuilder text, JSONArray words) throws JSONException {
        for(int i=0;i<words.length();i++) {
            JSONObject w=words.getJSONObject(i);
            Object token=w.get("text");
            if (!(token instanceof String value) || value.indexOf(0)>=0) throw new JSONException("Invalid token");
            if (text.length()!=0 && !w.optBoolean("join",false)) text.append(' ');
            text.append(value);
            if (text.length()>160) throw new JSONException("Command too long");
        }
    }

    String display() { return stable.toString()+provisional; }
    boolean ready() { return Boolean.TRUE.equals(ended); }
    boolean settled() { return stable.length()>0 && provisional.isEmpty() && !Boolean.FALSE.equals(ended); }

    // A completed alternate session with no words can support an editable draft.
    // An unresolved partial or a rejected endpoint must still veto the turn.
    String finishAlternate() {
        if (!consumed && stable.length()==0 && provisional.isEmpty() && !Boolean.FALSE.equals(ended)) {
            consumed=true;
            return "";
        }
        return finish();
    }

    String finish() {
        String result=stable.toString().trim();
        if(consumed || !settled() || result.isEmpty() || result.endsWith("...") || result.endsWith("…"))
            throw new IllegalStateException("Incomplete speech");
        consumed=true;
        return result;
    }
}
