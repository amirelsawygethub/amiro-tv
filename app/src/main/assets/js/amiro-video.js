// Amiro TV video hooks: reports playback time and page metadata, goes fullscreen when a video starts.
(function () {
  if (window.__amiroVideo || !window.AmiroBridge) return;
  window.__amiroVideo = true;
  function meta(p) { var m = document.querySelector('meta[property="' + p + '"],meta[name="' + p + '"]'); return m ? m.getAttribute('content') : null; }
  try { AmiroBridge.onMeta(meta('og:title') || document.title || '', meta('og:image') || ''); } catch (e) {}
  var played = 0;
  function playing() {
    var vs = document.querySelectorAll('video');
    for (var i = 0; i < vs.length; i++) if (!vs[i].paused && !vs[i].ended && vs[i].readyState > 2) return vs[i];
    return null;
  }
  setInterval(function () {
    if (!playing()) return;
    played++;
    if (played % 5 === 0) { try { AmiroBridge.onVideoPlaying(played); } catch (e) {} }
  }, 1000);
  function hook(v) {
    if (v.__amiroHooked) return;
    v.__amiroHooked = true;
    v.addEventListener('play', function () {
      try { AmiroBridge.onVideoStarted(); } catch (e) {}
      if (!document.fullscreenElement && v.requestFullscreen && v.getBoundingClientRect().width > 200) {
        v.requestFullscreen().catch(function () {});
      }
    });
  }
  function scan() { var vs = document.querySelectorAll('video'); for (var i = 0; i < vs.length; i++) hook(vs[i]); }
  scan();
  var scanTimer = 0;
  function scanSoon() { if (!scanTimer) scanTimer = setTimeout(function () { scanTimer = 0; scan(); }, 250); }
  new MutationObserver(scanSoon).observe(document.documentElement, { childList: true, subtree: true });
})();
