// Embedded host. Media and signaling stay in Android. Only frame metadata and
// validated desktop commands cross this boundary. All messages are JSON values.
const pending = new Map(), alarms = new Map();
let serial = 0, stream, session, picture;
function setTimeout(callback, ms) {
  const id = ++serial;
  alarms.set(id, callback);
  alarm(id, ms);
  return {id, unref() {}};
}
function clearTimeout(timer) {
  if (timer && alarms.delete(timer.id)) cancelAlarm(timer.id);
}
class AbortController {
  signal = {aborted:false};
  abort() {
    this.signal.aborted = true;
    this.signal.cancel?.();
  }
}
const timers = {setTimeout(ms, _, {signal}) {
  return new Promise((resolve, reject) => {
    const timer = setTimeout(resolve, ms);
    signal.cancel = () => { clearTimeout(timer); reject(Error('Cancelled')); };
  });
}};
const Buffer = {byteLength: utf8Size};
const console = {error() {}};
// The stream and command session can observe the same failure. Revoke the
// host queue once, including messages already posted before native shutdown.
let finished = false;
function finish(error) {
  if (finished) return;
  finished = true;
  session?.stop();
  for (const id of alarms.keys()) cancelAlarm(id);
  alarms.clear();
  pending.clear();
  const code = error?.code;
  if (['SKYDIVE_CLOSED','SKYDIVE_MISMATCH','SKYDIVE_AUTH','SKYDIVE_THROTTLE','SKYDIVE_TRANSPORT','SKYDIVE_SCHEMA'].includes(code)) {
    endCall(true, false, false, false, code);
    return;
  }
  endCall(Boolean(error), error?.code === 'SKYDIVE_ACCESS', error?.code === 'SKYDIVE_LIMIT',
    error?.code === 'SKYDIVE_PLATFORM');
}
function call(_, {method, params}) {
  if (finished) return Promise.resolve(false);
  if (method === 'skydive_frame') return Promise.resolve(picture);
  if (method === 'skydive_key_frame' || method === 'skydive_stop') return Promise.resolve(true);
  if (method === 'skydive_open') return Promise.resolve({
    app:'phone', stream_id:randomUUID(), cursor:true, foreground:true, live_voice:voice, ink,
  });
  const id = ++serial;
  return new Promise(resolve => {
    pending.set(id, resolve);
    dispatch(id, method, JSON.stringify(params));
  });
}
let voice, ink;
async function start(config) {
  ink = config.ink === true;
  voice = config.task === '';
  stream = await openSkydive('phone', call, undefined, {sessionId:randomUUID()}, finish);
  session = typedSession({
    voice, instruction:voice ? undefined : config.task,
    send:event => sendMessage(JSON.stringify(event)), ready:activate, close:finish,
    redirect:stream.redirect, linkChanged:() => stream.redirect({forgetPictures:true}),
    commands:stream.receive, onLabel:stream.announce,
  });
  session.answer({session:{id:config.id},transport:{type:'webrtc',sdp:'native'}});
  if (typeof protocolReady === 'function') protocolReady();
}
let installing;
async function receiveNative({type, value, id}) {
  if (finished) return;
  if (type === 'start') {
    if (installing) throw Error('Session already bound');
    installing = start(value);
    return installing;
  }
  if (type === 'event') {
    await installing;
    if (finished) return;
  }
  if (type === 'alarm') {
    const fn = alarms.get(id);
    alarms.delete(id);
    fn?.();
  } else if (type === 'reply') {
    const resolve = pending.get(id);
    pending.delete(id);
    resolve?.(value);
  } else if (type === 'frame') {
    picture = {...value, mimeType:'video/avc',data:true};
    await stream.next({video:true});
  } else if (type === 'event') {
    await session.receive(value);
  } else if (type === 'interrupt') stream?.redirect({forgetPictures:true});
}
globalThis.pump = () => { receiveNative(JSON.parse(takeMessage())).catch(finish); };
