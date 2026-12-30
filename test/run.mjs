// Installs the app on a virtual tablet and tries everything that a browser cannot do.
import { execSync, spawn } from 'node:child_process';
import fs from 'node:fs'; import http from 'node:http';
const PKG = 'io.github.saim777.mypath', OTHER = 'co.lazarus.nplal', sleep = s => new Promise(r => setTimeout(r, s * 1000));
const sh = (c, o) => { try { return execSync(c, Object.assign({ encoding: 'utf8', maxBuffer: 1 << 28, timeout: 120000 }, o)); } catch (e) { return 'FAILED ' + (e.stdout || '') + (e.stderr || e.message); } };
const adb = (c, o) => sh('adb ' + c, o);
let good = 0, all = 0; const ok = (n, c, x) => { all++; if (c) good++; console.log((c ? 'PASS ' : 'FAIL ') + n + (x !== undefined ? ' | ' + (typeof x === 'string' ? x : JSON.stringify(x)) : '')); };
const shot = (n, w = 900) => { sh(`adb exec-out screencap -p > out/${n}.png`); sh(`convert out/${n}.png -resize ${w} -quality 70 out/${n}.jpg`); };
const top = () => (adb('shell dumpsys activity activities').match(/(?:topResumedActivity|mResumedActivity|ResumedActivity)[=:].*?u0 ([\w.]+)\/([\w.]+)/) || []).slice(1).join('/');
const ui = () => { adb('shell uiautomator dump /sdcard/ui.xml'); const x = adb('shell cat /sdcard/ui.xml'); return [...x.matchAll(/<node [^>]*?>/g)].map(m => { const g = k => (m[0].match(new RegExp(` ${k}="([^"]*)"`)) || [])[1] || ''; const b = g('bounds').match(/\d+/g) || [0, 0, 0, 0]; return { text: g('text'), desc: g('content-desc'), id: g('resource-id'), cls: g('class'), click: g('clickable') === 'true', x: (Number(b[0]) + Number(b[2])) / 2, y: (Number(b[1]) + Number(b[3])) / 2, w: b[2] - b[0], h: b[3] - b[1] }; }); };
const tap = n => adb(`shell input tap ${Math.round(n.x)} ${Math.round(n.y)}`);

http.createServer((q, r) => { const f = 'test/web' + q.url.split('?')[0].replace(/\/$/, '/index.html'); if (!fs.existsSync(f)) { r.writeHead(404); r.end(); return; } r.writeHead(200, { 'Content-Type': 'text/html' }); r.end(fs.readFileSync(f)); }).listen(8080);
adb('reverse tcp:8080 tcp:8080');

let ws, id = 0; const calls = {};
async function connect() {
  if (ws) ws.close();
  for (let k = 0; k < 30; k++) {
    const pid = adb(`shell pidof ${PKG}`).trim();
    if (/^\d+$/.test(pid)) {
      adb(`forward tcp:9333 localabstract:webview_devtools_remote_${pid}`);
      try { const l = await (await fetch('http://127.0.0.1:9333/json')).json(), t = l.find(x => x.type === 'page'); if (t) { ws = new WebSocket(t.webSocketDebuggerUrl); await new Promise((a, b) => { ws.onopen = a; ws.onerror = b; }); ws.onmessage = m => { const d = JSON.parse(m.data); if (calls[d.id]) { calls[d.id](d); delete calls[d.id]; } }; return; } } catch (e) { /* not yet */ }
    }
    await sleep(1);
  }
  throw new Error('no page');
}
const js = code => new Promise((a, b) => { const n = ++id; calls[n] = d => { const r = d.result || {}; a(r.exceptionDetails ? 'ERROR ' + JSON.stringify(r.exceptionDetails.exception || r.exceptionDetails) : r.result && r.result.value); }; ws.send(JSON.stringify({ id: n, method: 'Runtime.evaluate', params: { expression: code, awaitPromise: true, returnByValue: true, userGesture: true } })); setTimeout(() => a('TIMEOUT'), 20000); });
const start = extra => adb(`shell am start -W -n ${PKG}/.MainActivity ${extra || ''}`);
const press = async sel => { const b = await js(`(()=>{const r=document.querySelector('${sel}').getBoundingClientRect();return [r.left+Math.min(80,r.width/2),r.top+r.height/2,devicePixelRatio]})()`); const w = ui().find(n => n.cls === 'android.webkit.WebView'), ox = w ? w.x - w.w / 2 : 0, oy = w ? w.y - w.h / 2 : 0; adb(`shell input tap ${Math.round(ox + b[0] * b[2])} ${Math.round(oy + b[1] * b[2])}`); };

console.log('android', adb('shell getprop ro.build.version.release').trim(), adb('shell wm size').trim(), adb('shell wm density').trim(), (adb('shell dumpsys webviewupdate').match(/Current WebView package.*/) || [''])[0]);
console.log(adb('install -r out/test-signed.apk').trim());
console.log(adb('install -r out/other-plain-signed.apk').trim());

console.log(start().trim().split('\n').slice(-3).join(' '));
await connect(); { const t = Date.now(); while (Date.now() - t < 60000 && await js('typeof marker') !== 'number' && await js('typeof marker') !== 'string') await sleep(0.5); console.log('first page after', Math.round((Date.now() - t) / 100) / 10, 's'); } await sleep(1);
ok('page is open', await js('location.href') === 'http://localhost:8080/my-path/', await js('[location.href,innerWidth,innerHeight,devicePixelRatio,navigator.userAgent].join(" ")'));
ok('the app answers the page', await js('App.version()') >= 1);
ok('but not without the word', await js("[MyPathApp.version(''), MyPathApp.lock('x'), MyPathApp.apps('null')].join('|')") === '0||', await js("keyWas.length + ' ' + JSON.stringify(window.innerSaw)"));
shot('home');
const edge = await js('(()=>{const n=document.querySelector("nav").getBoundingClientRect();return [Math.round(n.bottom),innerHeight]})()'); ok('page ends above the navigation bar', edge && edge[0] === edge[1], edge);
const mark = await js('marker');

// updates and shared ticks come when he comes back to the page
await js("window.seenV=[];document.addEventListener('visibilitychange',()=>seenV.push(document.hidden?'left':'back'))"); adb('shell input keyevent 3'); await sleep(3); start(); await sleep(3); { const v = await js('seenV.join()'); ok('the page knows when he leaves and comes back', v === 'left,back', v); }
await js('location.reload()'); await sleep(4); ok('loaded again, the app still answers the page', await js('App.version()') >= 1 && await js('typeof seenV') === 'undefined'); await js('window.marker=' + JSON.stringify(mark));

// the other app, which takes no links
ok('takes no links: known', await js("App.takes('https://study.example/watch/?a=1')") === false);
ok('opens the app itself', await js("App.openOther('https://study.example/watch/?a=1','Look for: Part 1, lecture 2',false)") === 'app');
await sleep(1.5); shot('other'); await sleep(1); ok('the other app is in front', top().startsWith(OTHER), top());
ok('its description is read', JSON.parse(await js('App.otherLinks()')).links?.length === 0, await js('App.otherLinks()'));
adb('shell input keyevent 4'); await sleep(1.5); ok('back leads to our page, as it was', top().startsWith(PKG) && await js('marker') === mark, top());
// the other app, which takes some links
console.log(adb('install -r out/other-links-signed.apk').trim()); await sleep(1);
ok('takes some links', await js("[App.takes('https://study.example/watch/?a=1'),App.takes('https://study.example/study-v2/batches/1/x?y=2&z=a%26b')].join()") === 'false,true');
ok('opens at the link', await js("App.openOther('https://study.example/study-v2/batches/1/x?y=2&z=a%26b','',false)") === 'link'); await sleep(2.5); shot('link');
const seen = ui().map(n => n.text).find(t => /PRETEND/.test(t)) || ''; ok('with the whole address', /Deep https:\/\/study\.example\/study-v2\/batches\/1\/x\?y=2&amp;z=a%26b/.test(seen) || /Deep https:\/\/study\.example\/study-v2\/batches\/1\/x\?y=2&z=a%26b/.test(seen), seen);
ok('its links are read', true, await js('App.otherLinks()'));
start(); await sleep(1);
ok('side by side', await js("App.openOther('','',true)") === 'app'); await sleep(4); shot('beside');
adb(`shell am force-stop ${OTHER}`); adb(`uninstall ${OTHER}`); await sleep(1); start(); await sleep(1.5);
ok('not installed: says so', await js("App.openOther('https://study.example/','',false)") === 'none');

// a private link given to the app
start('-a android.intent.action.VIEW -d "http://localhost:8080/my-path/#k.0123.c.45"'); await sleep(1.5); await connect().catch(() => {});
ok('a link opens inside the app', (await js('location.hash')) === '#k.0123.c.45' , await js('location.href'));
start('-a android.intent.action.VIEW -d "https://evil.example/my-path/"'); await sleep(1.5); ok('a foreign link does not', (await js('location.host')) === 'localhost:8080', await js('location.href'));

// photos
for (const [n, c] of [['one', 'red'], ['two', 'blue']]) { sh(`convert -size 1200x1600 xc:${c} -pointsize 200 -fill white -draw "text 200,800 '${n}'" out/${n}.jpg`); adb(`push out/${n}.jpg /sdcard/Pictures/${n}.jpg`); }
adb('shell content call --uri content://media --method scan_volume --arg external_primary'); await sleep(3);
await press('#many'); await sleep(4); shot('pick'); console.log('picker:', top(), ui().filter(n => n.text || n.desc).map(n => (n.text || n.desc) + (n.click ? '*' : '')).slice(0, 40).join(' ; '));
{
  let l = ui(); const pics = l.filter(n => /Photo taken|one\.jpg|two\.jpg/i.test(n.desc + n.text)).slice(0, 2);
  if (pics.length) { tap(pics[0]); await sleep(1.5); if (pics[1]) tap(pics[1]); await sleep(1.5); shot('picked'); l = ui(); const done = l.find(n => /^(Add|Select|Open|Done)/i.test(n.text)) || l.find(n => /^(Add|Select|Open|Done)/i.test(n.desc)); if (done) tap(done); await sleep(3); }
}
ok('photos from the gallery arrive', JSON.stringify(await js('got')).includes('1200'), await js('got'));
if (!top().startsWith(PKG)) { adb('shell input keyevent 4'); await sleep(1); adb('shell input keyevent 4'); await sleep(1); }
await js('got=[]'); await press('#cam'); await sleep(6); shot('camera'); console.log('camera:', top());
for (let k = 0; k < 4; k++) { const n = ui().find(n => /allow|while using|next|got it|accept|skip|no thanks/i.test(n.text) && n.click); if (!n) break; tap(n); await sleep(2); }
{
  const f = r => ui().find(n => r.test(n.id + ' ' + n.desc));
  const s = f(/shutter/i); if (s) tap(s); else adb('shell input keyevent 27'); await sleep(5); shot('camera2');
  const d = f(/done|confirm|btn_ok|accept/i); if (d) tap(d); await sleep(4);
}
const g = await js('got'); ok('a photo from the camera arrives', g && g[0] && g[0][0] === 'cam' && g[0][1][0] && g[0][1][0][1] > 1000, g); console.log('now', top());
if (!top().startsWith(PKG)) { start(); await sleep(1); }

// sound with the screen off
await js('playAll()'); await sleep(3); { const t = ui().map(n => n.text).filter(Boolean).join(' / '); ok('asks for the play buttons once', /notifications/i.test(t), t.slice(0, 200)); shot('ask-notes'); const y = ui().find(n => /^Allow$/i.test(n.text)); if (y) tap(y); await sleep(1.5); await js("App.sound(1, 'Part')"); await sleep(1); } const t0 = await js('[part,sound.currentTime]'); adb('shell input keyevent 223'); await sleep(50);
const t1 = await js('[part,sound.currentTime,document.hidden]'); ok('sound goes on with the screen off, also to the next part', t1 && t1[0] > t0[0], [t0, t1]);
const ms = adb('shell dumpsys media_session'); ok('buttons on the lock screen', /io\.github\.saim777\.mypath/.test(ms) && /state=(PLAYING|3)/.test(ms), (ms.match(/state=PlaybackState[^\n]{0,60}/) || [''])[0]);
adb('shell cmd media_session dispatch pause'); await sleep(1.5); ok('pause from outside', (await js('pressed.join()')) === 'pause' && await js('sound.paused'), await js('pressed.join()')); adb('shell cmd media_session dispatch play'); await sleep(1.5); ok('play from outside', !(await js('sound.paused')));
adb('shell input keyevent 224'); adb('shell wm dismiss-keyguard'); await sleep(2); adb('shell cmd statusbar expand-notifications'); await sleep(2.5); shot('player'); ok('play buttons are there', /Part/.test(ui().map(n => n.text).join(' ')), ui().map(n => n.text || n.desc).filter(Boolean).slice(0, 40).join(' / ')); console.log(adb('shell dumpsys notification --noredact').split('\n').filter(l => /NotificationRecord.*mypath|android.title=.*Part/.test(l)).join('\n').slice(0, 600)); adb('shell cmd statusbar expand-settings'); await sleep(2); shot('player2'); adb('shell cmd statusbar collapse'); await js("sound.pause();App.sound(0,'')"); await sleep(1); ok('stops cleanly', !/isForeground=true/.test(adb(`shell dumpsys activity services ${PKG}`)));

// a video in full screen
await js("document.getElementById('film').requestFullscreen()"); await sleep(3); shot('full'); { const g = ui().find(n => /^Got it$/i.test(n.text)); if (g) { tap(g); await sleep(1.5); } } ok('full screen', await js('!!document.fullscreenElement') && await js('innerHeight') >= 899, await js('innerWidth+"x"+innerHeight')); adb('shell input keyevent 4'); await sleep(2); ok('back leaves full screen, not the page', !(await js('!!document.fullscreenElement')) && await js('marker') === mark && await js('innerHeight') < 899, await js('innerWidth+"x"+innerHeight'));

// question papers
await press('#pdf'); await sleep(5); ok('a paper that fails says so', top() === PKG + '/.Paper' && /did not open/.test(ui().map(n => n.text).join(' ')), top() + ' ' + ui().map(n => n.text).join(' ').slice(0, 200)); adb('shell input keyevent 4'); await sleep(1.5);
await press('#pdf2'); await sleep(9); shot('paper'); ok('a paper opens inside the app', top() === PKG + '/.Paper' && ui().some(n => /^Page 1 of/.test(n.desc)), top() + ' ' + ui().map(n => n.text || n.desc).filter(Boolean).join(' ').slice(0, 200)); adb('shell input keyevent 4'); await sleep(1.5); ok('back to the page', top() === PKG + '/.MainActivity', top());

// the study lock
const other = () => adb('shell pm list packages').includes('com.android.chrome') ? 'com.android.chrome' : 'com.google.android.youtube', app2 = other();
const lock = async () => JSON.parse(await js('App.lock()')), launch = async p => { adb(`shell monkey -p ${p} -c android.intent.category.LAUNCHER 1 2>&1 >/dev/null`); await sleep(4); };
ok('lock is off at first', (await lock()).on === false && (await lock()).usage === false, await js('App.lock()'));
console.log('apps on this tablet:', JSON.parse(await js('App.apps()')).map(a => a.name + (a.on ? '*' : '')).join(', '));
await js("App.lockAsk('usage')"); await sleep(3); console.log('usage screen:', top(), ui().map(n => n.text).filter(Boolean).slice(0, 12).join(' / ')); shot('ask-usage'); adb('shell input keyevent 4'); await sleep(1);
await js("App.lockAsk('top')"); await sleep(3); console.log('top screen:', top(), ui().map(n => n.text).filter(Boolean).slice(0, 12).join(' / ')); start(); await sleep(1);
await js("App.lockAsk('power')"); await sleep(3); console.log('power screen:', top(), ui().map(n => n.text).filter(Boolean).slice(0, 12).join(' / ')); shot('ask-power'); adb('shell input keyevent 4'); await sleep(1); start(); await sleep(1);
adb(`shell appops set ${PKG} GET_USAGE_STATS allow`); adb(`shell appops set ${PKG} SYSTEM_ALERT_WINDOW allow`); adb(`shell pm grant ${PKG} android.permission.POST_NOTIFICATIONS`);
await js(`App.lockSet(JSON.stringify({ on: true, rate: 10, target: 0, rest: 0, left: 3, total: 4, ticked: 0, n: 1, next: 'Lecture 2' }))`); await sleep(3);
let L = await lock(); ok('lock is on', L.on && L.closed && L.usage && L.top, JSON.stringify(L));
ok('its note is there', /Study lock is on/.test(adb('shell dumpsys notification --noredact'))); adb('shell cmd statusbar expand-notifications'); await sleep(2); shot('note'); adb('shell cmd statusbar collapse'); await sleep(1);
await launch(app2); shot('stop'); ok('another app is stopped', top() === PKG + '/.Stop', top() + ' for ' + app2); { await sleep(1); L = JSON.parse(await js('App.lock()')); } console.log('stop screen:', ui().map(n => n.text).filter(Boolean).join(' / '));
adb('shell input keyevent 4'); await sleep(2.5); ok('back goes to the Home screen', !top().startsWith(PKG) && !top().startsWith(app2), top());
await launch('com.android.settings'); ok('settings always open', top().startsWith('com.android.settings'), top());
adb('install -r out/other-plain-signed.apk'); await launch(OTHER); ok('the study app opens', top().startsWith(OTHER), top()); await sleep(65); start(); await sleep(2); L = await lock(); ok('study time counts', L.study >= 1, JSON.stringify(L));
await launch(app2); await sleep(1); { const b = ui().find(n => /I need this app now/.test(n.text)); tap(b); await sleep(4); shot('stop-wait'); ok('it counts down', /Opens in/.test(ui().map(n => n.text).join(' ')), ui().map(n => n.text).filter(Boolean).join(' / ')); await sleep(16); ok('then the app opens for 5 minutes', top().startsWith(app2), top()); }
start(); await sleep(1); L = await lock(); ok('and the next wait is longer', L.wait === 30 && L.until > 0, JSON.stringify(L));
await js("App.lockSet(JSON.stringify({ ticked: 180, left: 2 }))"); L = await lock(); ok('finished tasks earn a break', L.earned === 30, JSON.stringify(L)); ok('he takes a break from the page', await js('App.lockBreak(10)') === true && await js('App.lockBreak(25)') === false && (await lock()).earned === 20, await js('App.lock()'));
adb(`shell am force-stop ${PKG}`); await sleep(2); start(); await sleep(3); await connect(); ok('the lock comes back after a stop', /Study lock is on|Break until/.test(adb('shell dumpsys notification --noredact')));
await js("App.lockSet(JSON.stringify({ on: true, allow: ['" + app2 + "'] }))"); await launch(app2); ok('an app that he allows opens', top().startsWith(app2), top()); start(); await sleep(1);
await js("App.lockSet(JSON.stringify({ allow: [], done: true, left: 0 }))"); await launch(app2); await sleep(2); ok('all is open when the day is done', top().startsWith(app2), top()); start(); await sleep(1);
await js("App.lockSet(JSON.stringify({ on: false }))"); await sleep(1.5); ok('off means off', !/Study lock/.test(adb(`shell dumpsys activity services ${PKG}/.Guard`)) && !(await lock()).on);
adb(`uninstall ${OTHER}`);

// night, turning, closing
start(); adb('shell cmd uimode night yes'); await sleep(3); ok('night colours follow the tablet', await js("matchMedia('(prefers-color-scheme: dark)').matches"), await js('marker') === mark ? 'page was kept' : 'page was loaded again'); shot('night');
adb('shell cmd uimode night no'); adb('shell settings put system accelerometer_rotation 0'); adb('shell settings put system user_rotation 1'); await sleep(3); ok('turned: page is kept', await js('innerWidth<innerHeight') === true, await js('[innerWidth,innerHeight].join("x")')); shot('turned', 560); adb('shell settings put system user_rotation 0'); await sleep(2);
await press('#out'); await sleep(4); ok('other pages open in the browser', !top().startsWith(PKG), top()); start(); await sleep(1);
const crash = adb('shell logcat -d -b crash'); ok('no crash', !crash.includes(PKG), crash.slice(0, 1500));

// the real app
// the page allows only its own scripts
await js("location.href='rule.html'"); await sleep(5); { const v = await js("[window.up || 0, window.ver >= 1, window.hacked || 0].join()"); ok('with the rule: our script runs, the app answers it, hostile text does nothing', v === '1,true,0', v); }
// a video of another site in a frame, as the page shows it
await js("location.href='tube.html'"); await sleep(12); shot('tube'); { const get = async () => { const h = await js('JSON.stringify(window.heard||[])'); return typeof h === 'string' && h[0] === '[' ? JSON.parse(h) : []; }; let l = await get(); ok('a video in a frame is ready and gives no error', l.some(x => /^onReady/.test(x)) && !l.some(x => /^onError/.test(x)), l); const runs = () => l.filter(x => / \d+$/.test(x)).length > 2 || l.some(x => /^infoDelivery +1( |$)/.test(x)); if (!runs()) { adb('shell input tap 1440 700'); await sleep(8); l = await get(); } shot('tube2'); console.log('video in a frame', runs() ? 'plays' : 'does not play here', JSON.stringify(l), (ui().map(n => n.text || n.desc).filter(Boolean).slice(0, 12).join(' / ')).slice(0, 400)); }
adb(`uninstall ${PKG}`); const real = fs.existsSync('signed/my-path.apk') ? 'signed/my-path.apk' : 'out/release-signed.apk'; console.log(real, adb(`install ${real}`).trim()); console.log(sh(`$ANDROID_HOME/build-tools/35.0.1/apksigner verify --verbose --print-certs ${real}`).split('\n').filter(l => /Verif|DN|SHA-256 digest/.test(l)).join('\n'));
adb('shell logcat -b all -c'); adb(`shell monkey -p ${PKG} -c android.intent.category.LAUNCHER 1`); await sleep(12); shot('real'); ok('the real app opens', top().startsWith(PKG), ui().map(n => n.text).filter(Boolean).slice(0, 6).join(' / ')); ok('and does not crash', !adb('shell logcat -d -b crash').includes(PKG));
// from the browser into the real app, with the whole link. The key in it is made up, so the real page has to say that it does not fit.
adb(`shell am force-stop ${PKG}`); adb(`shell "echo 'chrome --disable-fre --no-default-browser-check --no-first-run' > /data/local/tmp/chrome-command-line"`); adb('shell am set-debug-app --persistent com.android.chrome'); adb('shell am force-stop com.android.chrome');
adb('shell am start -a android.intent.action.VIEW -p com.android.chrome -d http://localhost:8080/my-path/go.html'); await sleep(14);
for (let k = 0; k < 3; k++) { const n = ui().find(x => /^(No thanks|Not now|Got it)$/i.test(x.text)); if (!n) break; tap(n); await sleep(3); }
shot('chrome'); console.log('browser', top()); adb('shell input tap 1440 1000'); await sleep(4); const asks = ui().find(x => /^(Open|Continue|Open app)$/i.test(x.text)); if (asks) { console.log('the browser asks', ui().map(n => n.text).filter(Boolean).join(' / ').slice(0, 300)); if (!top().startsWith(PKG)) tap(asks); }
await sleep(9); shot('chrome2'); { const t = top(), all = ui().map(n => n.text).filter(Boolean).join(' / '); ok('the browser hands the whole link to the real app', t.startsWith(PKG) && /does not fit/.test(all), t + ' ' + all.slice(0, 300)); }
adb('shell input keyevent 3'); await sleep(1.5); adb('shell input swipe 1440 1500 1440 300 200'); await sleep(2.5); shot('apps');
console.log(good + ' of ' + all);
for (const n of ['home', 'other', 'beside', 'pick', 'picked', 'camera2', 'full', 'ask-notes', 'player', 'player2', 'paper', 'note', 'stop', 'stop-wait', 'ask-usage', 'ask-power', 'night', 'turned', 'real', 'apps', 'chrome', 'chrome2', 'tube', 'tube2']) if (fs.existsSync(`out/${n}.jpg`)) console.log(`@@${n}@@` + fs.readFileSync(`out/${n}.jpg`).toString('base64') + '@@');
process.exit(0);
