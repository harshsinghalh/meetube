package com.newtube.mobile.ui.meetune;

import static org.junit.Assert.*;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import org.junit.Test;

public class AetherModelsTest {
    @Test public void modelDownloadFailsClosedOnCorruptionOrTruncation() throws Exception {
        File file=File.createTempFile("model","test");
        byte[] sample={97,98,99};
        String digest="ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad";
        try {
            AetherModels.copyVerified(new ByteArrayInputStream(sample),file,3,digest);
            assertArrayEquals(sample, Files.readAllBytes(file.toPath()));
            for (int length:new int[]{1,2,4,5}) {
                assertThrows(IOException.class,()->AetherModels.copyVerified(
                        new ByteArrayInputStream(sample),file,length,digest));
            }
            sample[1]=42;
            assertThrows(IOException.class,()->AetherModels.copyVerified(new ByteArrayInputStream(sample),file,3,digest));
        } finally { file.delete(); }
    }
}
