/*
 * Aura video zoom: the app's pinch gesture arrives here over a native port ("aura-zoom") and zooms ONLY the
 * <video> element. The page's own controls, buttons and layout stay exactly where they are.
 */
(function () {
  'use strict';
  if (window !== window.top) { return; }

  var target = null;
  var active = false;

  function pickVideo() {
    var all = Array.prototype.slice.call(document.querySelectorAll('video'));
    var visible = all.filter(function (v) { return v.offsetWidth > 0 && v.offsetHeight > 0; });
    var playing = visible.filter(function (v) { return !v.paused && !v.ended; });
    var pool = playing.length ? playing : visible;
    pool.sort(function (a, b) { return (b.offsetWidth * b.offsetHeight) - (a.offsetWidth * a.offsetHeight); });
    return pool[0] || null;
  }

  function reset() {
    if (target) {
      target.style.removeProperty('transform');
      target.style.removeProperty('transform-origin');
    }
    target = null;
    active = false;
  }

  function clampPercent(value) {
    return Math.min(100, Math.max(0, value));
  }

  function apply(scale, fx, fy) {
    if (!(scale > 1.01)) { reset(); return; }
    if (!active || !target || !target.isConnected) {
      var video = pickVideo();
      if (!video) { return; }
      var rect = video.getBoundingClientRect();
      var px = fx * window.innerWidth;
      var py = fy * window.innerHeight;
      var ox = rect.width ? clampPercent((px - rect.left) / rect.width * 100) : 50;
      var oy = rect.height ? clampPercent((py - rect.top) / rect.height * 100) : 50;
      target = video;
      active = true;
      target.style.setProperty('transform-origin', ox + '% ' + oy + '%', 'important');
    }
    target.style.setProperty('transform', 'scale(' + scale + ')', 'important');
  }

  try {
    var port = browser.runtime.connectNative('aura-zoom');
    port.onMessage.addListener(function (message) {
      if (message && message.type === 'videoZoom') {
        apply(Number(message.scale) || 1, Number(message.x) || 0.5, Number(message.y) || 0.5);
      }
    });
    port.onDisconnect.addListener(function () { port = null; });
  } catch (e) { /* no native port available */ }

  document.addEventListener('fullscreenchange', function () {
    if (!document.fullscreenElement) { reset(); }
  });
})();
