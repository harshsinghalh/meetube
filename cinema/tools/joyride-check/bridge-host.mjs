import {readFileSync} from 'node:fs';
import {randomUUID} from 'node:crypto';
import {Script, createContext} from 'node:vm';

function asset(name) {
  return readFileSync(new URL('../../joyride/kernel/runtime/skydive/' + name, import.meta.url), 'utf8');
}

const bundle = ['commands','android','session','peer'].map(name =>
  asset(name + '.mjs').split(/\r?\n/).filter(line => !line.startsWith('import '))
    .map(line => line.replace(/^export /, '')).join('\n')).join('\n');
const initialize = new Script('const timing = ' + asset('timing.json') + ';\n' + bundle + '\nvoid 0;');
const pump = new Script('pump()');

// Mirror Android's one-message queue. The host acknowledges every dispatch in a
// separate turn, after the JS microtask queue has drained.
export function open(task = '') {
  let current;
  const peer = {
    validation:[], installed:0, active:0, calls:[], sent:[], ended:[], alarms:new Map(),
    event: value => post('event', JSON.stringify(value)),
    frame(frame_id, input_window = 1) {
      const [width,height] = input_window % 2 ? [540,1212] : [1212,540];
      post('frame', {frame_id, input_window, width, height, input_video_capture_ntp_ms:frame_id});
    },
    start() {
      this.event({type:'session.created', session:{id:'fixture'}});
    },
    acknowledge(event) {
      this.event({type:'input.accepted', delivery:'inference_transport',
        client_event_id:event.event_id, submission_id:event.submission_id});
    },
    interrupt: () => post('interrupt'),
    reply: (id, granted) => post('reply', granted, id),
    timeout: id => { peer.alarms.delete(id); post('alarm', undefined, id); }
  };
  const context = createContext({
    randomUUID, utf8Size: str => Buffer.byteLength(str), takeMessage: () => current,
    protocolReady: () => { peer.installed++; },
    reportValidation: (kind,field) => peer.validation.push([kind,field]),
    activate: () => { peer.active++; },
    sendMessage: str => peer.sent.push(JSON.parse(str)),
    dispatch: (id, method, params) => peer.calls.push({id,method,params:JSON.parse(params)}),
    alarm: (id, delay) => peer.alarms.set(id, delay),
    cancelAlarm: id => peer.alarms.delete(id),
    endCall: (...flags) => peer.ended.push(flags)
  }, {microtaskMode:'afterEvaluate', codeGeneration:{strings:false, wasm:false}});
  function post(type,value,id) {
    current = JSON.stringify({type,value,id});
    pump.runInContext(context);
    current = undefined;
  }
  initialize.runInContext(context);
  post('start', {task, id:'fixture', ink:true});
  return peer;
}
