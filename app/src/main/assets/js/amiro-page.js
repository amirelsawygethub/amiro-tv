/* Amiro TV page helper. Runs in every frame. Talks to the app through the `amiroBridge` message channel. */
(function () {
  if (window.__amiro) return;
  var isTop = window.top === window;
  var ACCENT = '#00B4D8';

  function send(msg) {
    try { if (window.amiroBridge) window.amiroBridge.postMessage(JSON.stringify(msg)); } catch (e) {}
  }

  /* ---------- video detection and control ---------- */
  var played = 0, lastTime = -1, lastSent = 0;
  function videos() { return Array.prototype.slice.call(document.querySelectorAll('video')); }
  function mainVideo() {
    var vs = videos(), best = null, area = -1;
    for (var i = 0; i < vs.length; i++) {
      var v = vs[i];
      if (!v.paused) return v;
      var r = v.getBoundingClientRect(), a = r.width * r.height;
      if (a > area) { area = a; best = v; }
    }
    return best;
  }
  /* Muted autoplay (previews, ads) must not take over the screen; only playback the viewer started or can hear. */
  function userStarted(v) {
    var ua = navigator.userActivation;
    return !v.muted || !!(ua && ua.hasBeenActive);
  }
  document.addEventListener('play', function (e) {
    if (!(e.target instanceof HTMLMediaElement)) return;
    send({ type: 'started' });
    if (!userStarted(e.target)) return;
    if (!isTop) { try { window.top.postMessage({ amiro: 'started' }, '*'); } catch (x) {} }
    else pseudoFull(e.target);
  }, true);
  document.addEventListener('timeupdate', function (e) {
    var v = e.target;
    if (!(v instanceof HTMLMediaElement) || v.paused) return;
    var t = v.currentTime;
    if (lastTime >= 0) { var d = t - lastTime; if (d > 0 && d < 2) played += d; }
    lastTime = t;
    var now = Date.now();
    if (now - lastSent > 4000) { lastSent = now; send({ type: 'progress', played: played }); }
  }, true);
  document.addEventListener('seeking', function () { lastTime = -1; }, true);

  function togglePlay() {
    var v = mainVideo();
    if (v) { if (v.paused) v.play().catch(function () {}); else v.pause(); return true; }
    forwardToFrames({ amiroCmd: 'toggle' });
    return false;
  }
  function seek(s) {
    var v = mainVideo();
    if (v) { v.currentTime = Math.max(0, v.currentTime + s); return true; }
    forwardToFrames({ amiroCmd: 'seek', s: s });
    return false;
  }
  function forwardToFrames(cmd) {
    var fs = document.querySelectorAll('iframe');
    for (var i = 0; i < fs.length; i++) { try { fs[i].contentWindow.postMessage(cmd, '*'); } catch (e) {} }
  }
  window.addEventListener('message', function (e) {
    var d = e.data;
    if (!d || typeof d !== 'object') return;
    if (d.amiroCmd === 'toggle') togglePlay();
    else if (d.amiroCmd === 'seek') seek(d.s);
    else if (d.amiro === 'started' && isTop) {
      var fs = document.querySelectorAll('iframe');
      for (var i = 0; i < fs.length; i++) if (fs[i].contentWindow === e.source) { pseudoFull(fs[i]); break; }
    }
  });

  /* "Pseudo fullscreen": stretch the playing element over the page without needing a user gesture. */
  var fullEl = null, fullStyle = null;
  function pseudoFull(el) {
    if (!isTop || fullEl === el || document.fullscreenElement) return;
    exitFull();
    var r = el.getBoundingClientRect();
    if (r.width < 200 || r.height < 120) return; // tiny previews and ads stay put
    fullEl = el; fullStyle = el.getAttribute('style');
    el.setAttribute('style', (fullStyle || '') + ';position:fixed!important;left:0!important;top:0!important;width:100vw!important;height:100vh!important;max-width:none!important;max-height:none!important;z-index:2147483647!important;background:#000!important;margin:0!important;border:0!important;transform:none!important;');
    send({ type: 'full', on: true });
  }
  /* Undo our stretching only (leaves any real fullscreen alone). */
  function dropPseudo() {
    if (!fullEl) return false;
    if (fullStyle === null) fullEl.removeAttribute('style'); else fullEl.setAttribute('style', fullStyle);
    fullEl = null; fullStyle = null;
    send({ type: 'full', on: false });
    return true;
  }
  function exitFull() {
    if (document.fullscreenElement) { try { document.exitFullscreen(); } catch (e) {} }
    return dropPseudo();
  }
  /* When the player goes fullscreen itself, the TV shows it in its own fullscreen view; our stretched copy
     must not stay layered over it (that showed as a black screen with sound on the first play). */
  if (isTop) {
    document.addEventListener('fullscreenchange', function () { if (document.fullscreenElement) dropPseudo(); });
    document.addEventListener('webkitfullscreenchange', function () { if (document.webkitFullscreenElement) dropPseudo(); });
  }

  /* ---------- link-to-link navigation (top frame only) ---------- */
  var SELECTOR = 'a[href],button,[role="button"],[role="link"],[role="tab"],[role="menuitem"],[onclick],input:not([type="hidden"]),select,textarea,video,iframe,summary,[tabindex]:not([tabindex="-1"]),[class*="play"],[class*="btn"]';
  var current = null, saved = null;

  function visible(el) {
    var r = el.getBoundingClientRect();
    if (r.width < 6 || r.height < 6) return null;
    if (r.bottom < -2000 || r.top > innerHeight + 4000) return null;
    var cs = getComputedStyle(el);
    if (cs.visibility === 'hidden' || cs.display === 'none' || parseFloat(cs.opacity) === 0) return null;
    return r;
  }
  /* Streaming sites often build server and episode lists from plain elements wired up by script. Two more
     signals find those: the hand cursor sites put on anything clickable, and server/episode class names. */
  var EXTRA = '[class*="server" i],[class*="episode" i],[data-server],[data-link]';
  var SKIP = { HTML: 1, BODY: 1, SCRIPT: 1, STYLE: 1, HEAD: 1, META: 1, LINK: 1, BR: 1, OPTION: 1 };
  var MAX_SCAN = 5000;
  var pointerCache = null, observed = null;

  function pointerEls() {
    if (!document.body) return [];
    if (observed !== document.body) pointerCache = null; // the site swapped its whole page body
    if (pointerCache) return pointerCache;
    if (observed !== document.body && window.MutationObserver) {
      observed = document.body;
      new MutationObserver(function () { pointerCache = null; })
        .observe(document.body, { childList: true, subtree: true, attributes: true, attributeFilter: ['class'] });
    }
    var all = document.body.getElementsByTagName('*'), out = [], n = Math.min(all.length, MAX_SCAN);
    for (var i = 0; i < n; i++) {
      var el = all[i];
      if (SKIP[el.tagName]) continue;
      if (getComputedStyle(el).cursor !== 'pointer') continue;
      var p = el.parentElement; // the cursor is inherited: keep only the outermost element that sets it
      if (p && !SKIP[p.tagName] && getComputedStyle(p).cursor === 'pointer') continue;
      out.push(el);
    }
    return (pointerCache = out);
  }

  function candidates() {
    var out = [], seen = new Set(), extra = [];
    function consider(el, isExtra) {
      if (seen.has(el)) return;
      seen.add(el);
      if (el.parentElement && el.parentElement.closest('a[href],button') && el.tagName !== 'INPUT') return; // inner parts of a link
      var r = visible(el);
      if (!r) return;
      var c = { el: el, r: r };
      out.push(c);
      if (isExtra) extra.push(c);
    }
    var all = document.querySelectorAll(SELECTOR);
    for (var i = 0; i < all.length; i++) consider(all[i], false);
    var more = document.querySelectorAll(EXTRA);
    for (var j = 0; j < more.length; j++) consider(more[j], true);
    var ptr = pointerEls();
    for (var k = 0; k < ptr.length; k++) consider(ptr[k], true);
    if (!extra.length) return out;
    // A new-style match that holds other clickable items is a list or a card wrapper: jump to its items instead.
    var holders = new Set();
    for (var m = 0; m < out.length; m++) {
      for (var a = out[m].el.parentElement; a && a !== document.body; a = a.parentElement) {
        if (seen.has(a)) holders.add(a);
      }
    }
    return out.filter(function (c) { return extra.indexOf(c) < 0 || !holders.has(c.el); });
  }
  function highlight(el) {
    if (current && saved !== null) { current.style.outline = saved.o; current.style.outlineOffset = saved.oo; current.style.boxShadow = saved.bs; }
    current = el; saved = null;
    if (!el) return;
    saved = { o: el.style.outline, oo: el.style.outlineOffset, bs: el.style.boxShadow };
    el.style.outline = '3px solid ' + ACCENT; el.style.outlineOffset = '2px'; el.style.boxShadow = '0 0 0 6px rgba(0,180,216,.35)';
    var r = el.getBoundingClientRect();
    if (r.top < 0 || r.bottom > innerHeight || r.left < 0 || r.right > innerWidth) el.scrollIntoView({ block: 'center', inline: 'center', behavior: 'smooth' });
  }
  function firstInView(list) {
    var best = null, score = Infinity;
    for (var i = 0; i < list.length; i++) {
      var r = list[i].r;
      if (r.bottom < 0 || r.top > innerHeight) continue;
      var s = Math.max(r.top, 0) * 2 + Math.max(r.left, 0);
      if (s < score) { score = s; best = list[i].el; }
    }
    return best || (list[0] && list[0].el);
  }
  function move(dir) {
    if (fullEl) return true;
    var list = candidates();
    if (!list.length) return scrollDir(dir);
    if (!current || !document.contains(current) || !visible(current)) { highlight(firstInView(list)); return true; }
    var c = current.getBoundingClientRect(), cx = c.left + c.width / 2, cy = c.top + c.height / 2;
    var best = null, bestScore = Infinity;
    for (var i = 0; i < list.length; i++) {
      var o = list[i]; if (o.el === current || current.contains(o.el) || o.el.contains(current)) continue;
      var r = o.r, ox = r.left + r.width / 2, oy = r.top + r.height / 2, primary, secondary;
      if (dir === 'down') { if (r.top < c.bottom - 4 && oy <= cy) continue; if (oy <= cy) continue; primary = Math.max(0, r.top - c.bottom); secondary = Math.max(0, Math.max(r.left - c.right, c.left - r.right)); }
      else if (dir === 'up') { if (oy >= cy) continue; primary = Math.max(0, c.top - r.bottom); secondary = Math.max(0, Math.max(r.left - c.right, c.left - r.right)); }
      else if (dir === 'right') { if (ox <= cx) continue; primary = Math.max(0, r.left - c.right); secondary = Math.max(0, Math.max(r.top - c.bottom, c.top - r.bottom)); }
      else { if (ox >= cx) continue; primary = Math.max(0, c.left - r.right); secondary = Math.max(0, Math.max(r.top - c.bottom, c.top - r.bottom)); }
      var score = primary + secondary * 3 + (dir === 'up' || dir === 'down' ? Math.abs(ox - cx) : Math.abs(oy - cy)) * 0.1;
      if (score < bestScore) { bestScore = score; best = o.el; }
    }
    if (best && bestScore < Math.max(innerHeight, innerWidth) * 1.5) { highlight(best); return true; }
    return scrollDir(dir);
  }
  function scrollDir(dir) {
    var y = scrollY, x = scrollX, h = innerHeight * 0.6, w = innerWidth * 0.6;
    if (dir === 'down') scrollBy(0, h); else if (dir === 'up') scrollBy(0, -h); else if (dir === 'right') scrollBy(w, 0); else scrollBy(-w, 0);
    var moved = scrollY !== y || scrollX !== x;
    if (moved) { current = null; }
    return moved;
  }
  /* Page zoom (overview mode on desktop layouts) lives in visualViewport; taps are in view pixels. */
  function zoom() {
    var vv = window.visualViewport, d = window.devicePixelRatio || 1;
    return vv ? { s: vv.scale * d, ox: vv.offsetLeft, oy: vv.offsetTop } : { s: d, ox: 0, oy: 0 };
  }
  function linkOf(el) {
    var a = el && el.closest ? el.closest('a[href]') : null;
    return a && /^https?:/i.test(a.href) ? a.href : null;
  }
  /** Centre of the highlighted element in view pixels, for a real tap from the app, plus its link. */
  function clickPoint() {
    if (!current || !document.contains(current)) { var l = candidates(); if (!l.length) return null; highlight(firstInView(l)); }
    var r = current.getBoundingClientRect(), z = zoom();
    return { x: (r.left + r.width / 2 - z.ox) * z.s, y: (r.top + r.height / 2 - z.oy) * z.s, href: linkOf(current) };
  }
  /* A finger (or the remote's tap) on a link: tell the app which link, so only that link may leave the site. */
  if (isTop) {
    var reportTap = function (e) {
      if (!e.isTrusted) return;
      var href = linkOf(e.target);
      if (href) send({ type: 'tap', href: href });
    };
    document.addEventListener('pointerdown', reportTap, true);
  }
  /** The link under a point given in view pixels (pointer mode). */
  function hrefAt(x, y) {
    var z = zoom();
    return linkOf(document.elementFromPoint(x / z.s + z.ox, y / z.s + z.oy));
  }

  /* ---------- page details for Continue Watching and site tiles ---------- */
  function abs(u) { try { return u ? new URL(u, location.href).href : null; } catch (e) { return null; } }
  function meta(sel) { var m = document.querySelector(sel); return m ? (m.getAttribute('content') || m.getAttribute('href')) : null; }
  function sendMeta() {
    if (!isTop) return;
    send({
      type: 'meta',
      title: meta('meta[property="og:title"]') || document.title || '',
      image: abs(meta('meta[property="og:image"]') || meta('meta[name="twitter:image"]')),
      icon: abs(meta('link[rel="apple-touch-icon"]') || meta('link[rel="apple-touch-icon-precomposed"]') || meta('link[rel~="icon"]')),
    });
  }
  if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', sendMeta); else sendMeta();
  window.addEventListener('load', sendMeta);

  window.__amiro = {
    move: move,
    clickPoint: clickPoint,
    hrefAt: hrefAt,
    togglePlay: togglePlay,
    seek: seek,
    exitFull: exitFull,
    isFull: function () { return !!fullEl; },
    scroll: function (dx, dy) { scrollBy(dx, dy); },
    /* Read-only views for the page-script tests. */
    debug: {
      candidates: function () { return candidates().map(function (c) { return c.el; }); },
      current: function () { return current ? current.textContent.trim() : null; },
      pseudoFull: function (el) { pseudoFull(el); },
    },
  };
})();
