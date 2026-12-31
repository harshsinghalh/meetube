// Never print an exception body, a key, or a capability URL.
import { readFileSync } from 'node:fs';
import { createHash } from 'node:crypto';
import { setTimeout as sleep } from 'node:timers/promises';

const root = 'https://edge:8443/';
const [key] = Object.keys(JSON.parse(readFileSync('/run/secrets/client_keys')));
const headers = { 'Accept': 'application/json', 'Content-Type': 'application/json' };
const url = 'https://streamable.com/aurora';
const call = (where, args = {}) => fetch(where, { ...args, signal: AbortSignal.timeout(10000), redirect:'error' });
const post = (body, auth = key) => call(root, {
    method: 'POST',
    headers: auth ? { ...headers, Authorization: 'Api-Key ' + auth } : headers,
    body: typeof body === 'string' ? body : JSON.stringify(body)
});
let step = 'health';
function check(pass) { if (!pass) throw new Error('Assertion failed'); }
async function resolve(options) {
    const response = await post({ url, alwaysProxy: true, ...options });
    const item = await response.json();
    if (item.error) console.log('Error category', item.error.code);
    check(response.ok);
    return item;
}
function tunnel(link) {
    const target = new URL(link);
    check(target.origin === new URL(root).origin && target.pathname === '/tunnel' && target.search);
    return call(target);
}
try {
    const health = await (await call(root)).json();
    check(health.cobalt.version === '11.7.1' && health.cobalt.url === root);
    check(health.cobalt.services.join(',') === 'streamable');
    step = 'route limits';
    check((await call(root + 'itunnel')).status === 404);
    check((await call(root + 'session')).status === 404);
    check((await post('x'.repeat(1025))).status === 413);
    step = 'key restrictions';
    check((await (await post({ url }, null)).json()).error.code === 'error.api.auth.key.missing');
    check((await (await post({ url }, 'wrong')).json()).error.code === 'error.api.auth.key.invalid');
    check((await post({ url, unexpected: 1 })).status === 400);
    step = 'redirect';
    const direct = await resolve({ alwaysProxy: false });
    check(direct.status === 'redirect' && direct.url === 'https://api.streamable.com/sample.mp4');
    step = 'proxy transfer';
    const plan = await resolve({});
    check(plan.status === 'tunnel');
    const result = await tunnel(plan.url);
    const bytes = Buffer.from(await result.arrayBuffer());
    check(result.ok && createHash('sha256').update(bytes).digest('hex') === process.env.EXPECTED_SHA256);
    console.log('TLS, key denial, strict schema, redirect and SHA-256 verified MP4 tunnel:', bytes.length, 'bytes');
    await sleep(1000);
    step = 'local processing';
    const local = await resolve({ localProcessing: 'forced', downloadMode: 'mute' });
    check(local.status === 'local-processing' && local.type === 'mute' && local.tunnel.length === 1);
    step = 'audio conversion';
    const audio = await resolve({ downloadMode: 'audio', audioFormat: 'mp3' });
    const sound = await tunnel(audio.url);
    const mp3 = Buffer.from(await sound.arrayBuffer());
    check(sound.ok && mp3.length > 1000 && mp3.toString('ascii',0,3) === 'ID3');
    console.log('Local processing shape and silent MP3 conversion:', mp3.length, 'bytes');
    step = 'expiry';
    await sleep(5300);
    check([401,403,404,410].includes((await tunnel(local.tunnel[0])).status));
    step = 'request limits';
    for (let n = 0; n < 5; ++n) {
        check((await post({})).status === 400);
    }
    check((await post({})).status === 429);
    console.log('Expired tunnel and rate limit verified');
} catch {
    console.error('Failure during', step);
    process.exitCode = 1;
}
