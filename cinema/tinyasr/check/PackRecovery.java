package com.newtube.mobile.ui.hable;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import static com.newtube.mobile.ui.hable.SpeechPacks.*;

/** Exercise the two slots against the pinned, expanded models, without network or microphone. */
public final class PackRecovery {
    private static void check(boolean value) {
        if (!value) throw new AssertionError();
    }
    private static void reject(File candidate,int lang) throws Exception {
        try {
            long handle=load(candidate,lang);
            TinyAsrNative.freeModel(handle);
            throw new AssertionError("Unexpectedly loaded damaged model");
        } catch (IOException rejected) {
            check(rejected.getMessage().startsWith("Pack "));
        }
    }
    private static void exercise(Path source,File root,int lang) throws Exception {
        File working=slot(root,lang,0),next=slot(root,lang,1);
        check(working.mkdir() && next.mkdir());
        for (Asset part:new Asset[]{asset(lang),VAD}) {
            Files.copy(source.resolve(part.name),working.toPath().resolve(part.name));
        }
        smokeTest(working,lang);
        select(root,lang,0);
        check(ready(root,lang) && !previous(root,lang));
        Files.write(root.toPath().resolve(code(lang)+".new"),new byte[]{1});
        check(current(root,lang)==0);
        for (Asset part:new Asset[]{asset(lang),VAD}) {
            Path copy=next.toPath().resolve(part.name);
            Files.copy(source.resolve(part.name),copy);
            if (part!=VAD) reject(next,lang);
        }
        for (Asset part:new Asset[]{asset(lang),VAD}) {
            // Length alone must never authorize a native load.
            try (RandomAccessFile damaged=new RandomAccessFile(new File(next,part.name),"rw")) {
                long offset=damaged.length()/2;
                damaged.seek(offset);
                int original=damaged.readUnsignedByte();
                damaged.seek(offset);
                damaged.write(original^1);
                reject(next,lang);
                check(current(root,lang)==0);
                damaged.seek(offset);
                damaged.write(original);
            }
        }
        smokeTest(next,lang);
        select(root,lang,1);
        check(current(root,lang)==1 && previous(root,lang));
        smokeTest(working,lang);
        select(root,lang,0);
        check(current(root,lang)==0);
        erase(next,lang);
        check(ready(root,lang) && !previous(root,lang));
        select(root,lang,-1);
        erase(working,lang);
        check(!leftovers(root,lang) && !ready(root,lang));
        System.out.println("PASS "+code(lang)+" missing VAD, stale staging file, same-length model and VAD corruption, activation, rollback and removal");
    }
    public static void main(String[] args) throws Exception {
        Path temp=Files.createTempDirectory("habble-recovery-");
        try {
            for (int lang:new int[]{EN,HI}) exercise(Path.of(args[0]),temp.toFile(),lang);
        } finally {
            try (var files=Files.walk(temp)) {
                for (Path p:files.sorted(Comparator.reverseOrder()).toList()) Files.delete(p);
            }
        }
    }
}
