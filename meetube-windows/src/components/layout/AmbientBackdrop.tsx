import React, { useEffect, useRef } from 'react';
import { useApp } from '../../state/appStore';

export const AmbientBackdrop: React.FC = () => {
  const { settings } = useApp();
  const canvasRef = useRef<HTMLCanvasElement | null>(null);

  useEffect(() => {
    const canvas = canvasRef.current;
    if (!canvas || settings.homeEffect === 'none') return;
    const ctx = canvas.getContext('2d');
    if (!ctx) return;

    let raf = 0;
    const resize = () => {
      canvas.width = window.innerWidth;
      canvas.height = window.innerHeight;
    };
    resize();
    window.addEventListener('resize', resize);

    const count = settings.homeEffect === 'stars' ? 46 : 28;
    const particles = Array.from({ length: count }, () => ({
      x: Math.random() * window.innerWidth,
      y: Math.random() * window.innerHeight,
      r: settings.homeEffect === 'stars' ? Math.random() * 1.6 + 0.5 : Math.random() * 3.5 + 1.5,
      vx: settings.homeEffect === 'sakura' ? Math.random() * 0.6 + 0.2 : (Math.random() - 0.5) * 0.25,
      vy: settings.homeEffect === 'stars' ? -Math.random() * 0.12 - 0.04 : Math.random() * 0.7 + 0.25,
      a: Math.random() * 0.5 + 0.2,
    }));

    const draw = () => {
      ctx.clearRect(0, 0, canvas.width, canvas.height);
      for (const p of particles) {
        p.x += p.vx;
        p.y += p.vy;
        if (p.y > canvas.height + 10) p.y = -10;
        if (p.y < -10) p.y = canvas.height + 10;
        if (p.x > canvas.width + 10) p.x = -10;
        if (p.x < -10) p.x = canvas.width + 10;

        ctx.beginPath();
        if (settings.homeEffect === 'sakura') {
          ctx.fillStyle = `rgba(255, 162, 198, ${p.a * 0.65})`;
          ctx.ellipse(p.x, p.y, p.r, p.r * 0.58, p.x * 0.02, 0, Math.PI * 2);
        } else if (settings.homeEffect === 'snow') {
          ctx.fillStyle = `rgba(255, 255, 255, ${p.a * 0.55})`;
          ctx.arc(p.x, p.y, p.r * 0.75, 0, Math.PI * 2);
        } else {
          ctx.fillStyle = settings.theme === 'dark' ? `rgba(255, 255, 255, ${p.a * 0.5})` : `rgba(120, 130, 160, ${p.a * 0.22})`;
          ctx.arc(p.x, p.y, p.r, 0, Math.PI * 2);
        }
        ctx.fill();
      }
      raf = requestAnimationFrame(draw);
    };
    raf = requestAnimationFrame(draw);
    return () => {
      cancelAnimationFrame(raf);
      window.removeEventListener('resize', resize);
    };
  }, [settings.homeEffect, settings.theme]);

  return (
    <>
      <div className="ambient-backdrop">
        <div className="ambient-orb ambient-orb-1" />
        <div className="ambient-orb ambient-orb-2" />
      </div>
      {settings.homeEffect !== 'none' && <canvas ref={canvasRef} className="ambient-particles" />}
    </>
  );
};
