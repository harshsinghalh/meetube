// Run after restarting Cobalt to verify a new process can read the key and re-resolve.
// This is the isolated lab, so all service traffic and media remain inside Docker.
import { readFileSync } from 'node:fs';
import { createHash } from 'node:crypto';
import { setTimeout as sleep } from 'node:timers/promises';

const root = 'https://edge:8443/';
const [key] = Object.keys(JSON.parse(readFileSync('/run/secrets/client_keys')));
const call = (url, args = {}) => fetch(url, { ...args, signal: AbortSignal.timeout(10000), redirect:'error' });
const input = { url:'https://streamable.com/aurora', alwaysProxy:true, localProcessing:'disabled' };
const options = {
    method:'POST',
    headers:{ 'Accept':'application/json', 'Content-Type':'application/json', Authorization:'Api-Key '+key },
    body:JSON.stringify(input)
};

function check(result) { if (!result) throw new Error('Verification failed'); }
const latencies = [];
const count = Number(process.env.COUNT);
let stage = 'ready';
try {
    check(Number.isInteger(count) && count >= 1 && count <= 10800);
    const health = await (await call(root)).json();
    check(health.cobalt.services.join(',') === 'streamable');
    const started = performance.now();
    for (let i = 0; i < count; i++) {
        if (i !== 0) await sleep(Math.max(0, started + i * 8000 - performance.now()));
        stage = 'resolve';
        const begin = performance.now();
        const plan = await (await call(root, options)).json();
        check(plan.status === 'tunnel');
        const signed = new URL(plan.url);
        check(signed.origin === new URL(root).origin && signed.pathname === '/tunnel');
        stage = 'transfer';
        const response = await call(signed);
        const bytes = Buffer.from(await response.arrayBuffer());
        check(response.ok && createHash('sha256').update(bytes).digest('hex') === process.env.EXPECTED_SHA256);
        latencies.push(performance.now()-begin);
    }
    if (count === 10800) await sleep(Math.max(0, started + 86400000 - performance.now()));
    latencies.sort((a,b)=>a-b);
    const p = percent => Number(latencies[Math.ceil(percent*count/100)-1].toFixed(2));
    console.log(JSON.stringify({ verified_after_restart:count,elapsed_ms:Math.round(performance.now()-started),
        p50_ms:p(50),p95_ms:p(95),max_ms:p(100) }));
} catch {
    console.error('Failure during', stage, 'after', latencies.length, 'verified transfers');
    process.exitCode = 1;
}
