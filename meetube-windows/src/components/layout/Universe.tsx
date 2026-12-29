import { useEffect, useRef, useState } from 'react';

const scenes = ['Galactic Spiral','Sagittarius A*','Tidal Collision','Supernova Shock'];
const roles = ['Listening','Working','At rest','After 30 seconds'];
const key = 'hable.universe.v1';

const surfaces = ['Midnight','Sky','AMOLED'] as const;
const motions = ['Calm','Normal','Bouncy','Jelly'] as const;
type Appearance = {
  surface: typeof surfaces[number];
  motion: typeof motions[number];
  solid: boolean;
  glow: boolean;
  lens: boolean;
  scenes: number[];
  pin: number | null;
  cycle: boolean;
};

function read(): Appearance {
  const defaults: Appearance = {surface:"Midnight", motion:"Normal", solid:false, glow:true, lens:false, scenes:[0,1,2,3], pin:null, cycle:true};
  const valid = (scene: unknown): scene is number =>
    typeof scene === 'number' && Number.isInteger(scene) && scene >= 0 && scene < 4;
  try {
    const value = JSON.parse(localStorage.getItem(key) ?? 'null');
    if (!value || !Array.isArray(value.scenes) || value.scenes.length !== 4 || !value.scenes.every(valid)) return defaults;
    return {
      surface:surfaces.includes(value.surface)?value.surface:defaults.surface,
      motion:motions.includes(value.motion)?value.motion:defaults.motion,
      solid:value.solid===true, glow:value.glow!==false,
      lens:value.lens === true, scenes:value.scenes, pin:valid(value.pin) ? value.pin : null, cycle:value.cycle !== false };
  } catch { return defaults; }
}

export function useAppearance() {
  const [appearance, set] = useState(read);
  const [saved, setSaved] = useState(true);
  function update(patch: Partial<Appearance>) {
    const next = {...appearance, ...patch};
    set(next);
    try { localStorage.setItem(key, JSON.stringify(next)); setSaved(true); }
    catch { setSaved(false); }
  }
  return {appearance, update, saved};
}

type Options = ReturnType<typeof useAppearance> & {
  role: number;
  inspect: (role:number) => void;
};

export function OrbOptions({appearance, update, saved, role, inspect}: Options) {
  const pinned = appearance.pin !== null;
  return <div className="hable-options" id="hable-appearance">
    <label>Appearance
      <select value={appearance.lens ? 'lens' : 'universe'} onChange={e=>update({lens:e.target.value==='lens'})}>
        <option value="universe">Universe</option><option value="lens">Original Lens</option>
      </select>
    </label>
    {!appearance.lens && <>
      <label>Use one scene
        <input type="checkbox" checked={pinned} onChange={e=>update({pin:e.target.checked?appearance.scenes[role]:null})}/>
      </label>
      {!pinned && <label>Switch every 30 s at rest
        <input type="checkbox" checked={appearance.cycle} onChange={e=>update({cycle:e.target.checked})}/>
      </label>}
      {roles.slice(0,pinned?1:appearance.cycle?4:3).map((title,i)=>
        <label key={title}>{pinned?'Pinned scene':title}
          <select value={appearance.pin ?? appearance.scenes[i]} onFocus={()=>inspect(i)}
            onChange={e=>{
              const scene = Number(e.target.value);
              inspect(i);
              update(pinned ? {pin:scene} : {scenes:appearance.scenes.map((v,j)=>i===j?scene:v)});
            }}>
            {scenes.map((name,n)=><option key={name} value={n}>{name}</option>)}
          </select>
        </label>
      )}
    </>}
    <fieldset className="hable-surfaces">
      <legend>Glass</legend>
      {surfaces.map(surface=><button key={surface} type="button" aria-pressed={surface===appearance.surface}
        onClick={()=>update({surface})}>{surface}</button>)}
    </fieldset>
    <label>Motion
      <select value={appearance.motion} onChange={e=>update({motion:e.target.value as Appearance['motion']})}>
        {motions.map(m=><option key={m}>{m}</option>)}
      </select>
    </label>
    <label>Typing glow
      <input type="checkbox" checked={appearance.glow} onChange={e=>update({glow:e.target.checked})}/>
    </label>
    <label>Reduce transparency
      <input type="checkbox" checked={appearance.solid} onChange={e=>update({solid:e.target.checked})}/>
    </label>
    {!saved && <p role="status">Storage unavailable. Changes apply to this session.</p>}
  </div>;
}

type OrbProps = {scene:number; energy:number; fallback:React.ReactNode};

// Local speech events drive the light. No second microphone, stored audio,
// speech data, network requests or React state writes in the frame loop.
export function Universe({scene, energy, fallback}: OrbProps) {
  const ref = useRef<HTMLCanvasElement>(null);
  const signal = useRef({scene,energy});
  const redraw = useRef<(() => void) | undefined>();
  const [state, setState] = useState<'loading'|'ready'|'unavailable'>('loading');
  useEffect(()=>{
    signal.current = {scene,energy};
    redraw.current?.();
  }, [scene,energy]);

  useEffect(()=>{
    const canvas = ref.current!;
    const reduce = matchMedia('(prefers-reduced-motion: reduce)');
    let disposed = false, frame = 0, previous = 0, time = 0, level = 0, ignition = 0;
    let x = .28, y = 0, zoom = 7.6, distance = zoom, u = 0, v = 0, strength = 0;
    let dragging = false, lastX = 0, lastY = 0;
    let gl: WebGLRenderingContext | null = null;
    let draw: ReturnType<typeof import('./universeGL').renderer> | undefined;
    const weights = new Float32Array(4);
    const tilt = (n:number) => Math.max(-1.35, Math.min(1.35,n));
    const scale = (n:number) => Math.max(3.6, Math.min(10.5,n));

    function fail() {
      draw = undefined;
      cancelAnimationFrame(frame);
      if (!disposed) setState('unavailable');
    }
    function request() {
      if (!frame && draw && !document.hidden && !disposed) frame = requestAnimationFrame(tick);
    }
    function tick(now:number) {
      frame = 0;
      if (!draw || document.hidden || disposed) return;
      const dt = previous ? Math.min(.05,(now-previous)/1000) : 1/60;
      previous = now;
      const motion = !reduce.matches;
      const mix = motion ? 1-Math.exp(-3.6*dt) : 1;
      for(let i=0;i<4;i++) weights[i] += ((signal.current.scene === i ? 1 : 0)-weights[i])*mix;
      if (motion) {
        time += dt;
        ignition = Math.min(1, ignition + dt*.95);
        if (!dragging) y += dt*.036;
      } else ignition = 1;
      level += (signal.current.energy - level) * (motion ? 1-Math.exp(-14*dt) : 1);
      zoom += (distance-zoom)*(motion ? 1-Math.exp(-6.5*dt) : 1);
      strength += ((dragging?1:0)-strength)*(motion ? 1-Math.exp(-6*dt) : 1);
      try { draw(time,weights,level,x,y,zoom,u,v,strength,ignition); }
      catch { fail(); return; }
      if (motion) request();
      return true;
    }
    function resize() {
      const px = Math.max(1, Math.round(canvas.clientWidth * Math.min(3, devicePixelRatio)));
      if (canvas.width !== px) canvas.width = canvas.height = px;
      request();
    }
    function visibility() {
      cancelAnimationFrame(frame); frame = previous = 0; request();
    }
    function down(e:PointerEvent) {
      if (!e.isPrimary || e.button !== 0) return;
      canvas.setPointerCapture(e.pointerId);
      dragging = true;
      lastX = e.clientX; lastY = e.clientY;
      move(e);
    }
    function move(e:PointerEvent) {
      if (!dragging || !e.isPrimary) return;
      const rect = canvas.getBoundingClientRect();
      const span = Math.max(1,rect.width);
      u = ((e.clientX-rect.left)*2/span-1) * 1.9975;
      v = (1-(e.clientY-rect.top)*2/span) * 1.9975;
      x = tilt(x + (e.clientY-lastY)*3.5/span);
      y += (e.clientX-lastX)*3.5/span;
      lastX = e.clientX; lastY = e.clientY;
      request();
    }
    function release() { dragging = false; request(); }
    function wheel(e:WheelEvent) {
      e.preventDefault();
      distance = scale(distance + e.deltaY*.0045);
      request();
    }
    function keydown(e:KeyboardEvent) {
      switch (e.key) {
        case 'ArrowLeft': y -= .2; break;
        case 'ArrowRight': y += .2; break;
        case 'ArrowUp': x = tilt(x-.2); break;
        case 'ArrowDown': x = tilt(x+.2); break;
        case '+': case '=': distance = scale(distance-.5); break;
        case '-': distance = scale(distance+.5); break;
        case 'Home': x=.28; y=0; distance=7.6; break;
        default: return;
      }
      e.preventDefault(); request();
    }

    const events = new AbortController();
    const options = {signal:events.signal};
    const observer = new ResizeObserver(resize);
    observer.observe(canvas);
    document.addEventListener('visibilitychange',visibility,options);
    window.addEventListener('resize',resize,options);
    reduce.addEventListener('change',visibility,options);
    canvas.addEventListener('webglcontextlost',fail,options);
    canvas.addEventListener('pointerdown',down,options);
    canvas.addEventListener('pointermove',move,options);
    canvas.addEventListener('lostpointercapture',release,options);
    canvas.addEventListener('wheel',wheel,{...options,passive:false});
    canvas.closest('button')?.addEventListener('keydown',keydown,options);
    redraw.current = request;
    import('./universeGL').then(async module=>{
      if (disposed) return;
      const data = await module.loadStars();
      if (disposed) return;
      gl = canvas.getContext('webgl',{alpha:true,depth:false,antialias:false,premultipliedAlpha:true});
      if (!gl) return fail();
      resize();
      draw = module.renderer(gl,data);
      weights[signal.current.scene] = 1;
      if (tick(performance.now())) setState('ready');
    }).catch(fail);

    return ()=>{
      disposed = true;
      redraw.current = undefined;
      events.abort();
      observer.disconnect();
      cancelAnimationFrame(frame);
      gl?.getExtension('WEBGL_lose_context')?.loseContext();
    };
  }, []);

  return <span className="hable-orb" data-ready={state} data-scene={scene}>
    {state !== 'ready' && fallback}
    <canvas ref={ref} width="100" height="100" aria-hidden="true"
      aria-label={scenes[scene] + '. Drag or use arrows to rotate. Scroll or use plus and minus to zoom. Home resets.'}/>

  </span>;
}
