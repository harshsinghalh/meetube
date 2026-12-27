import { useEffect, useRef, useState } from 'react';
import { ArrowUp, Mic, Square, X } from 'lucide-react';
import { useApp } from '../../state/appStore';
import './hable.css';

interface LocalSpeech {
  processLocally: boolean;
  lang: string;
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
  const speech = useRef<LocalSpeech | null>(null);
  const [listening, setListening] = useState(false);
  const [issue, setIssue] = useState('');
  const [text,setText] = useState('');
  const local = window as Window & { SpeechRecognition?: new () => LocalSpeech; webkitSpeechRecognition?: new () => LocalSpeech };
  const Engine = local.SpeechRecognition ?? local.webkitSpeechRecognition;
  const supportsLocal = Engine && 'processLocally' in Engine.prototype;
  function stop() {
    const active = speech.current;
    speech.current = null;
    active?.abort();
    setListening(false);
  }
  function close() {
    stop();
    if (dialog.current?.open) {
      dialog.current.close();
      trigger.current?.focus({preventScroll:true});
    }
    setText('');
    setIssue('');
  }
  function open() {
    if (app.eqOpen || app.signInOpen || dialog.current?.open || document.querySelector('dialog[open]')) return;
    dialog.current?.showModal();
    input.current?.focus();
  }
  useEffect(() => {
    function onKey(event: KeyboardEvent) {
      if (event.ctrlKey && event.shiftKey && event.code === 'KeyH' && !event.repeat) {
        event.preventDefault();
        open();
      }
    }
    window.addEventListener('keydown',onKey,true);
    window.addEventListener('blur',close);
    return () => {
      window.removeEventListener('keydown',onKey,true);
      window.removeEventListener('blur',close);
      stop();
    };
  }, [app.eqOpen, app.signInOpen]);

  function dictate() {
    if (speech.current) { stop(); return; }
    if (!supportsLocal || !Engine) return;
    setIssue('');
    try {
      const recognizer = new Engine();
      recognizer.lang = 'en-US';
      recognizer.processLocally = true;
      if (!recognizer.processLocally) throw new Error();
      recognizer.onresult = (event) => {
        if (speech.current !== recognizer || !event.results[0]?.isFinal) return;
        setText(event.results[0][0].transcript.slice(0,160));
        stop();
        input.current?.focus();
      };
      recognizer.onerror = () => {
        if (speech.current === recognizer) setIssue('Local speech unavailable. Type a command.');
      };
      recognizer.onend = () => { if (speech.current === recognizer) stop(); };
      speech.current = recognizer;
      setListening(true);
      recognizer.start();
    } catch {
      stop();
      setIssue('Local speech unavailable. Type a command.');
    }
  }
  function run(raw: string) {
    stop();
    const cmd = raw.trim().replace(/[.!?]+$/, '').replace(/^(?:hey )?hable[, ]+/i,'').toLowerCase();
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
        element.currentTime = Math.min(element.duration,Math.max(0,element.currentTime+(seek[1] === 'back' ? -seconds : seconds)));
      } else {
        const play = cmd !== 'pause';
        if (app.route === 'meetune') app.setIsPlaying(play);
        if (!play) element.pause();
        else element.play().catch(() => {
          if (!element.isConnected || element.dataset.hableMedia !== track || !element.paused) return;
          if (app.route === 'meetune') app.setIsPlaying(false);
          app.pushToast('Playback unavailable. Check the player.');
        });
      }
    }
    close();
  }
  const hints = app.route === 'watch' || app.route === 'meetune' ? ['Pause','Back ten seconds','Play'] : ['Open MeeTune','Equalizer','Settings'];
  return <>
    <button type="button" ref={trigger} className="icon-btn" aria-label="Open Hable" title="Hable (Ctrl+Shift+H)" onClick={open}><Lens /></button>
    <dialog ref={dialog} className="hable-sheet" aria-labelledby="hable-heading" onCancel={close}
      onKeyDown={e=>{
        e.stopPropagation();
        if(e.key==='Escape') { e.preventDefault(); close(); }
      }} onClick={e=>{if(e.target===dialog.current) close();}}>
      <form onSubmit={e=>{e.preventDefault();run(text);}} data-listening={listening}>
        <div className="hable-row">
          <Lens />
          <div><strong id="hable-heading">Hable</strong><p role="status">{issue || (listening ? 'Listening on device…' : 'Type a command or choose one')}</p></div>
          <button type="button" aria-label="Close Hable" onClick={close}><X size={16}/></button>
        </div>
        <div className="hable-row">
          <input ref={input} autoComplete="off" placeholder="Ask Hable" aria-label="Hable command" value={text} maxLength={160}
            onChange={e=>{stop();setText(e.target.value);setIssue('');}} />
          {supportsLocal && <button type="button" onClick={dictate} aria-label={listening ? 'Stop' : 'Dictate locally'}>
            {listening ? <Square size={14}/> : <Mic size={17}/>}</button>}
          <button type="submit" aria-label="Go" disabled={!text.trim()}><ArrowUp size={18}/></button>
        </div>
        <div className="hable-row">{hints.map(hint=><button key={hint} type="button" onClick={()=>run(hint)}>{hint}</button>)}</div>
      </form>
    </dialog>
  </>;
}
