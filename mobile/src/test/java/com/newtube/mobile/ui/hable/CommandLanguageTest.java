package com.newtube.mobile.ui.hable;

import org.junit.Test;

import java.text.Normalizer;
import java.util.Random;

import static com.newtube.mobile.ui.hable.Command.Kind.*;
import static org.junit.Assert.*;

/** Pure JVM tests for finished transcripts. Context and capture are tested separately. */
public class CommandLanguageTest {
    @Test public void remoteNamesCannotBypassLocalCommandRules() {
        matches("lyrics studio", "Hey Habble, open lyrics studio", "Joyride lyrics settings", "lyrics studio kholo");
        matches("pause","Habble, Joyride pause","skydive pause");
        matches("open joyride","joyride","joyride kholo","skydive kholo");
        matches("pin this server","Joyride pin this server");
        matches("search for Joyride pause","skydive search for Joyride pause");
        reject("joyride don't pause","start joyride","joyride grant sharing","skydive allow microphone");
    }

    @org.junit.Test public void dockedReviewCannotShowOtherCapabilities() {
        org.junit.Assert.assertEquals("Tap for -10 s",Command.parse("back ten seconds").transportPrompt());
        org.junit.Assert.assertEquals("Tap for 125% speed",Command.parse("speed 1.25").transportPrompt());
        for(String phrase:new String[]{"pin this server","start joyride","pause mat karo",
                "search for play","go back ten seconds and turn on English captions","nonsense"}){
            org.junit.Assert.assertNull(phrase,Command.parse(phrase).transportPrompt());
        }
    }

    private static void matches(String canonical, String... alternatives) {
        Command expected = Command.parse(canonical);
        assertNotEquals(canonical, UNKNOWN, expected.kind);
        for (String text : alternatives) {
            Command got = Command.parse(text);
            assertTrue(text + " produced " + got.kind, expected.sameIntent(got));
            assertTrue(text, expected.sameIntent(Command.consensus(text, canonical)));
        }
    }

    private static void reject(String... samples) {
        for (String text : samples) assertEquals(text, UNKNOWN, Command.parse(text).kind);
    }

    @Test public void speechCanSplitHindiSubtitleAndUseRegionalTimeUnits() {
        matches("turn on English subtitles", "अंग्रेज़ी उप शीर्षक चालू करो.");
        matches("go back ten seconds", "१० सेकंद पीछे जाओ.");
        reject("अंग्रेज़ी उप शीर्षक चालू मत करो", "१० सेकंद पीछे मत जाओ");
    }

    @Test public void wakeAndPlayback() {
        matches("pause", "पॉज़ करो।", "चल रहा वीडियो रोक दो", "गाना रोको", "Hey Habble! Pause playback.", "Hey, Habble, pause!", "ए हैबल गाना रोको",
                "Hey Hable, playback pause kar do", "प्लेबैक पॉज कर दो", "हे हैबल, वीडियो को रोको");
        matches("play", "Ab play karo", "फिर से चलाओ", "Phir se chalao", "resume playback");
        matches("next", "अगला गाना चलाओ", "Play the next track", "next gaana laga do", "नेक्स्ट सॉन्ग चलाओ");
        matches("previous", "पिछली वीडियो चलाओ", "play the previous song", "pichla gaana chalao");
        matches("cancel", "नहीं", "नही", "कैंसिल करो", "रद्द कर दो", "cancel kar do");
    }

    @Test public void quantitiesAndDirection() {
        matches("skip ahead 10 seconds", "हेबल दस सेकंड आगे जाओ", "Dus seconds aage karo",
                "वीडियो को दस सेकेंड आगे ले जाओ", "Go forward ١٠ seconds", "Go forward ۱۰ seconds");
        matches("go back 10 seconds", "Video ko ten seconds peeche karo", "गाना १० सेकंड पीछे करो",
                "Hey Habble, dus second piche le jao!", "हे हैबल दस सेकंड पीछे जाओ");
        matches("seek to 120 seconds", "दो मिनट पर जाओ", "2 minute ke point par jao");
        matches("go back 2 minutes", "do minute peeche karo", "दो मिनट पीछे ले जाओ");
        matches("go forward 25 seconds", "twenty five seconds forward", "पच्चीस सेकंड आगे जाओ");
        matches("skip ahead 600 seconds", "दस मिनट आगे जाओ");
        reject("11 minute piche karo", "६०१ सेकंड आगे", "११ मिनट पीछे", "go forward ० seconds",
                "go back do", "ten seconds forward or back", "दो मिनट या तीस सेकंड आगे", "go back 1.5 minutes");
        assertEquals(0L, Command.parse("दस सेकंड पीछे").target(2500, 120000));
        assertEquals(55000L, Command.parse("दस सेकंड आगे").target(45000, 120000));
    }

    @Test public void exactSpeedWhitelist() {
        matches("speed 1.25", "स्पीड १.२५x कर दो", "गति सवा गुना करो", "रफ़्तार सवा गुना कर दो",
                "speed one point two five", "speed one point twenty five", "स्पीड एक दशमलव दो पांच गुना कर दो",
                "speed ١٫٢٥", Normalizer.normalize("रफ़्तार १.२५ गुना", Normalizer.Form.NFD));
        matches("speed 1.5", "गति डेढ़ गुना", "speed one point five times");
        matches("speed 0.75", "speed zero point seven five");
        matches("speed 2", "रफ़्तार दो गुना करो");
        reject("speed १.२५५", "speed 1.3", "speed एक दो", "speed 2...","speed 1 point two", "speed तीन");
    }

    @Test public void oneTimeSelectionAndPinsStayDifferent() {
        matches("use English subtitles", "अंग्रेजी उपशीर्षक दिखाओ", "English subtitles chalu karo", "इंग्लिश सबटाइटल्स चालू करो");
        matches("hide captions", "उपशीर्षक बंद कर दो", "captions off kar do");
        matches("use Hindi audio", "हिंदी की आवाज़ चुनो", "ऑडियो हिंदी में करो", "Audio Hindi mein karo");
        matches("pin Hindi audio", "हमेशा हिंदी की आवाज़ चुनो", "Hindi audio hamesha use karo", "हिंदी ऑडियो पिन करो");
        matches("pin English captions", "हमेशा अंग्रेज़ी उपशीर्षक दिखाओ", "English subtitles ko pin karo");
        matches("pin this server", "इसी सर्वर को हमेशा चुनो", "ये सर्वर पिन कर दो", "iss server ko pin karo");
        reject("show Hindi audio", "turn on Hindi audio", "use Hindi audio pin karo", "pin Hindi captions off",
                "use English Hindi subtitles", "always prefer Hindi", "English captions on off", "audio pin karo");
        assertTrue(Command.parse("हिंदी की आवाज़ चुनो").matchesLanguage("hi-IN"));
        assertFalse(Command.parse("हिंदी की आवाज़ चुनो").matchesLanguage("en-GB"));
    }

    @Test public void commandsStayScopedToHost() {
        matches("open joi editor", "जॉय एडिटर खोलो", "Joi editor kholo");
        matches("open aether", "ईथर खोलो", "aether mode kholo");
        matches("my ott settings", "My OTT ki settings kholo", "माय ओटीटी की सेटिंग खोलो");
        matches("open Joyride", "जॉयराइड खोलो", "Skydive kholo", "open joy ride");
        matches("show servers", "सर्वर की सूची दिखाओ", "Servers dikhao");
        matches("show quality", "वीडियो की गुणवत्ता दिखाओ", "Quality options dikhao");
        matches("open lyrics", "गाने के बोल दिखाओ", "Lyrics dikha do");
        matches("queue", "आगे आने वाले गाने दिखाओ", "Queue kholo");
        matches("turn on lighting", "किनारे की रोशनी चालू करो", "side lighting on kar do");
        matches("turn off sakuga", "सकुगा बंद कर दो", "Sakuga off karo");
        reject("जॉयराइड खोलो और स्क्रीन साझा करो", "open Joyride and approve", "स्क्रीन शेयर करो",
                "open https://example.org", "share my microphone", "run a command", "start skydive automatically");
    }

    @Test public void keepLiteralSearchDataOutOfTheGrammar() {
        for (String query : new String[]{"Joi & More?!", "Don't pause, play", "C++   २.०", "“Hey Hable”",
                "फिर से चलाओ और रोको", "pause please", "👩‍🎤", "Open Joyride", "चाँद"}) {
            for (String utterance : new String[]{"Hey Habble, search for " + query,
                    query + " search karo", query + " शब्द खोजो"}) {
                Command parsed = Command.parse(utterance);
                assertEquals(utterance, FIND, parsed.kind);
                assertEquals(utterance, query, parsed.text);
                assertNull(parsed.second);
            }
        }
        reject("search for ", "search for \u200d", "गाना मत खोजो", "song mat search karo", "do not search for pause");
    }

    @Test public void rejectNegationCorrectionsAndUnsafeCompound() {
        reject("pause mat karo", "गाना मत रोको", "बंद मत करो", "Play mat karna", "play नहीं pause",
                "nahin, play", "pause, no, skip", "pause और गाना चलाओ", "turn off lighting on",
                "pause and show captions", "go back and play", "दस सेकंड आगे या पीछे जाओ",
                "go back ten seconds and pin English captions", "दस सेकंड पीछे और सबटाइटल पिन करो",
                "ten seconds aage karo aur English subtitles dikhao aur rewind", "pause...", "pause…");
        matches("skip ahead ten seconds and show English subtitles",
                "दस सेकंड आगे जाओ और अंग्रेज़ी उपशीर्षक दिखाओ",
                "ten seconds aage karo aur phir English subtitles dikhao");
    }

    @Test public void alternativeDecodesMustAgreeOnEverySlot() {
        String[][] conflicts = {
                {"play","pause"}, {"resume","play mat karo"}, {"pause",null}, {"pause","pause mat karo"},
                {"go back 10 seconds", "दस सेकंड आगे"}, {"go back 10 seconds", "बीस सेकंड पीछे"},
                {"go back 10 seconds", "दस सेकंड पर जाओ"}, {"show English subtitles","use Hindi captions"},
                {"use Hindi audio","hindi audio pin karo"}, {"pin Hindi captions","हिंदी ऑडियो पिन करो"},
                {"skip ahead and show captions","skip ahead"}, {"skip ahead and show captions","skip ahead and hide captions"},
                {"search for A", "search for B"}, {"turn on lighting","turn off lighting"}, {"cancel","play"}
        };
        for (String[] pair : conflicts) {
            assertEquals(UNKNOWN, Command.consensus(pair[0], pair[1]).kind);
            assertEquals(UNKNOWN, Command.consensus(pair[1], pair[0]).kind);
        }
        assertFalse(Command.parse("unknown").sameIntent(Command.parse("unknown")));
    }

    @Test public void reviewReturnsOnlyASingleNonConflictingEditableCandidate() {
        String valid = "हे हैबल, गीत प्ले करो";
        assertEquals(PLAY, Command.parse(valid).kind);
        assertEquals(valid, Command.review(valid, "unintelligible"));
        assertEquals(valid, Command.review("I heard static", valid));
        assertEquals(valid, Command.review(valid, ""));
        assertEquals("दस सेकंड पीछे जाओ", Command.review("garbled", "दस सेकंड पीछे जाओ"));
        assertNull(Command.review(null, valid));
        assertNull(Command.review("???", ""));
        assertNull(Command.review("pause", "pause"));
        assertNull(Command.review("pause", "play"));
        assertNull(Command.review("open Joyride", "switch to Aether"));
        assertNull(Command.review("search for do not pause", "garbled"));
        for (String other : new String[]{"Pause mat karo", "please DO NOT.", "don't", "नहीं", "cancel",
                "ज़रा ठहरो", "turn it off", "hindi", "English track?", "सीक मत करो", "No, sorry",
                "10", "७", "पंद्रह", "open", "or …", "peEche", "अगला?", "back", "ago", "रुको",
                "play now", "Unknown...", "malformed\u202e", "x".repeat(161), "x\ny", "always prefer", "pins"}) {
            assertNull(other, Command.review("go forward ten seconds", other));
            assertNull(other, Command.review(other, "go forward ten seconds"));
        }
    }

    @Test public void rejectHiddenAndCorruptedInput() {
        reject(null, "", "hey habble", "search for \udc00test", "pause\u0000", "\u202eplay",
                "go\nback ten seconds", "play\u2028music", "p\u200bause", "play" + " ".repeat(157));
        matches("go back 10 seconds", "go\u00a0back ten seconds");
        Random rng = new Random(813);
        String[] negatives = {"नहीं","नही","nahi","nahin","no","never","don't","मत","mat"};
        String[] actions = {"pause","play","next","खोलो","सेटिंग्स खोलो","pin this server","open joyride",
                "open my ott settings","speed 1.25","जॉय एडिटर खोलो","रोको","प्ले करो","show captions"};
        for (int i = 0; i < 3000; i++) {
            String word = negatives[rng.nextInt(negatives.length)];
            String action = actions[rng.nextInt(actions.length)];
            reject(word + " " + action, action + " " + word, action + " and " + word);
        }
    }
}
