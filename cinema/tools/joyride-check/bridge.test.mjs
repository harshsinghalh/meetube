// Exercise the exact asset bundle and JSON boundary used by SkydiveCalls.kt.
// Synthetic frame metadata, receipts and approvals only. No network, account,
// screen, microphone, accessibility service or actual input device is used.
import {test} from 'node:test';
import assert from 'node:assert/strict';
import {readFileSync} from 'node:fs';
import {randomUUID} from 'node:crypto';
import {Script, createContext} from 'node:vm';
import {performance} from 'node:perf_hooks';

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
function open(task = '') {
  let current;
  const peer = {
    active:0, calls:[], sent:[], ended:[], alarms:new Map(),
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

const ready = (id, stamp, command) => ({
  op:'ready', command_id:String(id), input_video_capture_ntp_ms:stamp, command
});
const move = {type:'computer.move',x:{absolute:50},y:{absolute:120}};
const click = {type:'computer.click',button:'left'};
const commands = (batch_seq, ...updates) => ({type:'computer.commands', batch_seq,updates});

test('the packaged auth boundary exposes only denial categories', () => {
  for (const [code, flags] of [
    ['unsupported_platform',[true,false,false,true]],
    ['access_denied',[true,true,false,false]],
    ['usage_limit_reached',[true,false,true,false]],
    ['invalid_session',[true,false,false,false]]
  ]) {
    const peer = open();
    peer.event({type:'error', error:{code, message:'private fixture text'}});
    peer.start();
    assert.deepEqual(peer.ended,[flags]);
    assert.equal(peer.active,0);
    assert.equal(peer.alarms.size,0);
    assert.deepEqual(peer.calls,[]);
    assert.deepEqual(peer.sent,[]);
  }
});

test('typed startup waits for the matching receipt and never retries on stale responses', () => {
  for (const result of ['ok','expired','other']) {
    const peer = open('Open player');
    peer.start();
    assert.equal(peer.active,0);
    assert.equal(peer.sent.length,1);
    assert.equal(peer.sent[0].text,'Open player');
    if (result === 'expired') peer.timeout([...peer.alarms.keys()][0]);
    else peer.acknowledge({...peer.sent[0], submission_id:result === 'ok' ? peer.sent[0].submission_id : 'old'});
    assert.equal(peer.active,result === 'ok' ? 1 : 0);
    if (result !== 'ok') {
      peer.acknowledge(peer.sent[0]);
      assert.equal(peer.active,0);
      assert.deepEqual(peer.ended,[[true,false,false,false]]);
    }
    assert.equal(peer.sent.length,1);
    assert.equal(peer.alarms.size,0);
  }
});

test('an interrupt or withheld Android permission while aiming cancels the pending tap', () => {
  for (const interrupt of [true,false]) {
    const peer = open();
    peer.start();
    peer.frame(1);
    peer.event(commands(1, ready(1,1,move), ready(2,1,click)));
    assert.equal(peer.calls.length,1);
    if (interrupt) peer.interrupt();
    peer.reply(peer.calls[0].id, interrupt);
    assert.equal(peer.calls.length,1);
    assert.equal(peer.sent.length,2);
    assert.equal(peer.sent[1].results[0].code,'stale_context');
    assert.deepEqual(peer.ended,[]);
  }
});

test('an unresolved or declined safety decision never emits a device action', () => {
  for (const denied of [true,false]) {
    const peer = open();
    peer.start();
    peer.frame(1);
    peer.event({type:'computer.safety.started',check_id:'fixture'});
    if (denied) peer.event({type:'computer.safety.finished',check_id:'fixture',outcome:'denied'});
    else peer.event(commands(1,ready(1,1,move)));
    // The Android worker can still have frame and reply notifications queued.
    peer.frame(2);
    peer.event(commands(2,ready(2,2,move)));
    assert.deepEqual(peer.calls,[]);
    assert.deepEqual(peer.ended,[[true,false,false,false]]);
  }
});

function profile(n) {
  const peer = open();
  peer.start();
  assert.equal(peer.active,1);
  const times = [];
  const began = performance.now();
  for (let i = 1; i <= n; i++) {
    const before = performance.now();
    // Alternate portrait and landscape on each iteration. A command for the
    // previous window must never be queued even though its timestamp is recent.
    peer.frame(i,i);
    peer.event(commands(2*i-1, ready('old'+i,i-1,move)));
    peer.event(commands(2*i, ready('move'+i,i,move), ready('tap'+i,i,click)));
    for (const method of ['skydive_cursor','click']) {
      assert.equal(peer.calls.length,1);
      const call = peer.calls.pop();
      assert.equal(call.method,method);
      assert.equal(call.params.input_window,i);
      peer.reply(call.id,true);
    }
    assert.equal(peer.sent.length,3);
    assert.equal(peer.sent[0].results[0].code,'stale_context');
    for (const event of peer.sent) {
      assert.equal(event.type,'computer.command.results');
      if (event !== peer.sent[0]) assert.equal(event.results[0].status,'succeeded');
      peer.acknowledge(event);
    }
    peer.sent.length = 0;
    times.push(performance.now() - before);
  }
  const elapsed = performance.now() - began;
  assert.equal(peer.alarms.size,0);
  assert.deepEqual(peer.ended,[]);
  peer.event({type:'closed',reason:'server_closed'});
  assert.deepEqual(peer.ended,[[false,false,false,false]]);
  times.sort((a,b) => a-b);
  return {cycles:n, elapsedMs:+elapsed.toFixed(3), ...Object.fromEntries([50,95,99,100].map(p =>
    ['p'+p+'Ms', +times[Math.ceil(n * p/100)-1].toFixed(4)]))};
}

test('offline JS bridge measures 12,000 rotation cycles and denies stale input', t => {
  profile(500);
  t.diagnostic('Node '+process.version+' host CPU, synthetic metadata, no codecs or device. '+JSON.stringify(profile(12000)));
});
