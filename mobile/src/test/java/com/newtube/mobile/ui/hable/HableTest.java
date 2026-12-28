package com.newtube.mobile.ui.hable;

import java.io.*;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;
import static com.newtube.mobile.ui.hable.Command.Kind.*;

public class HableTest {
    @Test public void scopedCommandsAndTrackSelection() {
        Command request=Command.parse("Hey Hable, please go back ten seconds and turn on English captions!");
        assertEquals(SEEK, request.kind);
        assertEquals(-10, request.amount);
        assertEquals(0,request.target(3000,10000));
        assertEquals(CAPTIONS,request.second.kind);
        assertTrue(request.second.matchesLanguage("en-GB"));
        assertFalse(request.second.matchesLanguage("fr"));
        assertFalse(request.second.matchesLanguage(null));
        assertEquals(PIN_AUDIO,Command.parse("pin Hindi audio").kind);
        assertEquals(PIN_CAPTION,Command.parse("Always prefer Japanese subtitles").kind);
        assertEquals(PIN_SERVER,Command.parse("Pin this server").kind);
        assertEquals(PAUSE,Command.parse("हेबल रुको।").kind);
        assertEquals(PLAY,Command.parse("chalao").kind);
        assertEquals(EDITOR,Command.parse("Open Joy editor").kind);
        assertEquals(AETHER,Command.parse("Open ether").kind);
        assertEquals(STUDIO,Command.parse("Open My OTT settings").kind);
        assertEquals(0,Command.parse("Switch Sakuga off").amount);
        assertEquals(1,Command.parse("Turn on side lighting").amount);
        assertEquals(125,Command.parse("set speed to 1.25x").amount);
        assertEquals(ABSOLUTE,Command.parse("go to 5 minutes").kind);
        assertEquals(4000,Command.parse("go to 5 minutes").target(900,4000));
        assertEquals(FIND,Command.parse("search for play and pause").kind);
        assertEquals(STOP,Command.parse("stop listening").kind);
    }

    @Test public void rejectAmbiguousOrUnboundedInput() {
        for(String bad:new String[]{null,"","hey hable","play and pause","play then pin this server",
                "pause and pin English audio","pin this server and use Hindi captions","speed 55","speed NaN",
                "open https://example.com","launch shell","go back 11 minutes","skip ahead 601 seconds",
                "turn on lighting off","play\nopen settings","do not play","rewind and pause and turn on captions",
                "please don't pause","format device","pause"+" ".repeat(4000)}) {
            assertEquals(bad,UNKNOWN,Command.parse(bad).kind);
        }
    }

    @Test public void boundedStress() {
        Random r=new Random(240);
        for(int i=0;i<10000;i++) {
            int step=r.nextInt(600)+1;
            int duration=1+r.nextInt(86400000);
            int pos=r.nextInt(duration);
            int sign=r.nextBoolean()?1:-1;
            Command cmd=Command.parse((sign>0?"skip ahead ":"go back ")+step+" seconds");
            assertEquals(SEEK,cmd.kind);
            assertEquals(Math.max(0,Math.min(duration,pos+sign*step*1000)),cmd.target(pos,duration));
            assertEquals(UNKNOWN,Command.parse("pause and "+Integer.toHexString(r.nextInt())).kind);
        }
    }

    @Test public void continuousAudioCannotAccumulateOrBecomeAnIsolatedWord() {
        Segmenter segmenter=new Segmenter();
        short[] block=new short[WakePhrase.HOP];
        for(int i=0;i<100;i++) assertNull(segmenter.accept(block));
        Arrays.fill(block,(short)8000);
        for(int i=0;i<30000;i++) assertNull(segmenter.accept(block));
        Arrays.fill(block,(short)0);
        for(int i=0;i<100;i++) assertNull(segmenter.accept(block));
        for(int i=0;i<20;i++) {
            Arrays.fill(block,(short)1000);
            assertNull(segmenter.accept(block));
        }
        Arrays.fill(block,(short)0);
        for(int i=0;i<7;i++) assertNull(segmenter.accept(block));
        assertEquals(20,segmenter.accept(block).length);
    }

    @Test public void constantSoundAtStartupDoesNotPermanentlyBlockTheNextPhrase() {
        Segmenter segmenter=new Segmenter(true);
        short[] noise=new short[WakePhrase.HOP],speech=new short[WakePhrase.HOP];
        Arrays.fill(noise,(short)340);
        Arrays.fill(speech,(short)2400);
        for(int i=0;i<220;i++) assertNull(segmenter.accept(noise));
        for(int i=0;i<10;i++) assertNull(segmenter.accept(speech));
        for(int i=0;i<8;i++) assertNull(segmenter.accept(noise));
        for(int i=0;i<22;i++) assertNull(segmenter.accept(speech));
        for(int i=0;i<14;i++) assertNull(segmenter.accept(noise));
        assertEquals(40,segmenter.accept(noise).length);
    }

    @Test public void profileRoundtripAndCorruption() throws Exception {
        float[][][] phrases=new float[3][31][WakePhrase.DIM];
        for(float[][] p:phrases)for(float[] f:p)f[0]=1;
        ByteArrayOutputStream store=new ByteArrayOutputStream();
        WakePhrase.write(new DataOutputStream(store),phrases);
        byte[] data=store.toByteArray();
        float[][][] restored=WakePhrase.read(new DataInputStream(new ByteArrayInputStream(data)));
        assertTrue(WakePhrase.matches(restored,phrases[0]));
        assertFalse(WakePhrase.matches(restored,new float[31][WakePhrase.DIM]));
        assertFalse(WakePhrase.matches(null,phrases[0]));
        assertFalse(WakePhrase.matches(restored,new float[87][WakePhrase.DIM]));
        for(int i:new int[]{0,4,8}){
            byte[] invalid=data.clone();
            Arrays.fill(invalid,i,i+4,(byte)255);
            try {
                WakePhrase.read(new DataInputStream(new ByteArrayInputStream(invalid)));
                fail("Damaged profile loaded");
            } catch(IOException expected) { /* Invalid header, allocation or non-finite coefficient. */ }
        }
    }
}
