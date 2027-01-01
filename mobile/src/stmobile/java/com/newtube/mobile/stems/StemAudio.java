package com.newtube.mobile.stems;

import androidx.media3.common.C;
import androidx.media3.common.audio.BaseAudioProcessor;
import java.nio.ByteBuffer;

/** Decoded PCM only. No microphone, AudioRecord or playback capture. */
public final class StemAudio extends BaseAudioProcessor {
    private final boolean ott;
    private StemMix mixer;
    private int previous = -1;

    public StemAudio(boolean ott) { this.ott = ott; }

    @Override protected AudioFormat onConfigure(AudioFormat input) {
        return input.encoding == C.ENCODING_PCM_16BIT && input.channelCount == 2 && input.sampleRate > 0
                ? input : AudioFormat.NOT_SET;
    }

    @Override protected void onFlush() {
        mixer = inputAudioFormat.sampleRate > 0 ? new StemMix(inputAudioFormat.sampleRate) : null;
        previous = -1;
    }

    @Override protected void onReset() { mixer = null; }

    @Override public void queueInput(ByteBuffer input) {
        if (!input.hasRemaining()) return;
        ByteBuffer output = replaceOutputBuffer(input.remaining());
        int owner = ott ? StemPanel.OTT : com.newtube.mobile.ui.meetune.MeeTuneEq.isPlaying()
                ? StemPanel.TUNE : StemPanel.TUBE;
        if (owner == StemPanel.TUNE && com.newtube.mobile.ui.meetune.MeeTuneBitPerfect.requested()) {
            previous = -1;
            output.put(input).flip();
            return;
        }
        if (previous != owner && mixer != null) mixer.reset();
        previous = owner;
        if (mixer == null) output.put(input);
        else mixer.stereo(input, output, StemPanel.levels(owner));
        output.flip();
    }
}
