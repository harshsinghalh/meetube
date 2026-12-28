// Run with Playwright and Chromium. The browser is offline. Its microphone is synthetic.
const {chromium}=require('playwright');
const assert=require('node:assert/strict');
const fs=require('node:fs');
const {join}=require('node:path');
(async()=>{
 const browser=await chromium.launch({executablePath:process.env.CHROMIUM||'/usr/bin/chromium',
  args:['--disable-gpu','--use-fake-device-for-media-stream','--use-fake-ui-for-media-stream']});
 try{
  const page=await browser.newPage({offline:true,viewport:{width:1280,height:800}});
  page.setDefaultTimeout(100000);
  const errors=[],outbound=[];
  page.on('pageerror',e=>errors.push(String(e)));
  page.on('console',e=>{if(e.type()==='error')errors.push(e.text().slice(0,260))});
  const local='http://localhost/';
  await page.route('**/*',route=>{
    if(route.request().url()===local)return route.fulfill({path:join(__dirname,'index.html'),contentType:'text/html'});
    outbound.push(route.request().url());return route.abort();
  });
  await page.goto(local);
  const tabs=page.locator('[role=radio]');
  await page.waitForFunction(()=>document.getElementById('orb').width>0&&document.fonts.status==='loaded');
  const snap=async name=>{
   if(process.env.SHOTS)await page.screenshot({path:join(process.env.SHOTS,name+'.png')});
  };
  await snap('desktop');
  const selected=()=>page.locator('[aria-checked=true]').textContent();
  assert.equal(await selected(),'Cosmos');
  const b=await tabs.nth(1).boundingBox();
  await page.mouse.move(b.x+b.width*.5,b.y+18);await page.mouse.down();
  await page.mouse.move(b.x+b.width*1.45,b.y+20,{steps:5});await page.mouse.up();
  assert.equal(await selected(),'Liquid');
  await tabs.nth(2).press('ArrowRight');assert.equal(await selected(),'Halo');
  await page.click('#tune');await page.click('#tone button:nth-child(2)');
  await page.click('#size button:nth-child(3)');await page.click('#motion');
  await page.keyboard.press('Escape');
  await page.reload();assert.equal(await selected(),'Halo');
  assert.equal(await page.locator('#motion').isChecked(),false);
  assert.equal(await page.locator('#tone button[aria-pressed=true]').textContent(),'Ember');
  console.log('PASS pointer drag, arrow keys, panel, saved choices');
  for(const [width,height] of [[320,568],[390,844],[768,1024],[568,320],[735,380],[1366,768]]){
   await page.setViewportSize({width,height});
   for(let i=0;i<3;i++){
    await tabs.nth(i).click();
    const failures=await page.evaluate(()=>{
     const bad=[],targets=[...document.querySelectorAll('main button:not([hidden])')];
     const boxes=targets.map(el=>el.getBoundingClientRect());
     boxes.forEach((r,i)=>{
      const key=targets[i].id||targets[i].textContent;
      if(r.width<43||r.height<43||r.left<0||r.right>innerWidth+.5||r.top<0||r.bottom>innerHeight+.5)bad.push(key+' outside');
      if(!targets[i].contains(document.elementFromPoint((r.left+r.right)/2,(r.top+r.bottom)/2)))bad.push(key+' covered');
      for(let j=0;j<i;j++)if(r.left<boxes[j].right-.1&&boxes[j].left<r.right-.1&&r.top<boxes[j].bottom-.1&&boxes[j].top<r.bottom-.1)bad.push(key+' overlapping');
     });
     return bad;
    });
    assert.deepEqual(failures,[],width+'x'+height+'/'+i+' '+failures);
   }
  }
  console.log('PASS all button bounds and hit centers across 18 layouts');
  const toggles=await page.evaluate(()=>{
   const buttons=document.querySelectorAll('[role=radio]');
   for(let i=0;i<120;i++)buttons[i%3].click();
   return document.querySelectorAll('[aria-checked=true]').length;
  });
  assert.equal(toggles,1);assert.equal(await selected(),'Liquid');
  await page.setViewportSize({width:390,height:844});
  await page.click('#tune');await page.click('#reset');await page.click('#close');
  assert.equal(await selected(),'Cosmos');
  await tabs.nth(2).click();await page.click('#preview');await page.waitForTimeout(500);
  await snap('liquid');
  assert.equal(await page.locator('#message').textContent(),'Visual preview');
  await page.keyboard.press('Escape');assert.equal(await page.locator('#message').textContent(),'');
  console.log('PASS 120 switches, reset, preview and stop');
  await page.evaluate(()=>{
   const md=navigator.mediaDevices;
   window.realRequest=md.getUserMedia.bind(md);
   md.getUserMedia=()=>Promise.reject(new DOMException('Blocked','NotAllowedError'));
  });
  await page.click('#mic');await page.waitForFunction(()=>document.getElementById('message').textContent.includes('blocked'));
  await page.evaluate(()=>{
   navigator.mediaDevices.getUserMedia=opts=>window.realRequest(opts).then(s=>{window.handled=s;return s});
  });
  await page.click('#mic');
  await page.waitForFunction(()=>document.getElementById('message').textContent==='Microphone on');
  await page.click('#mic');
  assert.equal(await page.evaluate(()=>window.handled.getTracks().every(t=>t.readyState==='ended')),true);
  console.log('PASS denied access, simulated live microphone and track teardown');
  await page.emulateMedia({reducedMotion:'reduce'});await page.waitForSelector('body.quiet');
  const still=()=>page.evaluate(()=>document.getElementById('orb').toDataURL());
  const before=await still();await page.waitForTimeout(420);assert.equal((await still())===before,true);
  await tabs.nth(1).click();await page.click('#explore');
  if(await page.locator('#space').isVisible()){
    assert.equal(await page.locator('#dest option').count(),10);
    await page.locator('#dest').selectOption('4');await page.click('#home');await page.click('#back');
  }else assert.match(await page.locator('#message').textContent(),/WebGL 2/);
  console.log('PASS reduced motion and explorer navigation or WebGL fallback');
  assert.deepEqual(outbound,[]);assert.deepEqual(errors,[]);
  console.log('PASS no external requests or browser errors');
 }finally{await browser.close()}
})().catch(e=>{console.error(e);process.exitCode=1});
