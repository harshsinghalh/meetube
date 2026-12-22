import type { SpatialMode } from '../types';

/** Exact 7 bands and 13 presets extracted from Android MeeTuneEq.java */
export const EQ_FREQUENCIES = [60, 150, 400, 1000, 2500, 6000, 14000] as const;
export const EQ_LABELS = ['60', '150', '400', '1k', '2.5k', '6k', '14k'] as const;

export const EQ_PRESETS: Record<string, number[]> = {
  Flat: [0, 0, 0, 0, 0, 0, 0],
  'Bass boost': [6, 4, 1, 0, 0, 0, 0],
  'Bass reducer': [-6, -4, -1, 0, 0, 0, 0],
  'Treble boost': [0, 0, 0, 0, 2, 4, 6],
  Vocal: [-2, -1, 1, 3, 3, 1, 0],
  Rock: [4, 2, -1, -1, 1, 3, 4],
  Pop: [-1, 1, 3, 3, 1, -1, -1],
  Jazz: [3, 2, 0, 1, -1, 2, 3],
  Classical: [3, 2, -1, 0, 0, 2, 3],
  Electronic: [5, 3, 0, -1, 1, 3, 4],
  'Hip hop': [5, 4, 1, -1, 0, 1, 2],
  Acoustic: [3, 1, 1, 2, 2, 2, 1],
  Loudness: [5, 2, 0, -1, 0, 2, 5],
};

class MeeTuneAudioPipeline {
  private ctx: AudioContext | null = null;
  private sources = new WeakMap<HTMLMediaElement, MediaElementAudioSourceNode>();
  private filters: BiquadFilterNode[] = [];
  private bassShelf: BiquadFilterNode | null = null;
  private panner: StereoPannerNode | null = null;
  private compressor: DynamicsCompressorNode | null = null;
  private analyser: AnalyserNode | null = null;
  private masterGain: GainNode | null = null;
  private fftData: Uint8Array<ArrayBuffer> | null = null;
  private attached = new WeakSet<HTMLMediaElement>();

  ensureContext(): AudioContext | null {
    if (typeof window === 'undefined') return null;
    if (!this.ctx) {
      const AC = window.AudioContext || (window as unknown as { webkitAudioContext: typeof AudioContext }).webkitAudioContext;
      if (!AC) return null;
      this.ctx = new AC();
      this.filters = EQ_FREQUENCIES.map((freq, idx) => {
        const f = this.ctx!.createBiquadFilter();
        f.type = idx === 0 ? 'lowshelf' : idx === EQ_FREQUENCIES.length - 1 ? 'highshelf' : 'peaking';
        f.frequency.value = freq;
        f.Q.value = idx === 0 || idx === EQ_FREQUENCIES.length - 1 ? 0.707 : 1.4;
        f.gain.value = 0;
        return f;
      });
      this.bassShelf = this.ctx.createBiquadFilter();
      this.bassShelf.type = 'lowshelf';
      this.bassShelf.frequency.value = 110;
      this.bassShelf.gain.value = 0;

      this.compressor = this.ctx.createDynamicsCompressor();
      this.compressor.threshold.value = -16;
      this.compressor.knee.value = 24;
      this.compressor.ratio.value = 4;
      this.compressor.attack.value = 0.01;
      this.compressor.release.value = 0.2;

      this.panner = this.ctx.createStereoPanner();
      this.panner.pan.value = 0;

      this.analyser = this.ctx.createAnalyser();
      this.analyser.fftSize = 256;
      this.analyser.smoothingTimeConstant = 0.78;
      this.fftData = new Uint8Array(new ArrayBuffer(this.analyser.frequencyBinCount));

      this.masterGain = this.ctx.createGain();
      this.masterGain.gain.value = 1;

      // Chain: source -> 7 EQ filters -> bassShelf -> compressor -> panner -> analyser -> master -> destination
      for (let i = 0; i < this.filters.length - 1; i++) {
        this.filters[i].connect(this.filters[i + 1]);
      }
      this.filters[this.filters.length - 1].connect(this.bassShelf);
      this.bassShelf.connect(this.compressor);
      this.compressor.connect(this.panner);
      this.panner.connect(this.analyser);
      this.analyser.connect(this.masterGain);
      this.masterGain.connect(this.ctx.destination);
    }
    if (this.ctx.state === 'suspended') {
      this.ctx.resume().catch(() => {});
    }
    return this.ctx;
  }

  attachMediaElement(el: HTMLMediaElement): void {
    if (this.attached.has(el)) return;
    const ctx = this.ensureContext();
    if (!ctx || this.filters.length === 0) return;
    try {
      let src = this.sources.get(el);
      if (!src) {
        src = ctx.createMediaElementSource(el);
        this.sources.set(el, src);
      }
      src.connect(this.filters[0]);
      this.attached.add(el);
    } catch {
      // Cross-origin or already connected elements play untouched
    }
  }

  applyBands(gains: number[]): void {
    if (!this.ctx) return;
    const now = this.ctx.currentTime;
    this.filters.forEach((f, i) => {
      const val = Math.max(-12, Math.min(12, gains[i] ?? 0));
      f.gain.setTargetAtTime(val, now, 0.03);
    });
  }

  applyBalance(balance: number): void {
    if (this.panner && this.ctx) {
      this.panner.pan.setTargetAtTime(Math.max(-1, Math.min(1, balance)), this.ctx.currentTime, 0.03);
    }
  }

  applySpatial(mode: SpatialMode): void {
    if (!this.bassShelf || !this.ctx) return;
    const now = this.ctx.currentTime;
    const bassBoost = mode === 'cinema' ? 5.5 : mode === 'strong' ? 2.5 : mode === 'wide' ? 1.5 : mode === 'light' ? 1 : 0;
    this.bassShelf.gain.setTargetAtTime(bassBoost, now, 0.05);
  }

  applyLoudnessNorm(enabled: boolean): void {
    if (!this.compressor || !this.ctx) return;
    const now = this.ctx.currentTime;
    this.compressor.threshold.setTargetAtTime(enabled ? -16 : 0, now, 0.05);
    this.compressor.ratio.setTargetAtTime(enabled ? 4 : 1, now, 0.05);
  }

  /** Returns 10 log-spaced spectrum band energies (0..1) matching Android MeeTuneEq.BANDS = 10 */
  getSpectrumBands(): number[] {
    const out = new Array(10).fill(0);
    if (!this.analyser || !this.fftData) return out;
    this.analyser.getByteFrequencyData(this.fftData);
    const len = this.fftData.length;
    for (let b = 0; b < 10; b++) {
      const start = Math.floor(Math.pow(len, b / 10));
      const end = Math.max(start + 1, Math.floor(Math.pow(len, (b + 1) / 10)));
      let sum = 0;
      for (let i = start; i < end && i < len; i++) sum += this.fftData[i];
      out[b] = Math.min(1, sum / ((end - start) * 255));
    }
    return out;
  }

  dispose(): void {
    if (this.ctx) {
      this.ctx.close().catch(() => {});
      this.ctx = null;
      this.filters = [];
      this.bassShelf = null;
      this.panner = null;
      this.compressor = null;
      this.analyser = null;
      this.masterGain = null;
      this.fftData = null;
    }
  }
}

export const audioPipeline = new MeeTuneAudioPipeline();
