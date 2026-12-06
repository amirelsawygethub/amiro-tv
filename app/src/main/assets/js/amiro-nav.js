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

  function visible(el, r) {
    if (r.width < 4 || r.height < 4) return false;
    var cs = (el.ownerDocument.defaultView || window).getComputedStyle(el);
    return cs.visibility !== 'hidden' && cs.display !== 'none' && parseFloat(cs.opacity || '1') > 0.05;
  }

  function candidates() {
    var list = [];
    docs().forEach(function (d) {
      var els = d.doc.querySelectorAll(SEL);
      for (var i = 0; i < els.length; i++) {
        var el = els[i];
        if (el.disabled) continue;
        var r = el.getBoundingClientRect();
        if (!visible(el, r)) continue;
        list.push({ el: el, x: r.left + d.dx, y: r.top + d.dy, w: r.width, h: r.height });
      }
    });
    return list;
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
    el.scrollIntoView({ block: 'center', inline: 'nearest', behavior: 'smooth' });
  }

  function firstInView() {
    var list = candidates(), H = window.innerHeight, W = window.innerWidth, best = null, bestScore = Infinity;
    list.forEach(function (c) {
      if (c.y + c.h < 0 || c.y > H || c.x + c.w < 0 || c.x > W) return;
      var s = c.y * 3 + c.x;
      if (s < bestScore) { bestScore = s; best = c.el; }
    });
    return best || (list[0] && list[0].el) || null;
  }

  function move(dir) {
    if (!current || !current.isConnected) { var f = firstInView(); setCurrent(f); return !!f; }
    var a = rectOf(current), ax = a.x + a.w / 2, ay = a.y + a.h / 2, best = null, bestScore = Infinity;
    candidates().forEach(function (c) {
      if (c.el === current) return;
      var cx = c.x + c.w / 2, cy = c.y + c.h / 2, primary, ortho;
      if (dir === 'right') { if (c.x < a.x + a.w - 1) return; primary = c.x - (a.x + a.w); ortho = Math.abs(cy - ay); }
      else if (dir === 'left') { if (c.x + c.w > a.x + 1) return; primary = a.x - (c.x + c.w); ortho = Math.abs(cy - ay); }
      else if (dir === 'down') { if (c.y < a.y + a.h - 1) return; primary = c.y - (a.y + a.h); ortho = Math.abs(cx - ax); }
      else { if (c.y + c.h > a.y + 1) return; primary = a.y - (c.y + c.h); ortho = Math.abs(cx - ax); }
      var score = Math.max(primary, 0) + ortho * 2;
      if (score < bestScore) { bestScore = score; best = c.el; }
    });
    if (!best) {
      if (dir === 'down') { window.scrollBy({ top: window.innerHeight * 0.6, behavior: 'smooth' }); return true; }
      if (dir === 'up' && window.scrollY > 0) { window.scrollBy({ top: -window.innerHeight * 0.6, behavior: 'smooth' }); return true; }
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
  function userPlay(v) { window.__amiroPlay = 'called'; var p = v.play(); if (p && p.then) p.then(function () { window.__amiroPlay = 'ok:' + v.paused; }, function (e) { window.__amiroPlay = 'err:' + e; }); }

  function logMedia() {
    var vs = document.querySelectorAll('video');
    for (var i = 0; i < vs.length; i++) if (!vs[i].__amiroLog) {
      vs[i].__amiroLog = true;
      ['play', 'pause', 'emptied', 'loadstart'].forEach(function (n) { vs[i].addEventListener(n, function () { window.__amiroEv = (window.__amiroEv || '') + n + '@' + Math.round(performance.now()) + ' '; }); });
    }
  }
  logMedia(); setInterval(logMedia, 1000);

  function mainVideo() {
    var best = null, area = 0;
    docs().forEach(function (d) {
      var vs = d.doc.querySelectorAll('video');
      for (var i = 0; i < vs.length; i++) {
        var r = vs[i].getBoundingClientRect(), a = r.width * r.height + (vs[i].paused ? 0 : 1e9);
        if (a > area) { area = a; best = vs[i]; }
      }
    });
    return best;
  }

  window.__amiro = {
    move: move,
    clickPoint: clickPoint,
    ready: function () { if (!current) setCurrent(firstInView()); return !!current; },
    togglePlay: function () { var v = mainVideo(); window.__amiroEv = (window.__amiroEv || '') + 'T' + (v ? (v.paused ? 'p' : 'r') : 'x') + '@' + Math.round(performance.now()) + ' '; if (!v) return false; if (v.paused) userPlay(v); else userPause(v); return true; },
    play: function () { var v = mainVideo(); if (v) userPlay(v); return !!v; },
    pause: function () { var v = mainVideo(); if (v) userPause(v); return !!v; },
    seek: function (s) { var v = mainVideo(); if (!v) return false; v.currentTime = Math.max(0, v.currentTime + s); return true; },
    hasVideo: function () { return !!mainVideo(); }
  };
})();
