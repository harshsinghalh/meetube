package com.newtube.mobile.ui.hable;

import org.junit.Test;
import java.io.*;
import java.nio.file.Files;
import java.util.zip.GZIPOutputStream;
import static org.junit.Assert.*;

@org.junit.runner.RunWith(org.robolectric.RobolectricTestRunner.class)
@org.robolectric.annotation.Config(sdk=34,application=android.app.Application.class)
@org.robolectric.annotation.ConscryptMode(org.robolectric.annotation.ConscryptMode.Mode.OFF)
public class TinySpeechTest {
    @Test public void replacePartialsNeverExecuteEarly() throws Exception {
        TinyWords w = new TinyWords();
        w.accept("[{\"type\":\"partial\",\"open\":[{\"text\":\"pause\"}],\"tail\":[]}]");
        assertEquals("pause",w.display());
        assertFalse(w.ready());
        w.accept("[{\"type\":\"partial\",\"open\":[{\"text\":\"pause\"}],\"tail\":[{\"text\":\"मत\"}]}]");
        assertEquals("pause मत",w.display());
        w.accept("[{\"type\":\"commit\",\"words\":[{\"text\":\"रुको\"},{\"text\":\"।\",\"join\":true}]}]");
        assertFalse(w.ready());
        assertEquals("रुको।",w.display());
        w.accept("[{\"type\":\"eou\",\"p\":0.2}]");
        assertFalse(w.ready());
        w.accept("[{\"type\":\"replace\",\"words\":[{\"text\":\"अगला\"}]},{\"type\":\"eou\",\"p\":0.91}]");
        assertTrue(w.ready());
        assertEquals("अगला",w.finish());
    }

    @Test public void truncatedAndMalformedTurnsCannotDispatch() throws Exception {
        for(String json:new String[]{"[{\"type\":\"eou\",\"p\":9}]","{}","[{\"type\":\"tap\"}]",
                "[{\"type\":\"commit\",\"words\":[{\"text\":\""+"X".repeat(161)+"\"}]}]"}) {
            assertThrows(Exception.class,()->new TinyWords().accept(json));
        }
        TinyWords w=new TinyWords();
        w.accept("[{\"type\":\"commit\",\"words\":[{\"text\":\"pause\"}]},{\"type\":\"eou\",\"p\":0.5}]");
        assertThrows(Exception.class,w::finish);
    }

    @Test public void onlySilentCompletedAlternateCanYieldEmptyDraft() throws Exception {
        TinyWords silence=new TinyWords();
        assertEquals("",silence.finishAlternate());
        assertThrows(IllegalStateException.class,silence::finishAlternate);
        TinyWords unfinished=new TinyWords();
        unfinished.accept("[{\"type\":\"partial\",\"open\":[{\"text\":\"no\"}],\"tail\":[]}]");
        assertThrows(IllegalStateException.class,unfinished::finishAlternate);
        assertThrows(IllegalStateException.class,()->new TinyWords().finish());
    }

    @Test public void downloadBoundsAndRollback() throws Exception {
        File root=Files.createTempDirectory("packs").toFile();
        ByteArrayOutputStream raw=new ByteArrayOutputStream();
        try(GZIPOutputStream gzip=new GZIPOutputStream(raw)){gzip.write("test".getBytes());}
        byte[] bytes=raw.toByteArray();
        SpeechPacks.Asset valid=new SpeechPacks.Asset("test",bytes.length,4,
                SpeechPacks.digest(bytes),SpeechPacks.digest("test".getBytes()));
        File output=new File(root,"test");
        valid.extract(new ByteArrayInputStream(bytes),output,n->{});
        assertEquals("test",Files.readString(output.toPath()));
        SpeechPacks.Asset shortLimit=new SpeechPacks.Asset("test",bytes.length,3,valid.zippedHash,valid.hash);
        assertThrows(IOException.class,()->shortLimit.extract(new ByteArrayInputStream(bytes),output,n->{}));
        assertThrows(IOException.class,()->valid.extract(new ByteArrayInputStream(bytes),output,n->{throw new InterruptedIOException();}));
        bytes[bytes.length-3]^=1;
        assertThrows(IOException.class,()->valid.extract(new ByteArrayInputStream(bytes),output,n->{}));
        assertFalse(output.exists());
        assertFalse(SpeechPacks.ready(root,1));
        assertFalse(SpeechPacks.ready(root,3));
    }
}
