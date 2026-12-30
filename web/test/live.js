// Umbra Studio. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
// The page on its real address, in a fresh browser without any sign-in. node web/test/live.js <https address> <photo.jpg> <folder for screenshots> [nogpu]
const { edge, check, wait } = require('./edge.js'), fs = require('fs'), os = require('os'), path = require('path'), crypto = require('crypto')
const [url, photo, out, no] = process.argv.slice(2), nogpu = no === 'nogpu', name = nogpu ? 'live-cores' : 'live-gpu', info = JSON.parse(fs.readFileSync(path.join(__dirname, '../dist/helper.json'), 'utf8')), hash = b => crypto.createHash('sha256').update(b).digest('hex')
;(async () => {
  const e = await edge(null, nogpu ? 9592 : 9591, nogpu ? { flags: ['--disable-gpu', '--disable-features=WebGPU'] } : {}), p = e.page
  await p.send('Page.addScriptToEvaluateOnNewDocument', { source: 'window.cores=0;window.Worker=class extends Worker{constructor(...a){super(...a);cores++}}' })
  await p.go(url); await p.until(`app&&app.state.looks.length===5&&!$('welcome').hidden`, 'the page opens with five looks'); await p.run(`$('known').click()`); await wait(300); await p.run(`$('preferSkip').click()`)
  check(await p.run(`return !!$('testNote')&&!!document.querySelector('meta[name=robots][content*=noindex]')`), 'says which camera it is for, and asks search engines to stay away')
  await p.run(`const b=await(await fetch('data:image/jpeg;base64,${fs.readFileSync(photo).toString('base64')}')).blob(),m=await createImageBitmap(b),c=new OffscreenCanvas(1500,1000),x=c.getContext('2d');x.filter='sepia(.4) contrast(1.15)';x.drawImage(m,0,0,1500,1000);const g=await c.convertToBlob({type:'image/jpeg',quality:.95}),put=(id,f)=>{const d=new DataTransfer();d.items.add(f);$(id).dispatchEvent(new DragEvent('drop',{bubbles:true,composed:true,cancelable:true,dataTransfer:d}))};put('srcWell',new File([b],'plain.jpg'));while(!app.state.src||!$('busy').hidden)await new Promise(r=>setTimeout(r,50));put('tgtWell',new File([g],'graded.jpg'))`)
  await p.until(`app.state.pair&&$('busy').hidden`, 'a look is made from two photos', 40000); await wait(2000); await p.shot(path.join(out, name + '.png'))
  await p.run(`const top=await(await navigator.storage.getDirectory()).getDirectoryHandle('CARD',{create:true});await top.getDirectoryHandle('DCIM',{create:true});await top.getDirectoryHandle('ALDER',{create:true});window.showDirectoryPicker=async()=>top;$('cardButton').click();[...$('cardList').querySelectorAll('button')].find(b=>b.textContent==='Choose the camera card').click()`)
  await p.until(`/up to date/.test($('cardText').textContent)`, 'all looks are made and copied to a pretend card', 60000); await p.run(`$('cardPanel').hidePopover()`)
  console.log(await p.run(`return JSON.stringify({graphicsCard:!!(navigator.gpu&&await navigator.gpu.requestAdapter()),processorCores:cores})`))
  const got = fs.mkdtempSync(path.join(os.tmpdir(), 'alder-live-')), f = path.join(got, info.file); await p.send('Browser.setDownloadBehavior', { behavior: 'allow', downloadPath: got })
  await p.run(`$('firstInstall').click()`); await p.until(`$('helper').open&&!$('helperGo').disabled`, 'the install button explains first'); await p.run(`$('helperGo').click()`); for (let i = 0; i < 200 && !fs.existsSync(f); i++) await wait(100); await wait(500)
  check(fs.existsSync(f) && fs.statSync(f).size === info.size && hash(fs.readFileSync(f)) === info.sha256, `${info.file} arrives complete and is the same as the local file`); fs.rmSync(got, { recursive: true, force: true })
  check(!e.errors.length, 'no errors ' + e.errors.join('\n')); await e.close()
})().catch(x => { console.log('FAIL', x.message); process.exit(1) })
