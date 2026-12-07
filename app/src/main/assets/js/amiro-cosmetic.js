// Amiro TV ad hiding: reports the classes and ids used on the page so only the matching generic hiding rules are
// added, instead of thousands of rules on every page. New elements are reported in batches as the page changes.
(function () {
  if (window.__amiroCosmetic || !window.AmiroBridge || !AmiroBridge.onCosmeticTokens) return;
  window.__amiroCosmetic = true;
  var seen = Object.create(null), pending = [], timer = 0;
  function add(t) { if (!seen[t]) { seen[t] = 1; pending.push(t); } }
  function scanEl(el) {
    var id = el.id;
    if (id && typeof id === 'string' && id.indexOf(' ') < 0) add('#' + id);
    var cl = el.classList;
    if (cl) for (var i = 0; i < cl.length; i++) add('.' + cl[i]);
  }
  function scanTree(root) {
    if (!root || root.nodeType !== 1) return;
    scanEl(root);
    var els = root.querySelectorAll('[id],[class]');
    for (var i = 0; i < els.length; i++) scanEl(els[i]);
  }
  function flush() {
    timer = 0;
    if (!pending.length) return;
    var batch = pending;
    pending = [];
    try { AmiroBridge.onCosmeticTokens(location.hostname, batch.join(' ')); } catch (e) {}
  }
  scanTree(document.documentElement);
  flush();
  new MutationObserver(function (muts) {
    for (var i = 0; i < muts.length; i++) {
      var m = muts[i];
      if (m.type === 'attributes') { if (m.target.nodeType === 1) scanEl(m.target); continue; }
      for (var j = 0; j < m.addedNodes.length; j++) scanTree(m.addedNodes[j]);
    }
    if (pending.length && !timer) timer = setTimeout(flush, 400);
  }).observe(document.documentElement, { childList: true, subtree: true, attributes: true, attributeFilter: ['class', 'id'] });
})();
