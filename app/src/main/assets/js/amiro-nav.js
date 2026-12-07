// Amiro TV remote navigation: a focus ring that jumps between links with the D-pad.
(function () {
  if (window.__amiro) return;
  var SEL = 'a[href], button, [role=button], [role=link], input:not([type=hidden]), select, textarea, video, summary, [tabindex]:not([tabindex="-1"]), [onclick]';
  var current = null;
  var style = document.createElement('style');
  style.textContent = '.__amiro_focus{outline:3px solid #00B4D8 !important;outline-offset:2px !important;border-radius:4px}';
  (document.head || document.documentElement).appendChild(style);

  function docs() {
    var out = [{ doc: document, dx: 0, dy: 0 }];
    var frames = document.querySelectorAll('iframe');
    for (var i = 0; i < frames.length; i++) {
      try {
        var d = frames[i].contentDocument;
        if (d) { var r = frames[i].getBoundingClientRect(); out.push({ doc: d, dx: r.left, dy: r.top }); }
      } catch (e) { /* cross-origin */ }
    }
    return out;
  }

  function visible(el) {
    var cs = (el.ownerDocument.defaultView || window).getComputedStyle(el);
    return cs.visibility !== 'hidden' && cs.display !== 'none' && parseFloat(cs.opacity || '1') > 0.05;
  }

  // The page's focusable elements, re-queried only after the page changes rather than on every press.
  var cached = null;
  new MutationObserver(function () { cached = null; })
    .observe(document.documentElement, { childList: true, subtree: true, attributes: true,
      attributeFilter: ['href', 'role', 'tabindex', 'onclick', 'type'] });
  function elementsOf(doc) {
    if (doc !== document) return doc.querySelectorAll(SEL);
    if (!cached) cached = document.querySelectorAll(SEL);
    return cached;
  }

  // Positions of every enabled focusable element with a usable size. Visibility (a costly style lookup) is
  // checked later, and only for the best-scoring few, by pick().
  function candidates() {
    var list = [];
    docs().forEach(function (d) {
      var els = elementsOf(d.doc);
      for (var i = 0; i < els.length; i++) {
        var el = els[i];
        if (el.disabled || !el.isConnected) continue;
        var r = el.getBoundingClientRect();
        if (r.width < 4 || r.height < 4) continue;
        list.push({ el: el, x: r.left + d.dx, y: r.top + d.dy, w: r.width, h: r.height });
      }
    });
    return list;
  }

  // The visible candidate with the lowest score; score() returns null to skip a candidate.
  function pick(list, score) {
    var scored = [];
    for (var i = 0; i < list.length; i++) {
      var s = score(list[i]);
      if (s !== null) scored.push({ el: list[i].el, s: s });
    }
    scored.sort(function (a, b) { return a.s - b.s; });
    for (var j = 0; j < scored.length; j++) if (visible(scored[j].el)) return scored[j].el;
    return null;
  }

  function rectOf(el) {
    var r = el.getBoundingClientRect(), dx = 0, dy = 0;
    if (el.ownerDocument !== document) {
      var frames = document.querySelectorAll('iframe');
      for (var i = 0; i < frames.length; i++) {
        try { if (frames[i].contentDocument === el.ownerDocument) { var fr = frames[i].getBoundingClientRect(); dx = fr.left; dy = fr.top; } } catch (e) {}
      }
    }
    return { x: r.left + dx, y: r.top + dy, w: r.width, h: r.height };
  }

  function setCurrent(el) {
    if (current) current.classList.remove('__amiro_focus');
    current = el;
    if (!el) return;
    el.classList.add('__amiro_focus');
    try { el.focus({ preventScroll: true }); } catch (e) {}
    el.scrollIntoView({ block: 'center', inline: 'nearest', behavior: scrollBehavior() });
  }

  // Smooth scrolling only for single presses; quick or held presses jump so the page keeps up with the remote.
  var lastMove = 0;
  function scrollBehavior() {
    var now = Date.now(), quick = now - lastMove < 300;
    lastMove = now;
    return quick ? 'auto' : 'smooth';
  }

  function firstInView() {
    var list = candidates(), H = window.innerHeight, W = window.innerWidth;
    return pick(list, function (c) {
      if (c.y + c.h < 0 || c.y > H || c.x + c.w < 0 || c.x > W) return null;
      return c.y * 3 + c.x;
    }) || pick(list, function (c) { return 0; });
  }

  function move(dir) {
    if (!current || !current.isConnected) { var f = firstInView(); setCurrent(f); return !!f; }
    var a = rectOf(current), ax = a.x + a.w / 2, ay = a.y + a.h / 2;
    var best = pick(candidates(), function (c) {
      if (c.el === current) return null;
      var cx = c.x + c.w / 2, cy = c.y + c.h / 2, primary, ortho;
      if (dir === 'right') { if (c.x < a.x + a.w - 1) return null; primary = c.x - (a.x + a.w); ortho = Math.abs(cy - ay); }
      else if (dir === 'left') { if (c.x + c.w > a.x + 1) return null; primary = a.x - (c.x + c.w); ortho = Math.abs(cy - ay); }
      else if (dir === 'down') { if (c.y < a.y + a.h - 1) return null; primary = c.y - (a.y + a.h); ortho = Math.abs(cx - ax); }
      else { if (c.y + c.h > a.y + 1) return null; primary = a.y - (c.y + c.h); ortho = Math.abs(cx - ax); }
      return Math.max(primary, 0) + ortho * 2;
    });
    if (!best) {
      if (dir === 'down') { window.scrollBy({ top: window.innerHeight * 0.6, behavior: scrollBehavior() }); return true; }
      if (dir === 'up' && window.scrollY > 0) { window.scrollBy({ top: -window.innerHeight * 0.6, behavior: scrollBehavior() }); return true; }
      return false;
    }
    setCurrent(best);
    return true;
  }

  // Screen point (device pixels relative to the WebView) of the focused element's centre, for a real tap.
  function clickPoint() {
    if (!current || !current.isConnected) return null;
    var r = rectOf(current), vv = window.visualViewport, scale = vv ? vv.scale : 1, ox = vv ? vv.offsetLeft : 0, oy = vv ? vv.offsetTop : 0;
    var dpr = window.devicePixelRatio || 1;
    return [(r.x + r.w / 2 - ox) * scale * dpr, (r.y + r.h / 2 - oy) * scale * dpr];
  }

  // A paused autoplay video can be restarted by the page or the browser's autoplay logic; clearing autoplay keeps a remote pause.
  function userPause(v) { v.autoplay = false; v.removeAttribute('autoplay'); v.pause(); }
  function userPlay(v) { var p = v.play(); if (p && p.catch) p.catch(function () {}); }

  function mainVideo() {
    var best = null, area = 0;
    docs().forEach(function (d) {
      var vs = d.doc.querySelectorAll('video');
      for (var i = 0; i < vs.length; i++) {
        var r = vs[i].getBoundingClientRect(), a = r.width * r.height + (vs[i].paused ? 0 : 1e9);
        if (!best || a > area) { area = a; best = vs[i]; }
      }
    });
    return best;
  }

  window.__amiro = {
    move: move,
    clickPoint: clickPoint,
    ready: function () { if (!current) setCurrent(firstInView()); return !!current; },
    togglePlay: function () { var v = mainVideo(); if (!v) return false; if (v.paused) userPlay(v); else userPause(v); return true; },
    play: function () { var v = mainVideo(); if (v) userPlay(v); return !!v; },
    pause: function () { var v = mainVideo(); if (v) userPause(v); return !!v; },
    seek: function (s) { var v = mainVideo(); if (!v) return false; v.currentTime = Math.max(0, v.currentTime + s); return true; },
    hasVideo: function () { return !!mainVideo(); }
  };
})();
