package com.newtube.mobile.ui.hable;

import java.io.File;
import java.io.InterruptedIOException;
import java.nio.file.Files;

/** Explicit online developer check. No model, microphone data or account is supplied by the user. */
public final class PackRoundTrip {
    public static void main(String[] args) throws Exception {
        File root=Files.createTempDirectory("habble-packs").toFile();
        try {
            for (int lang:new int[]{SpeechPacks.EN,SpeechPacks.HI}) {
                File target=SpeechPacks.slot(root,lang,0);
                if(!target.mkdir())throw new AssertionError();
                var model=SpeechPacks.asset(lang);
                int[] interrupted={0};
                try {
                    model.fetch(target,n->{
                        if((interrupted[0]+=n)>524288)throw new InterruptedIOException();
                    });
                    throw new AssertionError("Failed to stop");
                } catch(InterruptedIOException expected) {
                    File part=new File(target,model.name+".gz.part");
                    if(part.length()<=0 || SpeechPacks.ready(root,lang))throw new AssertionError("Partial");
                }
                long[] bytes={0};
                model.fetch(target,n->bytes[0]+=n);
                SpeechPacks.VAD.fetch(target,n->bytes[0]+=n);
                if(bytes[0]!=model.compressed+SpeechPacks.VAD.compressed)throw new AssertionError("Length");
                SpeechPacks.smokeTest(target,lang);
                SpeechPacks.select(root,lang,0);
                if(!SpeechPacks.ready(root,lang))throw new AssertionError("Selection");
                System.out.println("Verified "+SpeechPacks.code(lang)+" including interrupt, retry and native load");
            }
            if(!SpeechPacks.ready(root,SpeechPacks.BOTH))throw new AssertionError();
        } finally {
            for(int lang:new int[]{SpeechPacks.EN,SpeechPacks.HI}){
                File target=SpeechPacks.slot(root,lang,0);
                SpeechPacks.erase(target,lang);
                Files.deleteIfExists(target.toPath());
                Files.deleteIfExists(new File(root,SpeechPacks.code(lang)+".current").toPath());
            }
            Files.deleteIfExists(root.toPath());
        }
    }
}
