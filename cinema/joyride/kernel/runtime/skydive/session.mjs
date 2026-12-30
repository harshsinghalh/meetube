// Typed, fresh-session subset of SkydiveTransceiver. No account, network,
// history, microphone or device access here. A session ID binds two replies
// from the same peer. It does not authenticate the signaling service.
import {randomUUID} from 'node:crypto';
import timing from './timing.json' with {type:'json'};

export const channelOptions = Object.freeze({negotiated:true, id:0});

function identifier(value, kind) {
  if (typeof value !== 'string' || !value.trim() || value.length > 256) throw Error('Invalid Skydive ' + kind + ' ID');
  return value;
}

export function offerBody({type, sdp}) {
  if (type !== 'offer' || typeof sdp !== 'string' || !sdp) throw Error('Invalid Skydive offer');
  // Local peers see this offer. For authenticated calls the kernel takes
  // only the SDP and constructs its own session.
  return {session:{type:'skydive', computer:{platform:'android'}},
    transport:{type:'webrtc', dcid:channelOptions.id, sdp}};
}

function validate(instruction) {
  if (typeof instruction !== 'string' || !instruction.trim() || instruction.length > 8192)
    throw Error('A typed Skydive instruction is required');
}

// The service can echo the entire offer. Read only structured codes, never
// copy remote prose into an error, and never infer platform from its presence.
function serviceError(event, beforeCreation) {
  const {code, type, param} = event.error ?? event.reason?.error ?? event.reason ?? event;
  const error = Error('Skydive service error');
  for (const id of [code, type, event.code, event.reason]) {
    switch (id) {
      case 'usage_limit_reached': error.code = 'SKYDIVE_LIMIT'; break;
      case 'rate_limit_exceeded': error.code = 'SKYDIVE_THROTTLE'; break;
      case 'unsupported_platform': case 'platform_not_supported':
        if (beforeCreation) error.code = 'SKYDIVE_PLATFORM';
        break;
      case 'access_denied': case 'permission_denied': case 'not_entitled': case 'forbidden':
      case 'skydive_not_enabled': case 'skydive_access_required':
        if (beforeCreation) error.code = 'SKYDIVE_ACCESS';
        break;
      case 'invalid_token': case 'unauthorized': case 'invalid_access_token': case 'authentication_error':
        if (beforeCreation) error.code = 'SKYDIVE_AUTH';
        break;
      case 'invalid_sdp': if (beforeCreation) error.code = 'SKYDIVE_TRANSPORT'; break;
    }
    if (error.code) return error;
  }
  if (beforeCreation && ['missing_required_parameter','invalid_value','invalid_parameter','unknown_parameter'].includes(code)) {
    // Do not infer account eligibility or parse provider prose. Only publish
    // known field names. No URLs, credentials, SDP or task text cross the bridge.
    const field = typeof param === 'string' ? param.replace(/^session\./,'').replace(/^computer\./,'') : '';
    const name = field.split('.')[0];
    const known = ['session','type','input','computer','platform','timing','keyboard','drawing','previews',
      'reasoning_effort','command_extensions','transport','sdp','dcid'].includes(name) ? name : 'other';
    if (typeof reportValidation === 'function') reportValidation(code, known);
    if (name === 'platform' && code === 'invalid_value') error.code = 'SKYDIVE_PLATFORM';
    else error.code = ['transport','transport.sdp','transport.type','transport.dcid'].includes(param)
      ? 'SKYDIVE_TRANSPORT' : 'SKYDIVE_SCHEMA';
  }
  return error;
}

export function typedSession({instruction, voice = false, send, ready, close, commands, redirect, linkChanged, onStage, onLabel}) {
  if (!voice) validate(instruction);
  else if (instruction !== undefined) throw Error('Voice requires an empty initial instruction');
  let id, receipt, active = false, ended = false, disconnected = false;
  // Each result has its own client event ID. Its acknowledgement
  // must never satisfy a text submission, even while steering.
  const results = new Set();
  function sendResult(body) {
    const event_id = randomUUID();
    results.add(event_id);
    // Keep every outstanding receipt up to the command session limit.
    if (results.size > 65536) throw Error('Command session limit reached');
    send({...body, event_id});
  }
  function deadline(reason = 'Skydive input handshake timed out') {
    const timer = setTimeout(() => {
      stop();
      close(Error(reason));
    }, timing.transport.skydiveHandshakeMs);
    timer.unref();
    return timer;
  }
  let timeout = deadline(), reconnect;

  // ICE may recover on this very same peer. Never renegotiate or replay
  // an instruction, especially when its delivery is still uncertain.
  function connection(state) {
    if (ended) return;
    if (state === 'connected' && disconnected) {
      clearTimeout(timeout);
      disconnected = false;
      reconnect.resolve();
      reconnect = undefined;
      linkChanged(true);
    } else if (state === 'disconnected' && active && !receipt) {
      if (disconnected) return;
      disconnected = true;
      reconnect = Promise.withResolvers();
      timeout = deadline('Skydive peer disconnected');
      linkChanged(false);
    } else if (['failed','disconnected','closed'].includes(state)) {
      stop();
      close(Error('Skydive peer ' + state));
    }
  }

  function submit(text, completion) {
    const event_id = randomUUID(), submission_id = randomUUID();
    receipt = {event_id, submission_id, completion};
    send({type:'input.text.append', source:'typed', text, event_id, submission_id});
  }
  // One outstanding submission. Never replay text after a missing receipt.
  async function append(text) {
    if (ended || !active) throw Error('No active Skydive session');
    // A follow-up taken off the kernel queue has not been sent yet. Wait
    // through the existing bounded ICE recovery, never resend after submit.
    if (reconnect) await reconnect.promise;
    if (ended || disconnected) throw Error('Skydive peer disconnected');
    if (receipt) throw Error('Skydive input already pending');
    validate(text);
    redirect();
    timeout = deadline();
    const completion = Promise.withResolvers();
    try { submit(text, completion); }
    catch {
      stop();
      close(Error('Could not send Skydive instruction'));
    }
    return completion.promise;
  }
  function answer(body) {
    const {session, transport} = body ?? {};
    if (ended || id || transport?.type !== 'webrtc' || typeof transport.sdp !== 'string' ||
        !transport.sdp.trim() || (transport.dcid !== undefined && transport.dcid !== channelOptions.id))
      throw Error('Invalid Skydive answer');
    id = identifier(session?.id, 'session');
    return {type:'answer', sdp:transport.sdp};
  }
  function stop() {
    clearTimeout(timeout);
    ended = true;
    reconnect?.resolve();
    results.clear();
    receipt?.completion?.reject(Error('Skydive ended before input receipt'));
    instruction = receipt = undefined;
  }
  function disconnect() {
    const notify = !ended && (active || receipt !== undefined);
    stop();
    // The display must still be released if the channel has already failed.
    if (notify) {
      try { send({type:'session.close', event_id:randomUUID()}); } catch {}
    }
  }
  async function receive(data) {
    if (ended) return;
    try {
      if (typeof data !== 'string' || Buffer.byteLength(data) > 65536) throw Error('Invalid Skydive event');
      let event;
      try { event = JSON.parse(data); } catch { throw Error('Invalid Skydive JSON'); }
      if (event?.type === 'error' || event?.type === 'session.error') throw serviceError(event, !active && !receipt);
      if (event?.type === 'closed' || event?.type === 'session.closed') {
        const rejection = serviceError(event, !active && !receipt);
        if (rejection.code) throw rejection;
        if (!active) throw Object.assign(Error('Unexpected Skydive closure'), {code:'SKYDIVE_CLOSED'});
        if (event.reason !== 'server_closed') throw Error('Unexpected Skydive closure');
        stop();
        close();
        return;
      }
      if (!id) throw Error('Skydive answer required');
      // Optional telemetry conveys no authority. It can precede the first
      // matching creation event, but cannot advance or extend the handshake.
      if (event?.type === 'telemetry.frame') return;
      if (event?.type === 'session.created') {
        if (active || receipt || event.session?.id !== id)
          throw Object.assign(Error('Skydive session mismatch'), {code:'SKYDIVE_MISMATCH'});
        if (voice) {
          clearTimeout(timeout);
          active = true;
          ready();
          return;
        }
        submit(instruction);
        instruction = undefined;
        return;
      }
      if (event?.type === 'input.accepted') {
        if (active && event.delivery === 'inference_transport' && event.submission_id == null &&
            results.delete(event.client_event_id)) {
          onStage?.('resultReceipt');
          return;
        }
        if (voice && active && !receipt && event.delivery === 'inference_transport') return;
        if (!receipt || event.delivery !== 'inference_transport' ||
            event.client_event_id !== receipt.event_id ||
            (event.submission_id !== undefined && event.submission_id !== receipt.submission_id)) {
          onStage?.(event.delivery !== 'inference_transport' ? 'otherDelivery'
            : results.has(event.client_event_id) ? 'resultWithSubmission'
            : receipt ? 'mismatchedReceipt' : 'unmatchedReceipt');
          throw Error('Invalid Skydive input receipt');
        }
        receipt.completion?.resolve();
        receipt = undefined;
        clearTimeout(timeout);
        if (!active) {
          active = true;
          ready();
        }
        return;
      }
      if (!active)
        throw Error('Skydive instruction not accepted');
      if (event?.type === 'computer.label.updated') {
        const label = event.label?.text ?? event.label ?? event.text;
        if (!receipt && !disconnected && typeof label === 'string' && label.trim() && label.length <= 8192)
          await onLabel?.(label, event.input_video_capture_ntp_ms);
        return;
      }
      if (event?.type === 'tool.call') {
        // Like the Mac client, declare no local tools. Only the parent Codex turn owns MCP.
        sendResult({type:'tool.result.submit', call_id:identifier(event.call_id, 'call'),
          status:'failed', output:'Tool not declared by Skydive.'});
        return;
      }
      if (!['computer.commands','computer.safety.started','computer.safety.finished'].includes(event?.type))
        throw Error('Unsupported Skydive event');
      await commands(event, (result, terminal) => {
        if (ended) return;
        if (result.status === 'skipped') onStage?.('skipped');
        sendResult({type:'computer.command.results', results:[result], held_modifiers:[]});
        if (terminal) {
          disconnect();
          close();
        }
      }, Boolean(receipt) || disconnected);
    } catch (error) {
      stop();
      throw error;
    }
  }
  return {answer, receive, stop, disconnect, append, connection};
}
