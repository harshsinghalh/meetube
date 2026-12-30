package com.newtube.mobile.ui.hable;

import java.text.Normalizer;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Route a completed user turn only. The caller checks turn ownership, player and consent. */
public final class Command {
    public enum Kind {
        PAUSE, PLAY, NEXT, PREVIOUS, SEEK, ABSOLUTE, SPEED, CAPTIONS, QUALITY, CHAPTERS,
        LYRICS, LYRIC_STYLE, QUEUE, HOME, LIBRARY, SEARCH, FIND, TUNES, AETHER, EDITOR, JOI, OTT,
        STUDIO, AUDIO, SOURCES, PIN_AUDIO, PIN_CAPTION, PIN_SERVER, SETTINGS, LIGHTS, SPARKS, CANCEL, STOP, HELP, JOYRIDE, UNKNOWN
    }

    public final Kind kind;
    public final int amount;
    public final String text;
    public final Command second;

    private Command(Kind k, int n, String value, Command next) {
        kind=k; amount=n; text=value; second=next;
    }
    private static Command of(Kind k) { return new Command(k,0,"",null); }
    private static Command of(Kind k, int n, String text) { return new Command(k,n,text,null); }

    /** Compare a second decode of the same audio without dispatching either alternative. */
    public static Command consensus(String primary, String alternate) {
        Command first = parse(primary);
        return first.sameIntent(parse(alternate)) ? first : of(Kind.UNKNOWN);
    }

    /** Explicit allowlist for the small confirmation target above a docked player. */
    String transportPrompt() {
        if(second!=null)return null;
        switch(kind){
            case PLAY:return "Tap to play";
            case PAUSE:return "Tap to pause";
            case NEXT:return "Tap for next";
            case PREVIOUS:return "Tap for previous";
            case SEEK:return "Tap for "+(amount>0?"+":"")+amount+" s";
            case ABSOLUTE:return "Tap to go to "+amount+" s";
            case SPEED:return "Tap for "+amount+"% speed";
            default:return null;
        }
    }

    public boolean sameIntent(Command other) {
        return other != null && kind != Kind.UNKNOWN && kind == other.kind && amount == other.amount
                && text.equals(other.text)
                && (second == null ? other.second == null : second.sameIntent(other.second));
    }

    // Mixed-language recognition can offer a draft, never authority to act.
    // Keep vetoes separate from the grammar: "don't pause" and "pause" must
    // never be resolved in favor of the more easily parsed alternative.
    private static final Pattern TOKEN = Pattern.compile("[\\p{L}\\p{M}\\p{Nd}’']+");
    private static final Pattern VETO = Pattern.compile(
            "no|not|never|don't|don’t|dont|cannot|can't|can’t|won't|won’t|shouldn't|shouldn’t|without|cancel|stop|" +
            "undo|wrong|wait|instead|sorry|rather|except|or|nope|neither|mat|na|nahi|nahin|nhi|nain|ya|" +
            "मत|न|ना|नही|नहीं|मना|या|रद्द|ठहरो|रुको|रुक|रहने|बजाय|गलत|बल्कि");
    private static final Pattern FRAGMENT = Pattern.compile(
            "pause|play|continue|resume|next|previous|skip|video|song|music|jump|move|back|ago|rewind|ahead|forward|" +
            "seek|second|minute|speed|faster|slower|times|point|half|quarter|double|normal|hundred|thousand|" +
            "on|off|hide|enable|disable|turn|use|switch|set|select|pin|pins|always|prefer|change|save|subtitles|" +
            "captions|cc|audio|server|servers|sources|english|hindi|spanish|french|german|japanese|tamil|telugu|" +
            "open|close|show|edit|search|find|lyrics|queue|quality|chapters|lights|lighting|sakuga|joyride|skydive|" +
            "settings|library|home|help|meetune|meetube|aether|joi|editor|ott|album|playlist|wake|share|sharing|" +
            "screen|start|grant|approve|sign|allow|phone|call|mic|microphone|pichhe|roko|ruko|chalao|laga|kholo|" +
            "बदल|खोजो|सहेजो|सहेज|स्क्रीन|साझा|सवा|डेढ़|चाहिए|हटाओ|शुरू");

    /**
     * A single raw candidate for review when the other completed pass yielded
     * only silence or unrelated words. Null means do not prefill the field.
     * A missing, truncated or competing pass is never evidence of agreement.
     */
    public static String review(String primary, String alternate) {
        if (!validInput(primary) || !validInput(alternate)) return null;
        Command first = parse(primary), second = parse(alternate);
        boolean choseFirst = first.kind != Kind.UNKNOWN;
        if (choseFirst == (second.kind != Kind.UNKNOWN)) return null;
        if (vetoes(primary, !choseFirst) || vetoes(alternate, choseFirst)) return null;
        return choseFirst ? primary : alternate;
    }

    /** Never auto-select one side of a disagreement. A negation, correction or
     * incomplete turn blocks even the manual comparison shortcut. */
    static boolean canCompare(String primary,String alternate) {
        return validInput(primary) && validInput(alternate)
                && !primary.trim().isEmpty() && !alternate.trim().isEmpty() && !primary.equals(alternate)
                && !vetoes(primary,false) && !vetoes(alternate,false);
    }

    private static boolean vetoes(String text, boolean unknown) {
        if (text.contains("..") || text.contains("…")) return true;
        Matcher tokens = TOKEN.matcher(normalize(text));
        while (tokens.find()) {
            String word = tokens.group();
            if (VETO.matcher(word).matches()) return true;
            if (unknown && (WORDS.containsKey(word) || FRAGMENT.matcher(word).matches() ||
                    word.codePoints().anyMatch(Character::isDigit))) return true;
        }
        return false;
    }

    private static final Pattern OPEN_HINDI = Pattern.compile("(?i)^(?:joyride|skydive) +kholo[.!]?$");
    private static final Pattern LOCAL_PREFIX = Pattern.compile(
            "(?i)^(?:joyride|skydive|joi ride|sky dive)[ ,!।]+(?=\\S)");
    private static final Pattern WAKE = Pattern.compile(
            "(?i)^(?:(?:hey|हे|है|ए)[ ,]+)?(?:hable|habble|hubble|hay bull|हेबल|हैबल|हबल|हैब्बल|हैबिल)[ ,!।]+");
    private static final Pattern POLITE = Pattern.compile("(?i)^(?:please|कृपया|प्लीज़|प्लीज)[ ,]+");
    private static final Pattern FIND_START = Pattern.compile("(?i)^search +for +");
    private static final Pattern FIND_END = Pattern.compile(
            "(?i) +(?:(?:शब्द +)?खोजो|(?:search|सर्च) +(?:karo|करो|kar +do|कर +दो))[?!।.]*$");
    private static final Pattern NEGATIVE_END = Pattern.compile(
            "(?i)(?:^| )(?:मत|नहीं|नही|ना|mat|nahi|nahin|na|don't|don’t|not)$");
    private static final Pattern ENDING = Pattern.compile("[?!।.]+$");
    private static final Pattern SEPARATOR = Pattern.compile("[, ،]+");
    private static final Pattern COMPOUND = Pattern.compile(" and (?:(?:then|phir) )?");
    private static final Pattern TENS = Pattern.compile("\\b(twenty|thirty|forty|fifty|sixty|seventy|eighty|ninety)[ -](one|two|three|four|five|six|seven|eight|nine)\\b");

    private static boolean validInput(String raw) {
        if (raw == null || raw.length() > 160) return false;
        // Reject hidden line breaks, bidi overrides and broken UTF-16. Preserve joiners
        // in literal searches, including conjuncts and emoji. Never concatenate tokens.
        for (int i = 0; i < raw.length();) {
            int cp = raw.codePointAt(i);
            int type = Character.getType(cp);
            if (type == Character.CONTROL || type == Character.SURROGATE ||
                    type == Character.LINE_SEPARATOR || type == Character.PARAGRAPH_SEPARATOR ||
                    (type == Character.FORMAT && cp != 0x200c && cp != 0x200d)) return false;
            i += Character.charCount(cp);
        }
        return true;
    }

    public static Command parse(String raw) {
        if (!validInput(raw)) return of(Kind.UNKNOWN);
        String line = raw.trim();
        line = WAKE.matcher(line).replaceFirst("");
        line = POLITE.matcher(line).replaceFirst("");
        // A named assistant prefix never grants remote control. The remainder
        // must still pass the local grammar, including all confirmation gates.
        if (!OPEN_HINDI.matcher(line).matches())
            line = LOCAL_PREFIX.matcher(line).replaceFirst("");
        // Parse the search envelope before case folding, punctuation removal or
        // splitting compounds. Song titles can themselves be commands.
        Matcher start = FIND_START.matcher(line);
        if (start.find()) return search(line.substring(start.end()));
        Matcher end = FIND_END.matcher(line);
        if (end.find()) {
            String query = line.substring(0, end.start());
            return NEGATIVE_END.matcher(query).find() ? of(Kind.UNKNOWN) : search(query);
        }

        if (line.contains("..") || line.contains("…")) return of(Kind.UNKNOWN);
        String s = normalize(line);
        if (s.endsWith(" please")) s = s.substring(0, s.length() - 7);
        if (!s.contains(" and ")) return single(s);
        String[] pair = COMPOUND.split(s, -1);
        if (pair.length == 2) {
            Command a = single(pair[0]), b = single(pair[1]);
            if ((a.kind == Kind.SEEK || a.kind == Kind.ABSOLUTE) && b.kind == Kind.CAPTIONS)
                return new Command(a.kind, a.amount, a.text, b);
        }
        return of(Kind.UNKNOWN);
    }

    private static Command search(String query) {
        for (int i = 0; i < query.length();) {
            int cp = query.codePointAt(i);
            if (!Character.isSpaceChar(cp) && Character.getType(cp) != Character.FORMAT)
                return of(Kind.FIND, 0, query);
            i += Character.charCount(cp);
        }
        return of(Kind.UNKNOWN);
    }

    // Translate only complete words. Keep unknowns, negations, corrections and
    // qualifiers intact so they fail the closed grammar rather than disappearing.
    private static final Map<String,String> WORDS = vocabulary();

    private static String normalize(String input) {
        String s = Normalizer.normalize(input, Normalizer.Form.NFC).toLowerCase(Locale.ROOT)
                .replace("उप शीर्षक", "उपशीर्षक");
        // Only combine spelled-out compound numbers. Never silently reinterpret
        // adjacent digits or a correction like "20 5" as a single quantity.
        Matcher pair = TENS.matcher(s);
        if (pair.find()) {
            StringBuffer converted = new StringBuffer();
            do {
                int total = Integer.parseInt(WORDS.get(pair.group(1))) + Integer.parseInt(WORDS.get(pair.group(2)));
                pair.appendReplacement(converted, Integer.toString(total));
            } while (pair.find());
            s = pair.appendTail(converted).toString();
        }
        StringBuilder letters = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (Character.isSpaceChar(c)) c = ' ';
            else if (Character.isDigit(c)) c = (char) ('0' + Character.digit(c, 10));
            else if (c == '٫') c = '.';
            letters.append(c);
        }
        String phrase = ENDING.matcher(letters).replaceFirst("");
        StringBuilder result = new StringBuilder(phrase.length());
        for (String word : SEPARATOR.split(phrase)) {
            if (word.isEmpty()) continue;
            if (result.length() > 0) result.append(' ');
            result.append(WORDS.getOrDefault(word, word));
        }
        return result.toString();
    }

    private static Map<String,String> vocabulary() {
        Map<String,String> words = new HashMap<>();
        aliases(words,"and","और aur");
        aliases(words,"phir","फिर");
        aliases(words,"karo","करो करिए कीजिए");
        aliases(words,"kar","कर");
        aliases(words,"ko","को");
        aliases(words,"ki","की");
        aliases(words,"mein","में me");
        aliases(words,"par","पर पे pe");
        aliases(words,"jao","जाओ");
        aliases(words,"le","ले");
        aliases(words,"kholo","खोलो खोलिए");
        aliases(words,"dikhao","दिखाओ dikhayo");
        aliases(words,"dikha","दिखा");
        aliases(words,"chuno","चुनो चुनिए");
        aliases(words,"laga","लगा");
        aliases(words,"lagao","लगाओ");
        aliases(words,"chala","चला");
        aliases(words,"chalao","चलाओ चलाइए");
        aliases(words,"roko","रोको रोकिए");
        aliases(words,"rok","रोक");
        aliases(words,"off","बंद बन्द band ऑफ ऑफ़");
        aliases(words,"on","चालू चालु chalu chaalu ऑन");
        aliases(words,"always","हमेशा hamesha humesha");
        aliases(words,"use","इस्तेमाल यूज़ यूज");
        aliases(words,"pin","पिन");
        aliases(words,"this","इस इसी ये यह is iss isi ye yeh");
        aliases(words,"server","सर्वर");
        aliases(words,"servers","सर्वर्स");
        aliases(words,"english","अंग्रेज़ी अंग्रेजी इंग्लिश angrezi angreji");
        aliases(words,"hindi","हिंदी हिन्दी");
        aliases(words,"captions","caption कैप्शन कैप्शंस कैप्शन्स");
        aliases(words,"subtitles","subtitle उपशीर्षक सबटाइटल सबटाइटल्स");
        aliases(words,"audio","ऑडियो आवाज़ आवाज awaaz awaz");
        aliases(words,"song","गीत गाना gaana gana सॉन्ग");
        aliases(words,"video","वीडियो विडियो");
        aliases(words,"pause","पॉज पॉज़ पॉस");
        aliases(words,"play","प्ले");
        aliases(words,"playback","प्लेबैक");
        aliases(words,"next","अगला अगली agla agli नेक्स्ट");
        aliases(words,"previous","पिछला पिछली pichla pichhla प्रीवियस");
        aliases(words,"lyrics","लिरिक्स");
        aliases(words,"queue","क्यू");
        aliases(words,"quality","गुणवत्ता क्वालिटी");
        aliases(words,"settings","setting सेटिंग सेटिंग्स");
        aliases(words,"joi","joy जॉय जोई");
        aliases(words,"editor","एडिटर");
        aliases(words,"aether","ether ईथर एथर");
        aliases(words,"mode","मोड");
        aliases(words,"my","माय");
        aliases(words,"ott","ओटीटी");
        aliases(words,"meetune","मीट्यून");
        aliases(words,"joyride","जॉयराइड");
        aliases(words,"skydive","स्काईडाइव");
        aliases(words,"side","साइड");
        aliases(words,"lighting","लाइटिंग रोशनी roshni");
        aliases(words,"sakuga","सकुगा साकुगा");
        aliases(words,"cancel","रद्द कैंसल कैंसिल");
        aliases(words,"speed","रफ़्तार रफ्तार गति रफतार स्पीड raftaar");
        aliases(words,"times","गुना guna");
        aliases(words,"point","दशमलव पॉइंट");
        aliases(words,"back","पीछे पिछे peeche piche peechhe pichhe backwards backward");
        aliases(words,"forward","आगे aage agey aagay");
        aliases(words,"second","seconds sec secs सेकंड सेकण्ड सेकेंड सैकंड सेकंद");
        aliases(words,"minute","minutes min mins मिनट");
        aliases(words,"0","zero शून्य जीरो");
        aliases(words,"1","one एक ek");
        // "do" / "दो" is also a Hindi verb. Resolve only in a quantity or verb slot.
        aliases(words,"do","दो");
        aliases(words,"2","two");
        aliases(words,"3","three तीन teen");
        aliases(words,"4","four चार chaar char");
        aliases(words,"5","five पाँच पांच paanch panch");
        aliases(words,"6","six छह छः chhe");
        aliases(words,"7","seven सात saat");
        aliases(words,"8","eight आठ aath");
        aliases(words,"9","nine नौ nau");
        aliases(words,"10","ten दस dus das");
        aliases(words,"11","eleven ग्यारह gyarah");
        aliases(words,"12","twelve बारह barah");
        aliases(words,"13","thirteen तेरह terah");
        aliases(words,"14","fourteen चौदह chaudah");
        aliases(words,"15","fifteen पंद्रह पन्द्रह pandrah");
        aliases(words,"16","sixteen सोलह solah");
        aliases(words,"17","seventeen सत्रह satrah");
        aliases(words,"18","eighteen अठारह atharah");
        aliases(words,"19","nineteen उन्नीस unnis");
        aliases(words,"20","twenty बीस bees");
        aliases(words,"25","पच्चीस pachis");
        aliases(words,"30","thirty तीस tees");
        aliases(words,"40","forty चालीस chalis");
        aliases(words,"45","पैंतालीस");
        aliases(words,"50","fifty पचास pachas");
        aliases(words,"60","sixty साठ saath");
        aliases(words,"70","seventy सत्तर sattar");
        aliases(words,"80","eighty अस्सी assi");
        aliases(words,"90","ninety नब्बे nabbe");
        return words;
    }

    private static void aliases(Map<String,String> words, String value, String variants) {
        for (String word : Normalizer.normalize(variants, Normalizer.Form.NFC).split(" "))
            words.put(word, value);
    }

    private static final String DO = "(?:karo|kar do)";
    private static final String QUANTITY = "([0-9]{1,4}|do)";
    private static final Pattern JUMP = Pattern.compile(
            "(?:(?:go|skip|jump|move) )?(rewind|back|forward|fast forward|ahead|seek to|go to) " +
            QUANTITY + "(?: (second|minute))?");
    private static final Pattern HINDI_JUMP = Pattern.compile(
            "(?:(?:video|song|playback)(?: ko)? )?" + QUANTITY +
            " (second|minute) (back|forward|(?:ke point )?par)(?: (?:le )?(?:jao|" + DO + "))?");
    private static final Pattern RATE = Pattern.compile(
            "(?:(?:set )?(?:playback )?speed(?: to)?|play at) " +
            "(0?\\.5|0?\\.75|1|1\\.0|1\\.25|1\\.5|1\\.75|2|2\\.0|do|sawa|sava|सवा|डेढ़|dedh|" +
            "(?:0 )?point (?:5|7 5|75)|1 point (?:5|2 5|do 5|25|7 5|75))" +
            "(?: ?x| times)?(?: " + DO + ")?");
    private static final String LANGUAGE = "(english|hindi|spanish|french|german|japanese|tamil|telugu)";
    private static final String TRACK_TYPE = "(audio|captions|subtitles|cc)";
    private static final Pattern TRACK = Pattern.compile(
            "(?:(pin|always prefer|always|use|switch to|show|turn on|switch on|enable|set) )?" +
            LANGUAGE + " (?:ki )?" + TRACK_TYPE +
            "(?: (?:ko )?(on(?: " + DO + ")?|dikhao|dikha do|chuno|laga do|lagao|" +
            "(?:pin|always use|use) " + DO + "))?");
    private static final Pattern TRACK_LANGUAGE_LAST = Pattern.compile(
            TRACK_TYPE + " " + LANGUAGE + " mein (?:laga do|" + DO + ")");
    private static final Pattern SAVE_SERVER = Pattern.compile(
            "pin (?:this )?server|(?:this )?server (?:ko )?(?:pin " + DO +
            "|always chuno|सहेजो|सहेज do|save " + DO + ")");
    private static final Pattern CC = Pattern.compile(
            "(?:(?:turn|switch) on |enable |show |use |set )?(?:captions|subtitles|cc)(?: on)?");
    private static final Pattern CC_SWITCH = Pattern.compile(
            "(?:captions|subtitles|cc)(?: ko)? (on|off)(?: " + DO + ")?");
    private static final Pattern SWITCH = Pattern.compile(
            "(?:turn |switch )?(?:(on|off) )?(side lighting|किनारे ki lighting|lights|lighting|sakuga|sakuga particles)" +
            "(?: (?:ko )?(on|off)(?: " + DO + ")?)?");
    private static final Pattern PLAY = Pattern.compile(
            "(?:ab |अब )?(?:play|resume|continue)(?: music| playback| video| song)?(?: " + DO + ")?|" +
            "(?:song|video|music)(?: ko)? play " + DO + "|" +
            "(?:song |video |phir से |phir se )?(?:chalao|chala do)");
    private static final Pattern PAUSE = Pattern.compile(
            "(?:चल रहा |chal raha )?(?:(?:video|song|music|playback)(?: ko)? )?" +
            "(?:roko|rok do|pause(?: " + DO + ")?)|pause (?:video|song|music|playback)");
    private static final Pattern STEP = Pattern.compile(
            "(?:play (?:the )?)?(next|previous)(?: (?:track|song|video))?(?: (?:chalao|chala do|lagao|laga do))?");
    private static final Pattern SHOW = Pattern.compile(
            "(lyrics|गाने के बोल|queue|forward आने वाले गाने|quality(?: options)?|" +
            "video ki quality|servers|server ki सूची|chapters) (?:kholo|dikhao|dikha do)");

    private static Command single(String s) {
        switch (s) {
            case "रुको": case "ruko": return of(Kind.PAUSE);
            case "skip this song": case "this song बदल do": return of(Kind.NEXT);
            case "rewind": return of(Kind.SEEK,-10,"");
            case "skip ahead": case "fast forward": return of(Kind.SEEK,10,"");
            case "normal speed": return of(Kind.SPEED,100,"");
            case "hide captions": case "hide subtitles": case "turn off captions": case "turn off subtitles":
            case "disable subtitles": case "disable captions": return of(Kind.CAPTIONS,-1,"");
            case "sources": case "show servers": return of(Kind.SOURCES);
            case "quality": case "change quality": case "video quality": case "show quality": return of(Kind.QUALITY);
            case "chapters": case "show chapters": return of(Kind.CHAPTERS);
            case "lyrics studio": case "open lyrics studio": case "lyrics settings":
            case "lyrics studio kholo": case "lyrics ki settings kholo": return of(Kind.LYRIC_STYLE);
            case "lyrics": case "show lyrics": case "open lyrics": return of(Kind.LYRICS);
            case "queue": case "show queue": case "open queue": case "open the queue": case "up next": return of(Kind.QUEUE);
            case "open home": case "home": case "home kholo": return of(Kind.HOME);
            case "library": case "open library": case "library kholo": return of(Kind.LIBRARY);
            case "search": case "open search": case "search kholo": return of(Kind.SEARCH);
            case "meetune": case "mee tune": case "open meetune": case "open mee tune": case "open music":
            case "meetune kholo": return of(Kind.TUNES);
            case "aether": case "open aether": case "switch to aether":
            case "aether kholo": case "aether mode kholo": return of(Kind.AETHER);
            case "joi editor": case "open joi editor": case "edit album": case "edit playlist":
            case "joi editor kholo": return of(Kind.EDITOR);
            case "joi settings": case "open joi settings": case "joi settings kholo": return of(Kind.JOI);
            case "my ott": case "open my ott": case "open my o t t": case "my ott kholo": return of(Kind.OTT);
            case "customize my ott": case "customise my ott": case "my ott settings": case "open my ott settings":
            case "my ott ki settings kholo": case "my ott settings kholo": return of(Kind.STUDIO);
            case "open joyride": case "open joi ride": case "open skydive": case "open sky dive":
            case "joyride": case "skydive": case "joyride kholo": case "skydive kholo": return of(Kind.JOYRIDE);
            case "open settings": case "settings": case "settings kholo": return of(Kind.SETTINGS);
            case "cancel": case "cancel karo": case "cancel kar do": case "never mind":
            case "नहीं": case "नही": case "nahi": case "nahin": return of(Kind.CANCEL);
            case "stop listening": case "disable wake word": return of(Kind.STOP);
            case "help": case "hable settings": case "habble settings": return of(Kind.HELP);
        }
        Matcher m = JUMP.matcher(s);
        if (m.matches()) return jump(m.group(1), m.group(2), m.group(3));
        m = HINDI_JUMP.matcher(s);
        if (m.matches()) return jump(m.group(3), m.group(1), m.group(2));
        m = RATE.matcher(s);
        if (m.matches()) return rate(m.group(1));
        m = TRACK.matcher(s);
        if (m.matches()) return track(m.group(1), m.group(2), m.group(3), m.group(4));
        m = TRACK_LANGUAGE_LAST.matcher(s);
        if (m.matches()) return track("use", m.group(2), m.group(1), null);
        if (SAVE_SERVER.matcher(s).matches()) return of(Kind.PIN_SERVER);
        m = CC_SWITCH.matcher(s);
        if (m.matches()) return of(Kind.CAPTIONS, m.group(1).equals("on") ? 1 : -1, "");
        if (CC.matcher(s).matches()) return of(Kind.CAPTIONS,1,"");
        m = SWITCH.matcher(s);
        if (m.matches() && (m.group(1)==null) != (m.group(3)==null)) {
            String toggle = m.group(1)==null ? m.group(3) : m.group(1);
            return of(m.group(2).startsWith("sakuga") ? Kind.SPARKS : Kind.LIGHTS, toggle.equals("on") ? 1 : 0, "");
        }
        if (PAUSE.matcher(s).matches()) return of(Kind.PAUSE);
        if (PLAY.matcher(s).matches()) return of(Kind.PLAY);
        m = STEP.matcher(s);
        if (m.matches()) return of(m.group(1).equals("next") ? Kind.NEXT : Kind.PREVIOUS);
        m = SHOW.matcher(s);
        if (m.matches()) {
            String target = m.group(1);
            if (target.startsWith("server")) return of(Kind.SOURCES);
            if (target.contains("quality")) return of(Kind.QUALITY);
            if (target.equals("chapters")) return of(Kind.CHAPTERS);
            if (target.equals("lyrics") || target.endsWith("बोल")) return of(Kind.LYRICS);
            return of(Kind.QUEUE);
        }
        return of(Kind.UNKNOWN);
    }

    private static Command jump(String direction, String quantity, String unit) {
        if (quantity.equals("do") && unit == null) return of(Kind.UNKNOWN);
        int n = quantity.equals("do") ? 2 : Integer.parseInt(quantity);
        if ("minute".equals(unit)) n *= 60;
        if (direction.endsWith(" to") || direction.endsWith("par")) return of(Kind.ABSOLUTE, n, "");
        if (n == 0 || n > 600) return of(Kind.UNKNOWN);
        return of(Kind.SEEK, direction.equals("back") || direction.equals("rewind") ? -n : n, "");
    }

    private static Command rate(String value) {
        switch (value) {
            case "do": return of(Kind.SPEED, 200, "");
            case "sawa": case "sava": case "सवा": return of(Kind.SPEED,125,"");
            case "डेढ़": case "dedh": return of(Kind.SPEED,150,"");
            default:
                String decimal = value.replace("point ", ".").replace("do ", "2").replace(" ", "");
                return of(Kind.SPEED, Math.round(Float.parseFloat(decimal) * 100), "");
        }
    }

    private static Command track(String prefix, String language, String type, String suffix) {
        boolean audio = type.equals("audio");
        boolean keep = "always".equals(prefix);
        // Do not let a second operation override a leading verb. A Hindi
        // persistence qualifier may precede the selection verb at the end.
        if (prefix != null && suffix != null && !keep) return of(Kind.UNKNOWN);
        if (audio) {
            if (prefix == null && suffix == null) return of(Kind.UNKNOWN);
            if (prefix != null && !keep && !prefix.equals("always prefer") && !prefix.equals("use")
                    && !prefix.equals("switch to") && !prefix.equals("pin")) return of(Kind.UNKNOWN);
            if (suffix != null && !(suffix.equals("chuno") || suffix.startsWith("pin ")
                    || suffix.startsWith("always use ") || suffix.startsWith("use "))) return of(Kind.UNKNOWN);
        }
        boolean pin = keep || "pin".equals(prefix) || "always prefer".equals(prefix)
                || (suffix != null && (suffix.startsWith("pin ") || suffix.startsWith("always ")));
        return of(pin ? (audio ? Kind.PIN_AUDIO : Kind.PIN_CAPTION)
                : (audio ? Kind.AUDIO : Kind.CAPTIONS), 1, language);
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
