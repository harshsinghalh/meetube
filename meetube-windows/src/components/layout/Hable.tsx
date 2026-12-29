import { useEffect, useLayoutEffect, useRef, useState } from 'react';
import { ArrowUp, Mic, SlidersHorizontal, Square, X } from 'lucide-react';
import { useApp } from '../../state/appStore';
import { OrbOptions, Universe, useAppearance } from './Universe';
import './hable.css';

interface LocalSpeech {
  processLocally: boolean;
  lang: string;
  interimResults: boolean;
  onspeechstart: () => void;
  onspeechend: () => void;
  onsoundstart: () => void;
  onsoundend: () => void;
  start(): void;
  abort(): void;
  onresult: (event: { results: {isFinal: boolean; 0: {transcript: string}}[] }) => void;
  onerror: () => void;
  onend: () => void;
}

function Lens() {
  return <span className="hable-lens" aria-hidden="true"><i/><i/><i/><i/></span>;
}

export function Hable() {
  const app = useApp();
  const track = app.route === 'watch' ? app.activeVideoId : app.route === 'meetune' ? app.nowPlaying?.videoId : null;
  // Starting another track or leaving the current route cancels the old dialog and recognition.
  return <Session key={JSON.stringify([app.route,track,app.signInOpen,app.eqOpen])} track={track} />;
}

function Session({track}: {track: string | null | undefined}) {
  const app = useApp();
  const trigger = useRef<HTMLButtonElement>(null);
  const dialog = useRef<HTMLDialogElement>(null);
  const input = useRef<HTMLInputElement>(null);
  const orb = useRef<HTMLButtonElement>(null);
  const drag = useRef({x:0,y:0,moved:false});
  const [expanded,setExpanded] = useState(false);
  const [glow,setGlow] = useState(false);
  const settle = useRef<number>();
  const speech = useRef<LocalSpeech | null>(null);
  const [listening, setListening] = useState(false);
  const [active,setActive] = useState(false);
  const [working,setWorking] = useState(false);
  const [feedback,setFeedback] = useState('');
  const [energy,setEnergy] = useState(0);
  const [editing,setEditing] = useState(false);
  const [preview,inspect] = useState<number | null>(null);
  const [alternate,setAlternate] = useState(false);
  const [activity,setActivity] = useState(0);
  const options = useAppearance();
  const {appearance} = options;
  const action = useRef(0);
  const dismiss = useRef<number>();
  const resting = active && !editing && !listening && !working && !appearance.lens &&
    appearance.pin === null && appearance.cycle;
  useEffect(()=>{
    setAlternate(false);
    if (!resting) return;
    const id = window.setInterval(()=>setAlternate(value=>!value),30000);
    return ()=>clearInterval(id);
  },[resting,activity]);
  function interact() {
    if (resting) setActivity(n=>n+1);
    if (dismiss.current !== undefined) {
      clearTimeout(dismiss.current); dismiss.current = undefined;
      setWorking(false);
    }
  }
  const role = editing && preview !== null ? preview : working ? 1 : listening ? 0 : alternate ? 3 : 2;
  function clearGlow() {
    clearTimeout(settle.current);
    setGlow(false);
  }
  useLayoutEffect(()=>{
    if (!active) return;
    (expanded ? input : orb).current?.focus({preventScroll:true});
  },[active, expanded]);
  const [issue, setIssue] = useState('');
  const [text,setText] = useState('');
  const local = window as Window & { SpeechRecognition?: new () => LocalSpeech; webkitSpeechRecognition?: new () => LocalSpeech };
  const Engine = local.SpeechRecognition ?? local.webkitSpeechRecognition;
  const supportsLocal = Engine && 'processLocally' in Engine.prototype;
  function stop() {
    const active = speech.current;
    speech.current = null;
    try { active?.abort(); } catch { /* Recognizer already ended. */ }
    clearTimeout(dismiss.current);
    dismiss.current = undefined;
    action.current++;
    setListening(false);
    setWorking(false);
    setFeedback('');
    setEnergy(0);
  }
  function close() {
    stop();
    if (dialog.current?.open) {
      dialog.current.close();
      trigger.current?.focus({preventScroll:true});
    }
    clearGlow();
    setExpanded(false);
    setActive(false);
    setEditing(false);
    inspect(null);
    setText('');
    setIssue('');
  }
  function open() {
    if (app.eqOpen || app.signInOpen || dialog.current?.open || document.querySelector('dialog[open]')) return;
    dialog.current?.showModal();
    setActive(true);
  }
  useEffect(() => {
    function onKey(event: KeyboardEvent) {
      if (event.ctrlKey && event.shiftKey && event.code === 'KeyH' && !event.repeat) {
        event.preventDefault();
        open();
      }
    }
    function background() { if (document.hidden) close(); }
    document.addEventListener('visibilitychange',background);
    window.addEventListener('keydown',onKey,true);
    window.addEventListener('blur',close);
    return () => {
      document.removeEventListener('visibilitychange',background);
      window.removeEventListener('keydown',onKey,true);
      window.removeEventListener('blur',close);
      clearTimeout(settle.current);
      stop();
    };
  }, [app.eqOpen, app.signInOpen]);

  function dictate() {
    if (speech.current) { stop(); return; }
    if (!supportsLocal || !Engine || !dialog.current?.open) return;
    stop();
    setEditing(false);
    setIssue('');
    try {
      const recognizer = new Engine();
      recognizer.lang = 'en-US';
      recognizer.processLocally = true;
      if (!recognizer.processLocally) throw new Error();
      // Web Speech exposes events, not PCM. Never acquire a parallel stream.
      recognizer.interimResults = true;
      const pulse = (value:number) => {
        if (speech.current === recognizer) setEnergy(value);
      };
      recognizer.onsoundstart = ()=>pulse(.32);
      recognizer.onspeechstart = ()=>pulse(.9);
      recognizer.onsoundend = ()=>pulse(.12);
      recognizer.onspeechend = ()=>{
        if (speech.current === recognizer) { setWorking(true); setEnergy(.2); }
      };
      recognizer.onresult = (event) => {
        if (speech.current !== recognizer) return;
        if (!event.results[0]?.isFinal) { pulse(.65); return; }
        const transcript = event.results[0][0].transcript;
        if (transcript.length > 160) setIssue('Try a shorter command. The limit is 160 characters.');
        else setText(transcript);
        stop();
        input.current?.focus();
      };
      recognizer.onerror = () => {
        if (speech.current === recognizer) {
          stop();
          setIssue('Local speech unavailable. Type a command.');
        }
      };
      recognizer.onend = () => { if (speech.current === recognizer) stop(); };
      speech.current = recognizer;
      setListening(true);
      setEnergy(.1);
      recognizer.start();
    } catch {
      stop();
      setIssue('Local speech unavailable. Type a command.');
    }
  }
  async function run(raw: string) {
    if (!dialog.current?.open || !expanded || !raw.trim() || raw.length > 160 || listening) return;
    stop();
    setEditing(false);
    setIssue('');
    const id = action.current;
    const cmd = raw.trim().replace(/[.!?]+$/, '').replace(/^(?:hey )?habb?le[, ]+/i,'').toLowerCase();
    if (cmd === 'cancel') return close();
    if (/^(?:open )?(home|meetune|settings|downloads|playlists)$/.test(cmd)) {
      app.navigate(cmd.replace(/^open /,'') as 'home'|'meetune'|'settings'|'downloads'|'playlists');
    } else if (cmd.startsWith('search for ') && cmd.slice(11).trim()) {
      app.navigate('search',{query: cmd.slice(11).trim()});
    } else if (cmd === 'equalizer' || cmd === 'open equalizer') {
      app.setEqOpen(true);
    } else if ((cmd === 'next' || cmd === 'previous') && app.route === 'meetune' && track) {
      if (cmd === 'next') app.playNext(); else app.playPrev();
    } else {
      const element = document.querySelector<HTMLMediaElement>('main [data-hable-media]');
      const seek = /^(?:go |skip )?(back|ahead|forward) (ten|\d{1,3}) seconds?$/.exec(cmd);
      if (!seek && !['play','pause','resume'].includes(cmd)) return setIssue('Try “pause”, “back ten seconds” or “open settings”.');
      if (!track || element?.dataset.hableMedia !== track) return setIssue('Open a video or MeeTune track first.');
      if (seek) {
        const seconds = seek[2] === 'ten' ? 10 : Number(seek[2]);
        if (!Number.isFinite(element.duration) || !seconds || seconds > 600) return setIssue('Cannot seek that far.');
        try {
          element.currentTime = Math.min(element.duration,Math.max(0,element.currentTime+(seek[1] === 'back' ? -seconds : seconds)));
        } catch { setIssue('Seeking unavailable. Check the player.'); return; }
      } else {
        const play = cmd !== 'pause';
        if (app.route === 'meetune') app.setIsPlaying(play);
        if (!play) element.pause();
        else {
          setWorking(true);
          setFeedback('Starting playback…');
          try { await element.play(); }
          catch {
            if (action.current !== id) return;
            setWorking(false);
            if (!element.isConnected || element.dataset.hableMedia !== track || !element.paused) return;
            if (app.route === 'meetune') app.setIsPlaying(false);
            app.pushToast('Playback unavailable. Check the player.');
            return;
          }
        }
      }
      // Dispatch immediately. Keep a brief, interruptible visual acknowledgement
      // on media controls. Never delay playback or route changes for animation.
      if (action.current !== id) return;
      setWorking(true);
      setFeedback(seek ? 'Position updated' : cmd === 'pause' ? 'Paused' : 'Playing');
      setText('');
      dismiss.current = window.setTimeout(close, 650);
      return;
    }
    close();
  }
  const hints = app.route === 'watch' || app.route === 'meetune' ? ['Pause','Back ten seconds','Play'] : ['Open MeeTune','Equalizer','Settings'];
  const status = issue || (working ? listening ? 'Processing speech…' : feedback :
    listening ? 'Listening on device…' : '');
  function toggle() {
    stop();
    clearGlow();
    setIssue('');
    setEditing(false);
    inspect(null);
    setExpanded(!expanded);
  }
  function type(value: string) {
    stop();
    setEditing(false);
    setIssue('');
    setText(value);
    clearTimeout(settle.current);
    setGlow(Boolean(value));
    if (value) settle.current = window.setTimeout(()=>setGlow(false),900);
  }
  return <>
    <button type="button" ref={trigger} className="icon-btn" aria-label="Open Hable" title="Hable (Ctrl+Shift+H)" onClick={open}><Lens /></button>
    <dialog ref={dialog} className="hable-sheet" aria-label="Hable" onCancel={close} onPointerDown={interact} onWheel={interact}
      data-surface={appearance.surface} data-solid={appearance.solid} data-motion={appearance.motion}
      onKeyDown={e=>{
        interact();
        e.stopPropagation();
        if (e.key==='Escape' && !e.nativeEvent.isComposing) { e.preventDefault(); close(); }
      }} onClick={e=>{if(e.target===dialog.current) close();}}>
      <form onSubmit={e=>{e.preventDefault();run(text);}} data-listening={listening}>
        <button type="button" className="hable-trigger" ref={orb} aria-expanded={expanded}
          aria-label={expanded?'Hide command bar':'Show command bar'} aria-controls={expanded?'hable-bar':undefined}
          title="Toggle the command bar. Press Esc to close Hable."
          aria-description="Drag or use arrow keys to rotate. Scroll or press plus and minus to zoom. Press Home to reset."
          onPointerDown={e=>{if(e.isPrimary)drag.current={x:e.clientX,y:e.clientY,moved:false};}}
          onPointerMove={e=>{
            const d=drag.current;
            if(e.isPrimary && e.buttons===1 && Math.hypot(e.clientX-d.x,e.clientY-d.y)>6) d.moved=true;
          }}
          onClick={e=>{if(e.detail===0 || !drag.current.moved)toggle();}}
          onKeyDown={e=>{
            if(!expanded && !e.ctrlKey && !e.altKey && !e.metaKey && !e.nativeEvent.isComposing &&
              e.key.length===1 && ![' ','+','-','='].includes(e.key)) {
              e.preventDefault();
              setExpanded(true);
              type(text+e.key);
            }
          }}>
          {active && !appearance.lens ?
            <Universe scene={appearance.pin ?? appearance.scenes[role]} energy={energy} fallback={<Lens/>}/> : <Lens/>}
        </button>
        {expanded && <div className="hable-composer" id="hable-bar">
          {editing && <section className="hable-panel" aria-label="Hable controls">
            <div className="hable-head">
              <strong>Orb settings</strong>
              <button type="button" aria-label="Done" onClick={()=>{setEditing(false);input.current?.focus();}}><X size={17}/></button>
            </div>
            <div className="hable-hints">{hints.map(hint=><button key={hint} type="button" onClick={()=>run(hint)}>{hint}</button>)}</div>
            <OrbOptions {...options} role={role} inspect={inspect}/>
          </section>}
          {status && <p role="status" className="hable-status">{status}</p>}
          <div className="hable-bar" data-glow={glow && appearance.glow}>
            <button type="button" aria-label="Orb settings" aria-expanded={editing} aria-controls={editing?'hable-appearance':undefined}
              onClick={()=>{stop();clearGlow();setIssue('');inspect(null);setEditing(!editing);}}><SlidersHorizontal size={18}/></button>
            <input ref={input} spellCheck={false} autoComplete="off" placeholder="Ask Hable" aria-label="Hable command"
              value={text} maxLength={160} onChange={e=>type(e.target.value)}
              onPaste={e=>{
                const target=e.currentTarget;
                if(text.length+e.clipboardData.getData('text').length-(target.selectionEnd??0)+(target.selectionStart??0)>160){
                  e.preventDefault();
                  setIssue('Try a shorter command. The limit is 160 characters.');
                }
              }}/>
            {supportsLocal && (listening || !text.trim()) && <button type="button" onClick={dictate}
              aria-label={listening ? 'Stop' : 'Dictate locally'}>
              {listening ? <Square size={15}/> : <Mic size={19}/>}</button>}
            {text.trim() && !listening && <button type="submit" aria-label="Go"><ArrowUp size={20}/></button>}
            <button type="button" aria-label="Close Hable" onClick={close}><X size={17}/></button>
          </div>
        </div>}
      </form>
    </dialog>
  </>;
}
