// Runs app/src/main/assets/js/amiro-page.js in real Chromium against pages shaped like streaming sites,
// and checks that the remote's link jumping reaches their server and episode lists.
// Run: node tools/page-script-test/page-script.test.mjs
import { createRequire } from 'node:module';
import { fileURLToPath } from 'node:url';
import path from 'node:path';
import assert from 'node:assert/strict';

const require = createRequire(import.meta.url);
const { chromium } = require('playwright');
const here = path.dirname(fileURLToPath(import.meta.url));
const script = path.resolve(here, '../../app/src/main/assets/js/amiro-page.js');

const SITE = `<!doctype html><html><head><style>
  body{margin:0;font:16px sans-serif} .srv{display:inline-block;padding:10px 20px;margin:4px;cursor:pointer;background:#333;color:#fff}
  .episode-card{display:inline-block;width:160px;height:90px;margin:6px;background:#555}
  .row{padding:10px}
</style></head><body>
  <div class="row"><a href="/home">Home</a></div>
  <div class="row"><ul class="servers" style="list-style:none;margin:0;padding:0">
    <li class="srv" data-id="1"><span>Server 1</span></li><li class="srv" data-id="2"><span>Server 2</span></li><li class="srv" data-id="3"><span>Server 3</span></li>
  </ul></div>
  <div class="row"><div class="episode-card">Ep 1</div><div class="episode-card">Ep 2</div></div>
  <div class="row"><div>Plain text</div></div>
  <script>
    window.chosen = null;
    document.querySelectorAll('.srv').forEach(function (li) { li.addEventListener('click', function () { window.chosen = li.dataset.id; }); });
  </script>
</body></html>`;

const browser = await chromium.launch();
const page = await browser.newPage({ viewport: { width: 1280, height: 720 } });
let failures = 0;
async function test(name, fn) {
  try { await fn(); console.log('PASS', name); } catch (e) { failures++; console.log('FAIL', name, '\n ', e.message); }
}
async function load(html) {
  await page.goto('about:blank'); // a fresh window, as on a real page load
  await page.setContent(html);
  await page.addScriptTag({ path: script });
}
const texts = () => page.evaluate(() => window.__amiro.debug.candidates().map((el) => el.textContent.trim()));
const current = () => page.evaluate(() => window.__amiro.debug.current());

await test('server list items built without links are reachable', async () => {
  await load(SITE);
  const t = await texts();
  for (const want of ['Home', 'Server 1', 'Server 2', 'Server 3']) assert.ok(t.includes(want), `missing ${want} in ${JSON.stringify(t)}`);
});

await test('episode cards are reachable', async () => {
  await load(SITE);
  const t = await texts();
  assert.ok(t.includes('Ep 1') && t.includes('Ep 2'), JSON.stringify(t));
});

await test('no duplicates for inner parts, no whole-list container, no plain text', async () => {
  await load(SITE);
  const t = await texts();
  assert.equal(t.filter((x) => x === 'Server 1').length, 1, JSON.stringify(t));
  assert.ok(!t.some((x) => x.startsWith('Server 1') && x.includes('Server 2')), 'container highlighted: ' + JSON.stringify(t));
  assert.ok(!t.includes('Plain text'), JSON.stringify(t));
});

await test('arrows move along the server row and OK picks that server', async () => {
  await load(SITE);
  await page.evaluate(() => window.__amiro.move('down')); // first press highlights the first item (Home)
  await page.evaluate(() => window.__amiro.move('down')); // to Server 1
  assert.equal(await current(), 'Server 1');
  await page.evaluate(() => window.__amiro.move('right'));
  assert.equal(await current(), 'Server 2');
  const p = await page.evaluate(() => window.__amiro.clickPoint());
  await page.mouse.click(p.x, p.y);
  assert.equal(await page.evaluate(() => window.chosen), '2');
});

await test('a frame and a caption show where the remote is and name the item', async () => {
  await load(SITE);
  await page.evaluate(() => window.__amiro.move('down'));
  await page.evaluate(() => window.__amiro.move('down'));
  assert.equal(await page.evaluate(() => window.__amiro.debug.caption()), 'Server 1');
  const ring = await page.evaluate(() => window.__amiro.debug.ring());
  const box = await page.evaluate(() => { const r = document.querySelector('.srv').getBoundingClientRect(); return { x: r.left, y: r.top, w: r.width, h: r.height }; });
  assert.ok(ring && ring.x <= box.x && ring.y <= box.y && ring.x + ring.w >= box.x + box.w && ring.y + ring.h >= box.y + box.h,
    `frame ${JSON.stringify(ring)} does not surround ${JSON.stringify(box)}`);
  await page.evaluate(() => window.__amiro.move('right'));
  assert.equal(await page.evaluate(() => window.__amiro.debug.caption()), 'Server 2');
  const style = await page.evaluate(() => document.querySelectorAll('.srv')[1].getAttribute('style'));
  assert.equal(style, null, 'site element was restyled: ' + style);
});

await test('names come from labels, titles and pictures when there is no text', async () => {
  await load(`<!doctype html><html><body>
    <button id="a" aria-label="Search"><svg width="20" height="20"></svg></button>
    <a id="b" href="/movie/the-long-road"><img alt="The Long Road poster" src="data:image/gif;base64,R0lGODlhAQABAAAAACw="></a>
    <a id="c" href="https://example.com/series/blue-river-2"><span style="display:inline-block;width:50px;height:50px"></span></a>
    <input id="d" placeholder="Type a name">
  </body></html>`);
  const names = await page.evaluate(() => ['a', 'b', 'c', 'd'].map((id) => window.__amiro.debug.label(document.getElementById(id))));
  assert.deepEqual(names, ['Search', 'The Long Road poster', 'blue river 2', 'Type a name']);
});

await test('pointer mode frames and names the item under the pointer', async () => {
  await load(SITE);
  const p = await page.evaluate(() => { const r = document.querySelectorAll('.srv')[2].getBoundingClientRect(); return { x: r.left + 5, y: r.top + 5 }; });
  const dpr = await page.evaluate(() => devicePixelRatio);
  assert.equal(await page.evaluate(([x, y]) => window.__amiro.hoverAt(x, y), [p.x * dpr, p.y * dpr]), true);
  assert.equal(await page.evaluate(() => window.__amiro.debug.caption()), 'Server 3');
  assert.equal(await page.evaluate(() => window.__amiro.hoverAt(1270 * devicePixelRatio, 700 * devicePixelRatio)), false);
  assert.equal(await page.evaluate(() => window.__amiro.debug.ring()), null);
});

await test('the frame and caption hide when a video fills the screen', async () => {
  await load(SITE.replace('</body>', '<div id="player" style="width:640px;height:360px;background:#123"></div></body>'));
  await page.evaluate(() => window.__amiro.move('down'));
  assert.ok(await page.evaluate(() => window.__amiro.debug.caption()));
  await page.evaluate(() => window.__amiro.debug.pseudoFull(document.getElementById('player')));
  assert.equal(await page.evaluate(() => window.__amiro.debug.ring()), null);
  assert.equal(await page.evaluate(() => window.__amiro.debug.caption()), null);
});

await test('finding clickable items stays fast on a large page', async () => {
  const many = Array.from({ length: 3000 }, (_, i) => `<div class="${i % 10 === 0 ? 'srv' : 'x'}">item ${i}</div>`).join('');
  await load(SITE.replace('</body>', many + '</body>'));
  const ms = await page.evaluate(() => { const t = performance.now(); window.__amiro.debug.candidates(); return performance.now() - t; }); // first press: nothing cached
  console.log(`   candidates() on ~3000 elements: ${ms.toFixed(1)} ms per press`);
  assert.ok(ms < 60, `too slow: ${ms} ms`);
});

await test('player fullscreen takes over from Amiro pseudo-fullscreen (no black layer left on top)', async () => {
  await load(`<!doctype html><html><body style="margin:0">
    <div id="player" style="width:640px;height:360px;background:#123" onclick="this.requestFullscreen()"></div>
  </body></html>`);
  await page.evaluate(() => window.__amiro.debug.pseudoFull(document.getElementById('player')));
  assert.equal(await page.evaluate(() => window.__amiro.isFull()), true);
  await page.click('#player'); // the player asks for real fullscreen on a click (a user gesture)
  await page.waitForFunction(() => !!document.fullscreenElement);
  await page.waitForFunction(() => !window.__amiro.isFull());
  const style = await page.evaluate(() => document.getElementById('player').getAttribute('style') || '');
  assert.ok(!style.includes('position:fixed'), 'Amiro styles still applied: ' + style);
  assert.equal(await page.evaluate(() => !!document.fullscreenElement), true, 'player fullscreen must stay on');
});

await test('a press on a large page stays fast and skips hidden items', async () => {
  const many = Array.from({ length: 3000 }, (_, i) => `<a href="/x${i}" style="display:inline-block;width:80px;height:20px">L${i}</a>`).join('');
  await load(SITE.replace('<div class="row"><a href="/home">Home</a></div>',
    '<div class="row"><a href="/hidden" style="visibility:hidden">Hidden</a><a href="/home">Home</a></div>').replace('</body>', many + '</body>'));
  await page.evaluate(() => window.__amiro.move('down'));
  assert.equal(await current(), 'Home');
  const ms = await page.evaluate(() => { const t = performance.now(); for (let i = 0; i < 10; i++) window.__amiro.move(i % 2 ? 'left' : 'right'); return (performance.now() - t) / 10; });
  console.log(`   move() on ~3000 links: ${ms.toFixed(1)} ms per press`);
  assert.ok(ms < 60, `too slow: ${ms} ms`);
});

await test('reports the classes and ids on the page, then new ones as they appear', async () => {
  await page.goto('about:blank');
  await page.addInitScript(() => { window.__sent = []; window.amiroBridge = { postMessage: (m) => window.__sent.push(JSON.parse(m)) }; });
  await page.goto('data:text/html,<div class="ad-box" id="top">x</div><p class="a b">y</p>');
  await page.addScriptTag({ path: script });
  await page.waitForFunction(() => window.__sent.some((m) => m.type === 'tokens'));
  let tokens = await page.evaluate(() => window.__sent.filter((m) => m.type === 'tokens').map((m) => m.t).join(' ').split(' '));
  for (const want of ['.ad-box', '#top', '.a', '.b']) assert.ok(tokens.includes(want), `missing ${want}: ${tokens}`);
  await page.evaluate(() => { const d = document.createElement('div'); d.className = 'late-ad'; document.body.appendChild(d); });
  await page.waitForFunction(() => window.__sent.some((m) => m.type === 'tokens' && m.t.split(' ').includes('.late-ad')));
  const before = await page.evaluate(() => window.__sent.length);
  await page.evaluate(() => window.__amiro.resendTokens());
  tokens = await page.evaluate((n) => window.__sent.slice(n).map((m) => m.t).join(' ').split(' '), before);
  assert.ok(tokens.includes('.ad-box') && tokens.includes('.late-ad'), 'resend misses tokens: ' + tokens);
});

await browser.close();
if (failures) { console.log(`${failures} failed`); process.exit(1); }
console.log('all passed');
