// Umbra Studio. Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only, with the additional terms in NOTICE.md.
// Makes the web version from the same files as the Windows program: node web/build.js
// dist/alder-studio.js     everything in one file, for a website: <script src="alder-studio.js"></script> <alder-studio></alder-studio>
// dist/index.html          a page that only shows the studio
// dist/Umbra Studio web.html  the same in one single file, to open by double-clicking it. Also copied to Umbra-Studio.html in the main folder
const fs = require('fs'), path = require('path'), desk = path.join(__dirname, '../desktop'), out = path.join(__dirname, 'dist')
const text = (d, f) => fs.readFileSync(path.join(d, f), 'utf8').replace(/\r\n/g, '\n')
const swap = (s, a, b) => { if (s.split(a).length !== 2) throw Error('Not found exactly once: ' + a); return s.replace(a, () => b) }
const index = text(desk, 'index.html'), html = index.slice(index.indexOf('<header>'), index.indexOf('<script src='))
let css = text(desk, 'style.css')
css = swap(css, ':root {', ':host {'); css = swap(css, 'html, body { height: 100% }\n', ''); css = swap(css, 'body { margin: 0;', ':host { all: initial; box-sizing: border-box;')
css = css.replace(/@media \(max-width: 1080px\).*\n/, '') + text(__dirname, 'web.css')
const scripts = ['engine.js', 'liveview.js', 'luts.js', 'film.js', 'looks.js', 'samples.js', 'photo.js', 'gpu.js', 'app.js']; for (const f of scripts) if (!index.includes(`<script src="${f}">`)) throw Error(f + ' is not in index.html')
if ((index.match(/<script src=/g) || []).length !== scripts.length) throw Error('index.html has a script that is not listed here')
const assets = { 'camera/sample.yuv': fs.readFileSync(path.join(desk, 'camera/sample.yuv')).toString('base64') }
for (const f of ['gold200', 'camera/kodak-portra-400', 'camera/kodak-ektachrome-e100', 'camera/cinestill-50d', 'camera/aerochrome-style']) assets[f + '.look.json'] = text(desk, f + '.look.json')
const about = path.join(out, 'helper.json'), helper = fs.existsSync(about) ? JSON.parse(fs.readFileSync(about, 'utf8')) : null // from helper/build.ps1
if (helper && (fs.statSync(path.join(out, helper.file)).size !== helper.size || require('crypto').createHash('sha256').update(fs.readFileSync(path.join(out, helper.file))).digest('hex') !== helper.sha256)) throw Error('helper.json does not belong to ' + helper.file)
// Where the small installer can be downloaded, and the source code. helper/Downloads.cs is the only place with the address.
const releases = /"(https:\/\/github\.com\/[^"]+\/)"/.exec(text(__dirname, 'helper/Downloads.cs'))[1], source = releases.replace(/\/releases\/.*/, '')
const js = `/* Umbra Studio for websites. Made by web/build.js, do not edit. Use: <alder-studio></alder-studio>
   Copyright (C) 2026 SaltyItalianGuy. GPL-3.0-only with additional terms, without any warranty. Source and licences: ${source} */
;(() => {
'use strict'
const HTML = ${JSON.stringify(html)}
const CSS = ${JSON.stringify(css)}
const HELPER = ${JSON.stringify(helper)}, SOURCE = ${JSON.stringify(source)}
const ASSETS = ${JSON.stringify(assets)}
function studio(AlderWeb) {
${scripts.map(f => text(desk, f).replace(/^'use strict'\n/, '')).join('\n')}
}
${text(__dirname, 'store.js')}
${text(__dirname, 'element.js')}
})()
`
new Function(js) // stops here when something does not fit together
const icon = index.match(/<link rel="icon".*>/)[0]
const pageOf = script => `<!doctype html>\n<html lang="en">\n<meta charset="utf-8">\n<meta name="viewport" content="width=device-width, initial-scale=1">\n<title>Umbra Studio</title>\n${icon}\n<style>body { margin: 0; background: #2b2b2b }</style>\n<alder-studio${helper ? ` helper="${releases}${helper.file}"` : ''} test></alder-studio>\n${script}\n</html>\n`
fs.mkdirSync(out, { recursive: true })
fs.writeFileSync(path.join(out, 'alder-studio.js'), js)
fs.writeFileSync(path.join(out, 'index.html'), pageOf('<script src="alder-studio.js"></script>'))
fs.writeFileSync(path.join(out, 'Umbra Studio web.html'), pageOf(`<script>\n${js.replace(/<\/script/gi, '<\\/script').replace(/<!--/g, '<\\!--')}</script>`))
// The copy in the main folder is the one people download and open
fs.copyFileSync(path.join(out, 'Umbra Studio web.html'), path.join(__dirname, '../Umbra-Studio.html'))
for (const f of fs.readdirSync(out)) if (fs.statSync(path.join(out, f)).isFile()) console.log(f, fs.statSync(path.join(out, f)).size)
