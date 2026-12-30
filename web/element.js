// Umbra Studio. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
/* <alder-studio>: the whole studio as one element for any website. Everything is inside its shadow root, so its styles and ids cannot
   touch the site around it, and the site's cannot touch it. studio(), HTML, CSS and ASSETS come from build.js. */
class AlderStudioElement extends HTMLElement {
  connectedCallback() {
    if (!this.shadowRoot) this.attachShadow({ mode: 'open' })
    this.end = new AbortController(); this.start(this.end.signal)
  }
  disconnectedCallback() { this.end.abort() }
  async start(signal) {
    const page = this.shadowRoot, sheet = new CSSStyleSheet(); sheet.replaceSync(CSS); page.adoptedStyleSheets = [sheet]
    const stop = (title, text, button, press) => { page.innerHTML = '<div id="closed"><h1></h1><p></p></div>'; page.querySelector('h1').textContent = title; page.querySelector('p').textContent = text; if (button) { const b = document.createElement('button'); b.className = 'main'; b.textContent = button; b.onclick = press; page.firstChild.append(b) } }
    if (!HTMLElement.prototype.showPopover || typeof OffscreenCanvas === 'undefined' || typeof Worker === 'undefined') return stop('This browser is too old for Umbra Studio', 'Update it, or use a current version of Edge, Chrome, Firefox or Safari.')
    // Two tabs would write to the same library and card, so only one works at a time.
    if (navigator.locks) {
      const hold = options => new Promise(ok => { navigator.locks.request('alder-studio', options, lock => { ok(!!lock); return lock && new Promise(r => signal.addEventListener('abort', r)) }).catch(() => { if (!signal.aborted) { this.end.abort(); again('Umbra Studio is now open in another tab') } }) })
      const again = title => stop(title, 'It works in one tab at a time, so that no look gets lost.', 'Use it in this tab', async () => { this.end = new AbortController(); this.take = true; this.start(this.end.signal) })
      const take = this.take; this.take = false
      if (!await hold(take ? { steal: true } : { ifAvailable: true })) return again('Umbra Studio is open in another tab')
      if (signal.aborted) return
    }
    page.innerHTML = HTML
    const $ = id => page.getElementById(id), web = { page, signal, first: false, forgetful: false, crc32: null }, store = web.store = browserStore(web, ASSETS), files = store.canWrite
    let app = null
    web.mine = e => { if (e.type === 'resize' || e.type === 'beforeunload') return true; const p = e.composedPath(); return p.includes(this) || e.type === 'keydown' && p[0] === document.body }
    web.changed = () => { if (app) { app.sync.panel(); app.sync.report() } }
    const card = () => store.places.card
    web.status = () => !files ? 'Looks for the camera' : !card() ? 'Choose the camera card' : card().state === 'ask' ? 'Allow the camera card' : card().state === 'gone' ? 'Camera card not connected' : card().wrong ? 'This is not a camera card' : 'Card not used with umbraLUT yet'
    web.help = () => !files ? 'This browser cannot write to a camera card. Save the looks as a .zip instead, open it, and copy its ALDER folder to the top of the card. Chrome and Edge on a computer can copy them by themselves.'
      : !card() ? 'Connect the camera by USB, with USB Connection set to Mass Storage, or insert its card. Then choose it here once.'
      : card().state === 'ask' ? `The browser asks again before a page may use ${name()}.`
      : card().state === 'gone' ? `${name()} is not connected. Once it is back, the looks copy by themselves while this page is open.`
      : card().wrong ? `${name()} has no DCIM folder, so it is not the top of a camera card. Choose the card itself, not a folder on it.` : 'The card is ready.'
    const name = () => card().handle.name.replace(/[\\/]+$/, '') || 'The card'
    web.tour = () => files ? 'Connect the camera by USB, press this button and choose its card. The looks you keep then copy to it by themselves while this page is open.' : 'Press this button to save the looks for your camera, and copy them to its card.'
    const link = this.getAttribute('desktop-app'), windows = /Windows/.test(navigator.userAgent)
    web.helper = this.hasAttribute('helper') ? HELPER : null
    web.camera = on => (on ? `umbraLUT ${on} was opened last with this card. ` : '') + 'A web page cannot reach the camera to install it. Use Umbra Studio for Windows for that, once.'
    /** The page's own rows in the camera panel. Their buttons act at once: a browser only opens a file window right after a press. */
    web.rows = box => {
      const row = (text, ...buttons) => { const d = document.createElement('div'), s = document.createElement('span'); s.textContent = text; d.append(s); for (const [t, f, main] of buttons) { const b = document.createElement('button'); b.textContent = t; if (main) b.className = 'main'; b.onclick = async () => { try { await f() } catch (e) { app.toast(e.message) } }; d.append(b) } box.append(d) }
      const fresh = () => { app.sync.seen = ' '; app.sync.due = 1; app.sync.failed = ''; app.sync.panel(); return app.sync.tick() }, pick = async () => { if (await store.chooseCard()) await fresh() }
      if (!files) return row('For umbraLUT 0.16 or newer. The .zip has every look you keep on the camera, about 20 MB each.', ['Save looks for the card', zipAll, true])
      const c = card()
      if (!c) row('Choose the top of the card, the folder with DCIM in it.', ['Choose the camera card', pick, true])
      else if (c.state === 'ask') row('Choose “Allow on every visit” if the browser offers it.', ['Allow this card', async () => { await store.allow(); await fresh() }, true], ['Choose another card', pick])
      else if (c.state === 'gone' || c.wrong) row(c.wrong ? 'Nothing was written there.' : 'If the camera shows up under another letter now, choose it again.', ['Choose the camera card', pick, c.wrong])
      else row('A web page cannot eject the camera. Wait until this says it is up to date, then eject it in Windows or on your Mac' + (web.helper && windows ? ', or with umbraLUT-Installer.exe,' : '') + ' before you unplug it.', ['Choose another card', pick])
    }
    const save = (blob, n) => { const a = document.createElement('a'); a.href = URL.createObjectURL(blob); a.download = n; a.click(); setTimeout(() => URL.revokeObjectURL(a.href), 60000) }
    const today = () => { const d = new Date(); return [d.getFullYear(), d.getMonth() + 1, d.getDate()].map(x => String(x).padStart(2, '0')).join('-') }
    /** After "Camera files" in the export window: hands over the .zip, where the browser has no folders. */
    web.zipDone = async (root, look) => { const z = store.takeZip(root); if (!z) return ''; save(makeZip(z), look + ' for the camera.zip'); return 'Saved as a .zip to your downloads. Copy its ALDER folder to the top of the card.' }
    async function zipAll() {
      const { sync, state, settle, unmade } = app; settle()
      if (!state.looks.some(l => l.sync && !unmade(l))) throw Error('No look is kept on the camera. Choose one and tick “Keep on the camera”.')
      while (sync.running) await new Promise(r => setTimeout(r, 50))
      sync.running = true
      try { const root = store.newZip(); await sync.run(store.zipCard(root), true); save(makeZip(store.takeZip(root)), `umbraLUT looks for the camera ${today()}.zip`); app.toast('Saved to your downloads. Open the .zip and copy its ALDER folder to the top of the card.') }
      finally { store.takeZip('zip'); sync.on.clear(); sync.asks = []; sync.extras = []; sync.running = false; sync.due = 1; sync.panel(); sync.report() }
    }

    // ---- The camera app: a small Windows program does it, after everything it does has been explained ----
    const helper = document.createElement('dialog'), heavy = HELPER ? Math.round(HELPER.size / 1e6) : 0; helper.id = 'helper'; helper.setAttribute('aria-labelledby', 'helperTitle')
    helper.innerHTML = `<form method="dialog"><h1 id="helperTitle"></h1>${this.hasAttribute('test') ? '<p id="helperTest">Only for the original Sony A7 (ILCE-7). This installer has not been tried on a real camera yet.</p>' : ''}<p id="helperText"></p><ol id="helperSteps"></ol><p id="helperMsg" role="status"></p>
      <details id="helperMore"><summary>About this program</summary><p>It is one file of ${heavy} MB, made for this page, and comes from the umbraLUT releases on GitHub. It holds the umbraLUT camera app and Sony-PMCA-RE by ma1co (MIT licence), which does the installing. All licences are inside it. It needs no administrator rights. It downloads the starter looks from GitHub, about 23 MB, only when the card has none. While it works it unpacks some files into Windows’ temporary folder, and deletes them again.</p><p>To check that you got the right file, compare its SHA-256: <code></code></p></details>
      <div class="row"><button value="close" id="helperClose">Cancel</button><button type="button" id="helperDone" hidden>The app is on the camera</button><button type="button" class="main" id="helperGo">Download the program</button></div></form>`
    page.append(helper)
    let held = false
    const steps = list => $('helperSteps').replaceChildren(...list.map(([title, text]) => { const li = document.createElement('li'), b = document.createElement('b'); b.textContent = title; li.append(b, ' ' + text); return li }))
    web.install = async () => {
      $('installPanel').hidePopover(); const here = windows && web.helper
      $('helperTitle').textContent = `Install umbraLUT ${HELPER.version} on the camera`; $('helperMsg').textContent = ''; $('helperMore').hidden = $('helperGo').hidden = $('helperSteps').hidden = !here; $('helperDone').hidden = true; $('helperClose').textContent = here ? 'Cancel' : 'Close'
      if (!here) { $('helperText').textContent = 'This is not available here yet. Installing needs a computer with Windows for now: open this page there and press the same button. It is only needed once. Your looks can still be copied to the camera’s card from here.'; return helper.showModal() }
      $('helperText').textContent = 'A web page may not reach the camera, so a small program does it. This is everything that will happen:'; $('helperMore').querySelector('code').textContent = HELPER.sha256
      steps([
        ['The program is downloaded.', `${HELPER.file}, ${heavy} MB. Your browser may warn that the file is new or unknown, and ask whether you want to keep it.`],
        ['You open it.', 'Click it in your browser’s list of downloads. A page is not allowed to open a program, so this click is yours.'],
        ['Windows may warn you.', '“Windows protected your PC” with an unknown publisher appears because the file has no paid signature yet. If you got it from this page and want to go on, choose “More info”, then “Run anyway”. Some PCs block such files completely. Then please leave it at that.'],
        ['You press Install.', `The program checks that it is a Sony a7, downloads the starter looks and puts them on its card if there are none yet, switches it to install mode and installs the app. The camera lists this version as ${app.installer.title(HELPER.version)}. Your photos and looks on the card stay as they are.`],
        ['You delete the file.', 'Nothing was installed on your computer, so there is nothing else to remove.']
      ])
      $('helperGo').disabled = true; $('helperGo').textContent = 'Download the program'; helper.showModal()
      // The camera leaves its card mode for this, so no look may be on its way to the card.
      if (app.sync.running || app.sync.due) $('helperMsg').textContent = 'Finishing the copy to the card first…'
      await app.sync.finish(); if (!helper.open) { app.sync.running = false; return }
      held = true; $('helperMsg').textContent = ''; $('helperGo').disabled = false; $('helperGo').focus(); app.sync.status('Sync waits for the installer', 'found')
    }
    $('helperGo').onclick = () => {
      const a = document.createElement('a'); a.href = this.getAttribute('helper'); a.download = HELPER.file; a.click()
      $('helperMsg').textContent = `Now open ${HELPER.file} from your browser’s list of downloads. Leave this window open until it is done. If the download did not start, press the button again.`
      $('helperGo').textContent = 'Download again'; $('helperGo').className = ''; $('helperDone').hidden = false; $('helperDone').className = 'main'; $('helperClose').textContent = 'Close'
    }
    $('helperDone').onclick = () => { app.installer.note(HELPER.version, app.settings.installed?.seen || ''); app.installer.show(); helper.close(); app.toast('Good. Take the camera’s battery out for a few seconds, then connect it again to copy your looks.') }
    helper.onclose = () => { $('helperGo').className = 'main'; $('helperDone').className = ''; if (!held) return; held = false; app.sync.running = false; app.sync.seen = ' '; app.sync.due = 1; app.sync.report() }

    // ---- An .ALD is only the live view of a look. Its .ALT has the look, but a page never sees the files next to a picked one. ----
    const finder = document.createElement('dialog'); finder.id = 'finder'; finder.setAttribute('aria-labelledby', 'finderTitle')
    finder.innerHTML = `<form method="dialog"><h1 id="finderTitle"></h1><p id="finderText"></p><p id="finderMsg" class="warn" role="status"></p>
      <button type="button" class="choice" id="finderFile"><b></b><small>Pick the file itself</small></button><button type="button" class="choice" id="finderFolder"><b>Look in a folder</b><small>Choose the folder both files are in, and the right ones are found by themselves</small></button>
      <button value="live" class="choice"><b>Open only the live view</b><small>Its colours are off, so it stays off the camera</small></button><div class="row"><button value="close">Cancel</button></div></form>`
    page.append(finder)
    const isAlt = f => /\.alt$/i.test(f.name) && f.size <= 9e6
    /** Adds the .ALT of every .ALD in this list, from the card or by asking. False when the visitor cancels and nothing is left to open. */
    web.partners = async got => {
      const Looks = app.Looks, lone = () => Looks.pair(got).files.filter(f => /\.ald$/i.test(f.name) && f.bytes.length === 2074)
      const give = async files => { for (const f of files.filter(isAlt).slice(0, 200)) { const x = { name: f.name, near: true, bytes: new Uint8Array(await f.arrayBuffer()) }; if (Looks.pair([...lone(), x]).swapped.length) got.push(x) } }
      if (lone().length) await give(await store.alts()); if (!lone().length) return true
      const show = () => {
        const all = lone(), want = all.map(f => f.name.replace(/\.[^.]+$/, '') + '.ALT'), few = n => n.slice(0, 3).join(', ') + (n.length > 3 ? ` and ${n.length - 3} more` : '')
        $('finderTitle').textContent = all.length === 1 ? `${want[0]} is missing` : `${want.length} files are missing`
        $('finderText').textContent = all.length === 1 ? `${all[0].name} is only the live view of a look. The full look is in ${want[0]}, usually in the same folder.` : `${few(all.map(f => f.name))} are only the live views of looks. The full looks are in ${few(want)}, usually in the same folder.`
        $('finderFile').firstElementChild.textContent = all.length === 1 ? 'Choose ' + want[0] : 'Choose the .ALT files'
      }
      const pick = (folder, done) => { const i = document.createElement('input'); i.type = 'file'; i.multiple = true; if (folder) i.webkitdirectory = true; else i.accept = '.alt'; i.onchange = () => done([...i.files]); i.click() }
      const tried = async files => { const n = lone().length; await give(files); if (!lone().length) return finder.close('found'); show(); $('finderMsg').textContent = lone().length < n ? 'Found some of them.' : files.some(isAlt) ? 'Those .ALT files belong to other looks.' : 'There is no .ALT file in there.' }
      show(); $('finderMsg').textContent = ''; finder.returnValue = ''
      $('finderFile').onclick = () => pick(false, tried)
      $('finderFolder').onclick = async () => { if (!files) return pick(true, tried); try { await tried(await store.alts([await showDirectoryPicker({ mode: 'read', id: 'alder-look' })])) } catch (e) { if (e.name !== 'AbortError') $('finderMsg').textContent = 'The browser could not open that folder. ' + e.message } }
      finder.showModal(); await new Promise(r => finder.addEventListener('close', r, { once: true }))
      if (!['live', 'found'].includes(finder.returnValue)) { const off = new Set(lone()); got.splice(0, got.length, ...got.filter(f => !off.has(f))) }
      return got.length > 0
    }
    const LOOK_FILE = /\.(cube|3dl|look|csp|spi1d|spi3d|vlt|m3d|mga|cub|clf|ctf|cdl|cc|ccc|lut|xmp|lrtemplate|dcp|alt|ald|json)$/i
    /** What was dropped. Of a folder: the looks in it and in the ALDER folder inside it. */
    web.dropped = async data => {
      const plain = [...data.files], entries = [...data.items].map(i => i.webkitGetAsEntry?.()).filter(Boolean); if (!entries.some(e => e.isDirectory)) return plain
      const all = async d => { const r = d.createReader(), out = []; for (;;) { const part = await new Promise((ok, no) => r.readEntries(ok, no)); if (!part.length) return out; out.push(...part) } }, file = e => new Promise((ok, no) => e.file(ok, no)), out = []
      for (const e of entries) if (e.isFile) out.push(await file(e)); else { const top = await all(e), alder = top.find(x => x.isDirectory && x.name.toUpperCase() === 'ALDER'); for (const x of [...top, ...(alder ? await all(alder) : [])]) if (x.isFile && LOOK_FILE.test(x.name)) out.push(await file(x)) }
      if (!out.length) app.toast('There are no looks in that folder.'); return out
    }

    // ---- "About": what works here, and the library as a file ----
    const about = document.createElement('dialog'); about.id = 'aboutWeb'; about.setAttribute('aria-labelledby', 'aboutTitle')
    about.innerHTML = `<form method="dialog"><h1 id="aboutTitle">Umbra Studio in your browser</h1>
      <p>Your photos and looks stay on this computer. This page sends nothing anywhere.</p>
      ${this.hasAttribute('test') ? '<p id="aboutTest">The camera app is only for the original Sony A7 (ILCE-7). You use it at your own risk: if the camera freezes, only taking the battery out helps, and photos that were not saved yet are lost. The installer has not been tried on a real camera yet.</p>' : ''}
      <h2>Not possible in this browser</h2><ul id="aboutNot"></ul>
      <h2>Credits</h2><p>Kodak Portra 400, Kodak Ektachrome E100 and CineStill 50D are based on film measurements by Paulo Cunha Martins - Alchemy Color (Athanor 2027), <a href="https://github.com/alchemy-color/athanor" target="_blank" rel="noopener">github.com/alchemy-color/athanor</a>, <a href="https://creativecommons.org/licenses/by-sa/4.0/" target="_blank" rel="noopener">CC BY-SA 4.0</a>. Changed: the measured densities were converted to positive colours, and a colour table was calculated from them. Looks made from them stay under that licence.</p>
      <p>Umbra Studio is free software under the GNU General Public License, version 3, without any warranty. <a href="${SOURCE}" target="_blank" rel="noopener">Source code and licences</a></p>
      <h2>Your looks</h2><p id="aboutLibrary"></p><div class="pair"><button type="button" id="backup">Save all looks</button><button type="button" id="restore">Open saved looks</button></div><p id="backupMsg" role="status"></p>
      <div class="row"><button value="close" class="main">Close</button></div></form>`
    page.append(about)
    if (link) { // beside the box for the camera app
      const size = this.getAttribute('desktop-app-size'), get = (id, t) => { const a = document.createElement('a'); a.id = id; a.href = link; a.download = ''; a.innerHTML = t; return a }
      const box = get('winApp', '<svg viewBox="0 0 24 18" aria-hidden="true"><path d="M2.5 1.5h19v11h-19zM8 16.5h8M12 12.5v4"/></svg><b>Desktop app</b><small></small>'); box.className = 'box'; box.lastChild.textContent = 'For Windows'; box.title = 'Umbra Studio as a program for Windows, runs without installing' + (size ? ', ' + size : ''); $('boxRow').append(box)
      web.boxes = () => { box.hidden = !!app?.settings.away.boxes }
      const item = document.createElement('div'); item.innerHTML = `<b>Umbra Studio for Windows</b><small>A program, runs without installing${size ? ', ' + size : ''}</small>`; item.append(get('winGet', 'Download')); $('installPanel').append(item)
    }
    const open = document.createElement('button'); open.id = 'aboutOpen'; open.textContent = 'About'; $('tutorial').after(open)
    if (this.hasAttribute('test')) { const t = document.createElement('span'); t.id = 'testNote'; t.textContent = 'For the original Sony A7'; open.after(t) }
    open.onclick = async () => {
      const not = [`Ejecting the camera. ${web.helper && windows ? 'The small installer program can, or Windows itself.' : files ? 'Do that in Windows or on your Mac.' : ''}`, web.helper ? windows ? 'Installing the camera app by itself. It needs a small program that you download, and the page explains every step first.' : 'Installing the camera app. That needs a computer with Windows for now.' : CAMERA_TEXT]
      if (!files) not.unshift('Copying looks to the card by itself. Use the .zip in the camera panel, or open this page in Chrome or Edge on a computer.')
      else not.push('Copying looks while this page is closed.')
      if (!navigator.gpu) not.push('Using the graphics card. The processor does the work, which takes longer.')
      $('aboutNot').replaceChildren(...not.map(t => { const li = document.createElement('li'); li.textContent = t; return li }))
      $('aboutLibrary').textContent = web.forgetful ? 'This browser window keeps nothing after you close it. Save your looks as a file.' : `${app ? app.state.looks.length : 0} looks are kept in this browser. Clearing the browser’s data deletes them, so save a copy now and then.`
      $('backupMsg').textContent = ''; about.showModal()
    }
    $('backup').onclick = async () => {
      app.settle(); const z = new Map(), used = new Set()
      for (const l of app.state.looks) { const b = new TextEncoder().encode(app.Looks.write(l)); let n = l.name.replace(/[<>:"/\\|?*\x00-\x1f]/g, '_'), k = n; for (let i = 2; used.has(k.toLowerCase()); i++) k = `${n} ${i}`; used.add(k.toLowerCase()); z.set(k + '.look.json', { blob: new Blob([b]), crc: web.crc32(b), size: b.length }) }
      save(makeZip(z), `umbraLUT looks ${today()}.zip`); $('backupMsg').textContent = 'Saved to your downloads. The files inside also open in Umbra Studio for Windows.'
    }
    $('restore').onclick = () => {
      const i = document.createElement('input'); i.type = 'file'; i.multiple = true; i.accept = '.zip,.json'
      i.onchange = async () => {
        try {
          const { state, Looks } = app, all = []; let had = 0, bad = 0, added = 0
          for (const f of i.files) if (/\.zip$/i.test(f.name)) all.push(...(await readZip(f)).filter(x => /\.look\.json$/i.test(x.name))); else all.push({ blob: f })
          for (const f of all) try {
            const l = Looks.read(await f.blob.text()), text = Looks.write(l)
            if (state.looks.some(x => Looks.write({ ...x, slot: l.slot }) === text)) { had++; continue }
            l.builtin = false; l.slot = l.uid = ''; l.name = Looks.freeName(l.name, state.looks.map(x => x.name)); l.id = Looks.newId(l.name, new Set(state.looks.map(x => x.id))); app.put(l); app.saveLook(l); added++
          } catch { bad++ }
          if (added) { app.setThumb(); app.show() }
          $('backupMsg').textContent = [all.length ? '' : 'There are no looks in there.', added ? `${added} added.` : '', had ? `${had} were here already.` : '', bad ? `${bad} could not be opened.` : ''].filter(Boolean).join(' ')
        } catch (e) { $('backupMsg').textContent = e.message }
      }
      i.click()
    }

    // ---- What the window of the Windows program did ----
    $('auto').closest('label').hidden = !files
    if (!files) $('saveCamera').lastElementChild.textContent = '.ALT, .ALD and .ALR as a .zip, for the card'
    else $('saveCamera').lastElementChild.textContent = '.ALT, .ALD and .ALR, into an ALDER folder where you choose'
    $('cardPanel').addEventListener('toggle', e => { if (e.newState !== 'open') return; const r = $('cardButton').getBoundingClientRect(), w = $('cardPanel').offsetWidth; Object.assign($('cardPanel').style, { top: r.bottom + 6 + 'px', right: 'auto', left: Math.max(8, Math.min(r.right, innerWidth - 8) - w) + 'px', maxHeight: Math.max(200, innerHeight - r.bottom - 20) + 'px' }) })
    web.ready = a => { app = this.app = a; if (signal.aborted) return app.stop(); signal.addEventListener('abort', () => app.stop()); web.boxes?.(); app.installer.show() }
    const size = new ResizeObserver(() => { const w = this.clientWidth; this.classList.toggle('tight', w <= 1080); this.classList.toggle('narrow', w <= 820); if (app) { app.fit(); app.refresh(); app.tour.place() } }); size.observe(this); signal.addEventListener('abort', () => size.disconnect())
    await store.lastCard().catch(() => {})
    if (!signal.aborted) studio(web)
  }
}
const CAMERA_TEXT = 'Installing the camera app. A web page cannot reach the camera for that. Use Umbra Studio for Windows, once.'
if (!customElements.get('alder-studio')) customElements.define('alder-studio', AlderStudioElement)
