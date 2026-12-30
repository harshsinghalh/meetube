import assert from 'node:assert/strict';
import {readFileSync} from 'node:fs';
import {open} from './bridge-host.mjs';

const peer = open();
const scenario = process.argv[2];
const data = JSON.parse(readFileSync(0,'utf8'));
for (const text of data) {
  assert.equal(peer.active,0);
  peer.event(JSON.parse(text));
}
assert.equal(peer.installed,1);
if (['schema','unlisted','platform'].includes(scenario)) {
  assert.equal(data.length,1);
  const field = {schema:'drawing', unlisted:'other', platform:'platform'}[scenario];
  assert.deepEqual(peer.validation,[['invalid_value',field]]);
  if (scenario === 'platform') assert.equal(peer.ended[0][3],true);
  else assert.equal(peer.ended[0][4],'SKYDIVE_SCHEMA');
}
const accepted = ['text','binary'].includes(scenario);
assert.equal(peer.active,accepted ? 1 : 0);
assert.equal(peer.sent.length,0);
assert.equal(peer.calls.length,0);
if (scenario === 'rejected') assert.equal(peer.ended[0][1],true);
if (scenario === 'mismatch') assert.equal(peer.ended[0][4],'SKYDIVE_MISMATCH');
console.log('PASS',scenario,'parsed='+data.length,'activations='+peer.active,'actions='+peer.calls.length);
