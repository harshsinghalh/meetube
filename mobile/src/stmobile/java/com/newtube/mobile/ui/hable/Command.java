package com.newtube.mobile.ui.hable;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** A final utterance can request one allow-listed operation, or a seek with captions. */
public final class Command {
    public enum Kind {
        PAUSE, PLAY, NEXT, PREVIOUS, SEEK, ABSOLUTE, SPEED, CAPTIONS, QUALITY, CHAPTERS,
        LYRICS, QUEUE, HOME, LIBRARY, SEARCH, FIND, TUNES, AETHER, EDITOR, JOI, OTT,
        STUDIO, AUDIO, SOURCES, PIN_AUDIO, PIN_CAPTION, PIN_SERVER, SETTINGS, LIGHTS, SPARKS, CANCEL, STOP, HELP, JOYRIDE, UNKNOWN
    }
    private static final Pattern JUMP = Pattern.compile(
        "(?:(?:go|skip|jump|move) )?(rewind|back|backwards|forward|fast forward|ahead|seek to|go to) " +
        "(\\d{1,4}|five|ten|fifteen|twenty|thirty|sixty|one|two|three)(?: (second|sec|minute|min)s?)?");
    private static final Pattern RATE = Pattern.compile(
        "(?:set )?(?:playback )?(?:speed(?: to)? |play at )(0?\\.5|0?\\.75|1|1\\.0|1\\.25|1\\.5|1\\.75|2|2\\.0)(?: ?x| times)?");
    private static final Pattern TRACK = Pattern.compile(
        "(pin|always prefer|use|switch to) (english|hindi|spanish|french|german|japanese|tamil|telugu) (audio|captions|subtitles)");
    private static final Pattern CC = Pattern.compile(
        "(?:(?:turn|switch) on |enable |show |use |set )?(?:(english|hindi|spanish|french|german|japanese|tamil|telugu) )?(?:captions|subtitles|cc)(?: on)?");
    private static final Pattern SWITCH = Pattern.compile(
        "(?:turn |switch )?(on |off )?(side lighting|lights|lighting|sakuga|sakuga particles)( on| off)?");
    public final Kind kind;
    public final int amount;
    public final String text;
    public final Command second;

    private Command(Kind k, int n, String value, Command next) {
        kind=k; amount=n; text=value; second=next;
    }
    private static Command of(Kind k) { return new Command(k,0,"",null); }
    private static Command of(Kind k, int n, String text) { return new Command(k,n,text,null); }

    public static Command parse(String raw) {
        if (raw==null || raw.length()>160) return of(Kind.UNKNOWN);
        String s=raw.toLowerCase(Locale.ROOT).trim().replaceAll("[?!।.]+$","")
                .replaceAll("[,\\s]+"," ").replaceFirst("^(?:hey )?(?:hable|habble|hubble|hay bull|हेबल) ","")
                .replaceFirst("^please ","").replaceFirst(" please$","");
        if (s.startsWith("search for ") && s.length()>11) return of(Kind.FIND,0,s.substring(11));
        if (s.contains(" and ")) {
            String[] pair=s.split(" and (?:then )?",-1);
            if (pair.length!=2) return of(Kind.UNKNOWN);
            Command a=single(pair[0]), b=single(pair[1]);
            if ((a.kind==Kind.SEEK || a.kind==Kind.ABSOLUTE) && b.kind==Kind.CAPTIONS)
                return new Command(a.kind,a.amount,a.text,b);
            return of(Kind.UNKNOWN);
        }
        return single(s);
    }
    private static Command single(String s) {
        switch(s) {
            case "play": case "resume": case "continue": case "play music": case "चलाओ": case "chalao": return of(Kind.PLAY);
            case "pause": case "pause music": case "pause video": case "रुको": case "रोको": case "ruko": return of(Kind.PAUSE);
            case "next": case "next track": case "next song": case "next video": case "अगला": return of(Kind.NEXT);
            case "previous": case "previous track": case "previous song": case "previous video": return of(Kind.PREVIOUS);
            case "rewind": case "go back ten seconds": case "दस सेकंड पीछे": case "10 सेकंड पीछे": return of(Kind.SEEK,-10,"");
            case "skip ahead": case "fast forward": case "दस सेकंड आगे": case "10 सेकंड आगे": return of(Kind.SEEK,10,"");
            case "normal speed": return of(Kind.SPEED,100,"");
            case "hide captions": case "captions off": case "subtitles off": case "turn off captions": case "turn off subtitles": case "disable subtitles": case "disable captions": return of(Kind.CAPTIONS,-1,"");
            case "pin this server": case "pin server": return of(Kind.PIN_SERVER);
            case "sources": case "show servers": return of(Kind.SOURCES);
            case "quality": case "change quality": case "video quality": case "show quality": return of(Kind.QUALITY);
            case "chapters": case "show chapters": return of(Kind.CHAPTERS);
            case "lyrics": case "show lyrics": case "open lyrics": return of(Kind.LYRICS);
            case "queue": case "show queue": case "open queue": case "up next": return of(Kind.QUEUE);
            case "open home": case "home": return of(Kind.HOME);
            case "library": case "open library": return of(Kind.LIBRARY);
            case "search": case "open search": return of(Kind.SEARCH);
            case "meetune": case "mee tune": case "open meetune": case "open mee tune": case "open music": return of(Kind.TUNES);
            case "aether": case "open aether": case "switch to aether": case "open ether": case "switch to ether": return of(Kind.AETHER);
            case "joi editor": case "open joi editor": case "open joy editor": case "edit album": case "edit playlist": return of(Kind.EDITOR);
            case "joi settings": case "joy settings": case "open joi settings": return of(Kind.JOI);
            case "my ott": case "open my ott": case "open my o t t": return of(Kind.OTT);
            case "customize my ott": case "customise my ott": case "my ott settings": case "open my ott settings": return of(Kind.STUDIO);
            case "open joyride": case "open joy ride": case "open skydive": case "open sky dive":
            case "joyride": case "skydive": return of(Kind.JOYRIDE);
            case "open settings": case "settings": return of(Kind.SETTINGS);
            case "cancel": case "never mind": return of(Kind.CANCEL);
            case "stop listening": case "disable wake word": return of(Kind.STOP);
            case "help": case "hable settings": return of(Kind.HELP);
        }
        Matcher m=JUMP.matcher(s);
        if (m.matches()) {
            int n;
            switch(m.group(2)) {
                case "five": n=5; break; case "ten": n=10; break; case "fifteen": n=15; break;
                case "twenty": n=20; break; case "thirty": n=30; break; case "sixty": n=60; break;
                case "one": n=1; break; case "two": n=2; break; case "three": n=3; break;
                default: n=Integer.parseInt(m.group(2));
            }
            if (m.group(3)!=null && m.group(3).startsWith("min")) n*=60;
            String dir=m.group(1);
            if (dir.endsWith(" to")) return of(Kind.ABSOLUTE,n,"");
            if (n>0 && n<=600) return of(Kind.SEEK,dir.contains("back") || dir.equals("rewind") ? -n : n,"");
        }
        m=TRACK.matcher(s);
        if(m.matches()){
            boolean pin=m.group(1).equals("pin")||m.group(1).equals("always prefer");
            boolean audio=m.group(3).equals("audio");
            return of(pin ? (audio?Kind.PIN_AUDIO:Kind.PIN_CAPTION) :
                    (audio?Kind.AUDIO:Kind.CAPTIONS),1,m.group(2));
        }
        m=RATE.matcher(s);
        if (m.matches()) return of(Kind.SPEED,Math.round(Float.parseFloat(m.group(1))*100),"");
        m=CC.matcher(s);
        if (m.matches()) return of(Kind.CAPTIONS,1,m.group(1)==null ? "" : m.group(1));
        m=SWITCH.matcher(s);
        if (m.matches() && (m.group(1)==null)!=(m.group(3)==null)) {
            String toggle=m.group(1)==null ? m.group(3) : m.group(1);
            return of(m.group(2).startsWith("sakuga")?Kind.SPARKS:Kind.LIGHTS,toggle.trim().equals("on")?1:0,"");
        }
        return of(Kind.UNKNOWN);
    }

    public long target(long position,long duration) {
        long dest=(kind==Kind.ABSOLUTE ? 0 : position) + amount*1000L;
        return Math.min(Math.max(0,dest),Math.max(0,duration));
    }
    public boolean matchesLanguage(String language) {
        if (text.isEmpty()) return true;
        if (language==null) return false;
        String code;
        switch(text) {
            case "english": code="en"; break; case "hindi": code="hi"; break;
            case "spanish": code="es"; break; case "french": code="fr"; break;
            case "german": code="de"; break; case "japanese": code="ja"; break;
            case "tamil": code="ta"; break; case "telugu": code="te"; break;
            default: return false;
        }
        String s=language.toLowerCase(Locale.ROOT).trim();
        return s.equals(code)||s.startsWith(code+"-")||s.equals(text)||s.startsWith(text+" (");
    }
}
