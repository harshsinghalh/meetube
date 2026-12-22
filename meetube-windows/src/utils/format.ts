export function formatDuration(sec: number): string {
  if (!Number.isFinite(sec) || sec <= 0) return '0:00';
  const s = Math.floor(sec);
  const h = Math.floor(s / 3600);
  const m = Math.floor((s % 3600) / 60);
  const rem = s % 60;
  if (h > 0) return `${h}:${String(m).padStart(2, '0')}:${String(rem).padStart(2, '0')}`;
  return `${m}:${String(rem).padStart(2, '0')}`;
}

export function formatCount(n: number): string {
  if (!Number.isFinite(n)) return '0';
  if (n >= 1_000_000_000) return `${(n / 1_000_000_000).toFixed(1).replace(/\.0$/, '')}B`;
  if (n >= 1_000_000) return `${(n / 1_000_000).toFixed(1).replace(/\.0$/, '')}M`;
  if (n >= 1_000) return `${(n / 1_000).toFixed(1).replace(/\.0$/, '')}K`;
  return String(Math.floor(n));
}

export function formatBytes(bytes: number): string {
  if (!Number.isFinite(bytes) || bytes <= 0) return '0 B';
  const units = ['B', 'KB', 'MB', 'GB', 'TB'];
  const i = Math.min(Math.floor(Math.log(bytes) / Math.log(1024)), units.length - 1);
  return `${(bytes / Math.pow(1024, i)).toFixed(i === 0 ? 0 : 1)} ${units[i]}`;
}

export function categoryColor(cat: string): string {
  switch (cat) {
    case 'sponsor':
      return '#1FD67A';
    case 'selfpromo':
      return '#FFC300';
    case 'interaction':
      return '#FF2D87';
    case 'intro':
      return '#0A84FF';
    case 'outro':
      return '#8E5CFF';
    case 'preview':
      return '#40C8FF';
    case 'filler':
      return '#FF7A00';
    default:
      return '#1FD67A';
  }
}

export function categoryLabel(cat: string): string {
  switch (cat) {
    case 'sponsor':
      return 'Sponsor';
    case 'selfpromo':
      return 'Self-Promo';
    case 'interaction':
      return 'Interaction';
    case 'intro':
      return 'Intro';
    case 'outro':
      return 'Outro';
    case 'preview':
      return 'Recap/Preview';
    case 'music_offtopic':
      return 'Non-Music';
    case 'filler':
      return 'Filler';
    default:
      return cat;
  }
}

export const ACCENT_PALETTES = [
  { id: 'ember', name: 'Ember', start: '#FF453A', end: '#FF2791' },
  { id: 'sakura', name: 'Sakura', start: '#FF2D87', end: '#FF7AC6' },
  { id: 'sunset', name: 'Sunset', start: '#FF7A00', end: '#FFB340' },
  { id: 'honey', name: 'Honey', start: '#FFC300', end: '#FFE066' },
  { id: 'jade', name: 'Jade', start: '#1FD67A', end: '#7BF1A8' },
  { id: 'ocean', name: 'Ocean', start: '#0A84FF', end: '#40C8FF' },
  { id: 'amethyst', name: 'Amethyst', start: '#8E5CFF', end: '#D17BFF' },
  { id: 'pearl', name: 'Pearl', start: '#F2F2F7', end: '#C7D2FE' },
  { id: 'custom', name: 'Custom', start: '#00C2B8', end: '#59D7D1' },
] as const;

export function extractDominantColor(imgUrl: string): Promise<[number, number, number]> {
  return new Promise((resolve) => {
    const img = new Image();
    img.crossOrigin = 'anonymous';
    img.onload = () => {
      try {
        const canvas = document.createElement('canvas');
        canvas.width = 24;
        canvas.height = 24;
        const ctx = canvas.getContext('2d');
        if (!ctx) return resolve([255, 69, 58]);
        ctx.drawImage(img, 0, 0, 24, 24);
        const data = ctx.getImageData(0, 0, 24, 24).data;
        let r = 0, g = 0, b = 0, count = 0;
        for (let i = 0; i < data.length; i += 4) {
          const lum = 0.299 * data[i] + 0.587 * data[i + 1] + 0.114 * data[i + 2];
          if (lum > 30 && lum < 235) {
            r += data[i];
            g += data[i + 1];
            b += data[i + 2];
            count++;
          }
        }
        if (count === 0) return resolve([255, 69, 58]);
        resolve([Math.round(r / count), Math.round(g / count), Math.round(b / count)]);
      } catch {
        resolve([255, 69, 58]);
      }
    };
    img.onerror = () => resolve([255, 69, 58]);
    img.src = imgUrl;
  });
}
