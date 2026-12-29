// Run after npm run build with Playwright and Chromium available locally.
const assert = require('node:assert/strict');
const http = require('node:http');
const path = require('node:path');
const fs = require('node:fs');
const {chromium} = require('playwright');

const dist = path.resolve(__dirname,'../dist');
const assets = new Map([['/',path.join(dist,'index.html')]]);
for (const name of fs.readdirSync(path.join(dist,'assets'))) assets.set('/assets/'+name,path.join(dist,'assets',name));
// A generated, mono 8-bit PCM silence fixture exercises the real media element.
const bytes = 60 * 8000;
const wav = Buffer.alloc(44 + bytes);
wav.write('RIFF'); wav.writeUInt32LE(bytes+36,4); wav.write('WAVEfmt ',8);
wav.writeUInt32LE(16,16); wav.writeUInt16LE(1,20); wav.writeUInt16LE(1,22);
wav.writeUInt32LE(8000,24); wav.writeUInt32LE(8000,28);
wav.writeUInt16LE(1,32); wav.writeUInt16LE(8,34); wav.write('data',36);
wav.writeUInt32LE(bytes,40); wav.fill(128,44);
const server = http.createServer((req,res)=>{
  if (req.url.startsWith('/stream/silence')) {
    const range = /^bytes=(\d+)-(\d*)$/.exec(req.headers.range || '');
    const from = Number(range?.[1] ?? 0);
    const to = range?.[2] ? Math.min(Number(range[2]),wav.length-1) : wav.length-1;
    res.writeHead(range?206:200, {'Content-Type':'audio/wav','Content-Length':to-from+1,
      'Accept-Ranges':'bytes', ...range && {'Content-Range':'bytes '+from+'-'+to+'/'+wav.length}});
    return res.end(wav.subarray(from,to+1));
  }
  if (req.url === '/cover.svg') {
    res.writeHead(200,{'Content-Type':'image/svg+xml'});
    return res.end('<svg xmlns="http://www.w3.org/2000/svg" width="8" height="8"><rect width="8" height="8" fill="navy"/></svg>');
  }
  if (req.url.startsWith('/api/')) {
    res.writeHead(200, {'Content-Type':'application/json'});
    if (req.url.startsWith('/api/music?')) return res.end(JSON.stringify([{
      videoId:'silence', title:'Silent fixture', author:'Local test', channelId:'test',
      thumbnailUrl:'/cover.svg',durationSec:60,
    }]));
    if (req.url.startsWith('/api/lyrics?')) return res.end('null');
    return res.end(req.url==='/api/settings'?'{"homeEffect":"none"}':'[]');
  }
  if (!assets.has(req.url)) return res.writeHead(404).end();
  const type = req.url.endsWith('.js')?'text/javascript':req.url.endsWith('.css')?'text/css':'text/html';
  res.writeHead(200, {'Content-Type':type});
  fs.createReadStream(assets.get(req.url)).pipe(res);
});

async function test() {
  await new Promise(resolve=>server.listen(0,'127.0.0.1',resolve));
  const url = 'http://127.0.0.1:'+server.address().port;
  const browser = await chromium.launch({timeout:120000,executablePath:process.env.CHROMIUM, args:['--disable-gpu-compositing','--enable-unsafe-swiftshader','--use-angle=swiftshader']});
  try {
    const p = await browser.newPage({deviceScaleFactor:1.25,viewport:{width:1024,height:768}, reducedMotion:'reduce'});
    p.setDefaultTimeout(60000);
    const errors = [];
    p.on('pageerror',e=>errors.push(String(e)));
    p.on('console',m=>{if (m.type()==='error') console.log(m.text());});
    await p.route('**/*',r=>{
      const target = r.request().url();
      if (target.startsWith(url+'/')) return r.continue();
      if (target.startsWith('https://fonts.googleapis.com/')) return r.fulfill({contentType:'text/css',body:''});
      errors.push('Unexpected request '+target);
      return r.abort();
    });
    await p.addInitScript(()=>{
      window.__MEETUBE_API_BASE__ = location.origin;
      window.timers = new Map();
      window.nextTimer = 0;
      const original = window.setInterval;
      const cancel = window.clearInterval;
      window.setInterval = (fn,ms,...args)=>{
        // Only advance the inactivity clock at explicit checkpoints. A slow
        // software-rendered screenshot must not also fire the real timer.
        if (ms!==30000) return original(fn,ms,...args);
        const id = -1 - window.nextTimer++;
        window.timers.set(id,()=>fn(...args));
        return id;
      };
      window.clearInterval = id=>{if(!window.timers.delete(id))cancel(id);};
      window.extraMic = 0;
      navigator.mediaDevices.getUserMedia = async ()=>{window.extraMic++;throw Error('Unexpected microphone');};
      window.SpeechRecognition = class {
        get processLocally(){return this.local;}
        set processLocally(value){this.local=value;}
        start(){
          if(!this.local || window.mic) throw Error('Unsafe microphone');
          window.mic=this;
        }
        abort(){window.mic=null;}
      };
    });
    await p.goto(url);
    const button = name=>p.getByRole('button',{name,exact:true});
    const settings = button('Orb settings');
    const show = button('Show command bar');
    const hide = button('Hide command bar');
    const input = p.getByLabel('Hable command');
    const bar = p.locator('.hable-bar');
    const select = name=>p.getByRole('combobox',{name,exact:true});
    const ready = p.locator('.hable-orb[data-ready=ready]');
    const scene = n=>p.locator('.hable-orb[data-scene="'+n+'"]').waitFor({timeout:5000});
    const snap = async name=>{
      if (process.env.HABLE_CAPTURES) await p.locator('.hable-sheet').screenshot({path:path.join(process.env.HABLE_CAPTURES,name+'.png')});
    };
    await button('Open Hable').click();
    await ready.waitFor();
    await scene(2);
    await snap('rest');
    assert.equal(await p.evaluate(()=>window.timers.size),1);
    const idle = ()=>p.evaluate(()=>{for(const tick of window.timers.values())tick();});
    await idle(); await scene(3);
    await idle(); await scene(2);
    assert.equal(await input.count(),0);
    assert.equal(await p.locator('dialog[open] button').count(),1);
    await show.press('ArrowLeft');
    await show.press('+');
    const pos=await show.boundingBox();
    await p.mouse.move(pos.x+pos.width/2,pos.y+pos.height/2);
    await p.mouse.down();
    await p.mouse.move(pos.x+pos.width*.8,pos.y+pos.height*.75,{steps:4});
    await p.mouse.up();
    assert.equal(await input.count(),0,'Dragging must not open a command');
    await show.click();
    assert.equal(await input.evaluate(el=>document.activeElement===el),true);
    assert.equal(await bar.evaluate(el=>getComputedStyle(el).animationName),'none');
    assert.equal(await button('Go').count(),0);
    await snap('empty');
    await input.fill('Search for electronic music');
    assert.equal(await bar.getAttribute('data-glow'),'true');
    assert.equal(await input.evaluate(el=>getComputedStyle(el).backgroundClip),'text');
    await snap('typing');
    await p.locator('.hable-bar[data-glow=false]').waitFor();
    await hide.click();
    assert.equal(await input.count(),0);
    await show.press('Enter');
    assert.equal(await input.inputValue(),'Search for electronic music');
    await input.fill('');
    console.log('PASS quiet opening, drag vs tap, keyboard, glow, reduced motion and draft');
    await button('Dictate locally').click(); await scene(0);
    await p.evaluate(()=>window.mic.onspeechstart());
    await snap('listening');
    assert.equal(await p.evaluate(()=>window.timers.size),0);
    await p.evaluate(()=>window.mic.onspeechend()); await scene(1);
    await p.evaluate(()=>window.mic.onresult({results:[{isFinal:true,0:{transcript:'Hey Habble, open settings'}}]}));
    await scene(2);
    assert.equal(await p.getByLabel('Hable command').inputValue(),'Hey Habble, open settings');
    assert.equal(await p.evaluate(()=>window.mic),null);
    console.log('PASS local speech event routing, 30-second timer callbacks, review before execution');
    await p.getByLabel('Hable command').fill('');
    await settings.click();
    await snap('settings');
    await select('Listening').selectOption('1');
    await scene(1);
    await button('Sky').click(); await snap('sky');
    await button('AMOLED').click(); await snap('amoled');
    await p.getByLabel('Reduce transparency').check();
    await p.getByLabel('Typing glow').uncheck();
    await select('Motion').selectOption('Calm');
    await p.getByLabel('Use one scene').check();
    await select('Pinned scene').selectOption('3'); await scene(3);
    await p.reload();
    await button('Open Hable').waitFor();
    await p.keyboard.press('Control+Shift+H');
    await ready.waitFor(); await scene(3);
    await show.press('p');
    assert.equal(await input.inputValue(),'p');
    assert.equal(await bar.getAttribute('data-glow'),'false');
    assert.equal(await bar.evaluate(el=>getComputedStyle(el).backdropFilter),'none');
    assert.equal(await p.locator('dialog[open]').getAttribute('data-surface'),'AMOLED');
    assert.equal(await p.locator('dialog[open]').getAttribute('data-motion'),'Calm');
    await input.fill('');
    await button('Dictate locally').click(); await scene(3);
    await p.evaluate(()=>window.mic.onerror()); await scene(3);
    assert.match(await p.locator('.hable-status').innerText(),/unavailable/i);
    await settings.click();
    await button('Midnight').click();
    await p.getByLabel('Reduce transparency').uncheck();
    await p.getByLabel('Typing glow').check();
    await p.getByLabel('Use one scene').uncheck();
    assert.equal(await select('Listening').inputValue(),'1');
    await p.getByLabel('Switch every 30 s at rest').uncheck();
    await select('Appearance').selectOption('lens');
    assert.equal(await p.locator('.hable-orb').count(),0);
    await select('Appearance').selectOption('universe');
    await ready.waitFor();
    for(const [width,height] of [[320,640],[480,320],[480,500],[1360,840],[820,540],[640,480]]) {
      await p.setViewportSize({width,height});
      const fits = await p.locator('dialog[open]').evaluate(d=>
        ['.hable-panel','.hable-bar','.hable-trigger'].every(selector=>{
          const el=d.querySelector(selector);
          const r=el.getBoundingClientRect();
          return el.scrollWidth<=el.clientWidth && r.top>=0 && r.bottom<=innerHeight && r.left>=0 && r.right<=innerWidth;
        }));
      assert(fits,'Dialog overflow at '+width+'×'+height);
    }
    console.log('PASS appearance persistence, lens and pin toggles, role preservation, six layouts');
    await settings.click();
    await button('Dictate locally').click(); await scene(1);
    await p.evaluate(()=>{window.stale=window.mic;window.dispatchEvent(new Event('blur'));});
    await ready.waitFor({state:'detached'});
    await p.evaluate(()=>window.stale.onresult({results:[{isFinal:true,0:{transcript:'must not apply'}}]}));
    await button('Open Hable').click(); await ready.waitFor(); await show.click();
    assert.equal(await p.getByLabel('Hable command').inputValue(),'');
    assert.equal(await p.evaluate(()=>window.extraMic),0);
    assert.equal(await p.evaluate(()=>window.timers.size),0);
    await p.emulateMedia({reducedMotion:'no-preference'});
    await hide.click(); await show.click();
    assert.equal(await bar.evaluate(el=>getComputedStyle(el).animationName),'hable-expand');
    await settings.click();
    const box=select('At rest');
    for(let i=0;i<24;i++) await box.selectOption(String(i%4));
    await scene(3);
    await p.emulateMedia({reducedMotion:'reduce'});
    await settings.click();
    await p.getByLabel('Hable command').fill('Hey Habble, open MeeTune');
    await button('Go').click();
    await p.waitForFunction(()=>document.querySelector('audio[data-hable-media="silence"]')?.duration===60);
    const audio = p.locator('audio[data-hable-media="silence"]');
    const command = async name=>{
      await p.keyboard.press('Control+Shift+H');
      await ready.waitFor(); await show.click(); await settings.click();
      await p.evaluate(()=>{
        const orb=document.querySelector('.hable-orb');
        window.working=false;
        const watch=new MutationObserver(()=>{
          if(orb.dataset.scene==='1'){window.working=true;watch.disconnect();}
        });
        watch.observe(orb,{attributes:true,attributeFilter:['data-scene']});
      });
      await p.locator('.hable-sheet').getByRole('button',{name,exact:true}).click();
      await p.locator('.hable-sheet').waitFor({state:'hidden'});
      assert(await p.evaluate(()=>window.working),'Missing working transition for '+name);
    };
    await command('Pause');
    assert(await audio.evaluate(el=>el.paused));
    await audio.evaluate(el=>{el.currentTime=20;});
    await command('Back ten seconds');
    assert(Math.abs(await audio.evaluate(el=>el.currentTime)-10)<.05);
    await command('Play');
    await p.waitForFunction(()=>{
      const el=document.querySelector('audio[data-hable-media="silence"]');
      return !el.paused && el.currentTime>10.05;
    });
    console.log('PASS MeeTune silent PCM playback, pause, seek, resume and working transitions');
    await p.keyboard.press('Control+Shift+H');
    await ready.waitFor(); await show.click();
    await p.getByLabel('Hable command').fill('Hey Habble, open settings');
    await button('Go').click();
    await p.locator('.hable-sheet').waitFor({state:'hidden'});
    await p.evaluate(()=>{
      window.SpeechRecognition = undefined;
      window.webkitSpeechRecognition = undefined;
      localStorage.setItem('hable.universe.v1','{"scenes":[9,3,1,4],"pin":1}');
    });
    await p.evaluate(()=>{HTMLCanvasElement.prototype.getContext = ()=>null;});
    await button('Open Hable').click();
    await p.locator('.hable-orb[data-ready=unavailable]').waitFor();
    await show.click();
    assert.equal(await button('Dictate locally').count(),0);
    await p.evaluate(async ()=>{
      const orb=document.querySelector('.hable-trigger');
      for(let i=0;i<200;i++) {
        orb.click();
        await Promise.resolve();
        if (!!document.querySelector('.hable-bar') !== Boolean(i%2)) throw Error('Missed bar toggle at '+i);
      }
    });
    console.log('PASS 200 consecutive command bar toggles with graphics and speech unavailable');
    await input.waitFor();
    assert.equal(await input.count(),1);
    assert.equal(await p.evaluate(()=>window.extraMic),0);
    await button('Close Hable').click();
    await button('Open Hable').click();
    await show.waitFor();
    await p.mouse.click(5,5);
    await p.locator('.hable-sheet').waitFor({state:'hidden'});
    await button('Open Hable').click();
    await show.waitFor();
    await p.keyboard.press('Escape');
    await p.locator('.hable-sheet').waitFor({state:'hidden'});
    assert.deepEqual(errors,[]);
    console.log('PASS stale recognition, no second microphone, 24 scene changes, typed navigation, GPU and speech fallback');
  } finally { await browser.close(); }
}
test().catch(e=>{ console.error(e); process.exitCode=1; }).finally(()=>server.close());
