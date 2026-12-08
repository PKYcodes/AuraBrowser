/*
 * Aura Media, Background Play, PiP & YouTube Ad-Skip Enhancer (v2.1)
 */
(function () {
  'use strict';

  var DEFAULTS = { backgroundPlay: true, hideShorts: false };
  var VISIBILITY_PROPS = {
    hidden: false,
    webkitHidden: false,
    visibilityState: 'visible',
    webkitVisibilityState: 'visible'
  };

  var backgroundPlay = DEFAULTS.backgroundPlay;
  var pipActive = false;
  var guardResumeUntil = 0;
  var lastPlayingVideo = null;

  function swallowVisibilityEvent(event) {
    if (backgroundPlay || pipActive) {
      guardResumeUntil = Date.now() + 2000;
      event.stopImmediatePropagation();
      event.preventDefault();
    }
  }

  function swallowWindowBlur(event) {
    if ((backgroundPlay || pipActive) && (event.target === window || event.target === document)) {
      guardResumeUntil = Date.now() + 2000;
      event.stopImmediatePropagation();
    }
  }

  function overrideVisibility(enabled) {
    var page = window.wrappedJSObject;
    if (!page || !page.document) return;
    var doc = page.document;
    try {
      if (enabled) {
        Object.defineProperty(doc, 'hasFocus', {
          configurable: true,
          value: exportFunction(function () { return true; }, page)
        });
      } else {
        delete doc.hasFocus;
      }
    } catch (e) {}
    Object.keys(VISIBILITY_PROPS).forEach(function (prop) {
      try {
        if (enabled) {
          var value = VISIBILITY_PROPS[prop];
          Object.defineProperty(doc, prop, {
            configurable: true,
            get: exportFunction(function () { return value; }, page)
          });
        } else {
          delete doc[prop];
        }
      } catch (e) {}
    });
  }

  function applyConfig(config) {
    var merged = Object.assign({}, DEFAULTS, config || {});
    backgroundPlay = !!merged.backgroundPlay;
    overrideVisibility(backgroundPlay);
    if (document.documentElement) {
      document.documentElement.setAttribute('data-aura-hide-shorts', merged.hideShorts ? '1' : '0');
    }
  }

  ['visibilitychange', 'webkitvisibilitychange', 'mozvisibilitychange', 'pagehide', 'freeze'].forEach(function (name) {
    document.addEventListener(name, swallowVisibilityEvent, true);
    window.addEventListener(name, swallowVisibilityEvent, true);
  });
  ['blur', 'focusout'].forEach(function (name) {
    window.addEventListener(name, swallowWindowBlur, true);
    document.addEventListener(name, swallowWindowBlur, true);
  });

  // Track active playing video and auto-resume if site JS pauses it during PiP resize or background transition
  document.addEventListener('play', function (ev) {
    if (ev.target && ev.target.tagName === 'VIDEO') {
      lastPlayingVideo = ev.target;
      reportVideoSize(ev.target);
    }
  }, true);

  document.addEventListener('pause', function (ev) {
    var v = ev.target;
    if (!v || v.tagName !== 'VIDEO' || v.ended) return;
    if ((pipActive || backgroundPlay) && Date.now() < guardResumeUntil) {
      setTimeout(function () {
        if (v.paused && !v.ended) {
          var p = v.play();
          if (p && p.catch) p.catch(function () {});
        }
      }, 120);
    }
  }, true);

  /* ---- Picture-in-Picture support (top frame only) ---- */
  var port = null;

  function isVisible(video) {
    return video && video.offsetWidth > 0 && video.offsetHeight > 0 &&
      window.getComputedStyle(video).display !== 'none';
  }

  function playingVideo() {
    var videos = Array.prototype.slice.call(document.querySelectorAll('video'));
    var active = videos.filter(function (v) { return !v.paused && !v.ended && v.readyState > 0; })[0];
    if (active) return active;
    if (lastPlayingVideo && lastPlayingVideo.isConnected) return lastPlayingVideo;
    var visible = videos.filter(isVisible);
    visible.sort(function (a, b) { return (b.offsetWidth * b.offsetHeight) - (a.offsetWidth * a.offsetHeight); });
    return visible[0] || videos[0] || null;
  }

  function setPipLayout(enabled) {
    pipActive = !!enabled;
    var root = document.documentElement;
    Array.prototype.forEach.call(document.querySelectorAll('video.aura-pip-video'), function (v) {
      v.classList.remove('aura-pip-video');
    });
    if (!enabled) {
      root.classList.remove('aura-pip');
      return;
    }
    guardResumeUntil = Date.now() + 2500;
    var video = playingVideo();
    if (video) {
      video.classList.add('aura-pip-video');
      root.classList.add('aura-pip');
      reportVideoSize(video);
      if (video.paused && !video.ended) {
        var p = video.play();
        if (p && p.catch) p.catch(function () {});
      }
    }
  }

  function reportVideoSize(video) {
    if (port && video) {
      try {
        port.postMessage({
          type: 'videoSize',
          width: video.videoWidth || 16,
          height: video.videoHeight || 9,
          visible: isVisible(video)
        });
      } catch (e) {}
    }
  }

  if (window === window.top) {
    try {
      port = browser.runtime.connectNative('aura');
      port.onMessage.addListener(function (message) {
        if (!message) return;
        if (message.type === 'pipLayout') {
          setPipLayout(!!message.enabled);
        } else if (message.type === 'resumeMedia') {
          guardResumeUntil = Date.now() + 2000;
          var v = playingVideo();
          if (v && v.paused && !v.ended) {
            var p = v.play();
            if (p && p.catch) p.catch(function () {});
          }
        } else if (message.type === 'configUpdate') {
          applyConfig(message);
        }
      });
      port.onDisconnect.addListener(function () { port = null; });
    } catch (e) {
      port = null;
    }

    ['loadedmetadata', 'resize', 'playing'].forEach(function (name) {
      document.addEventListener(name, function (event) {
        if (event.target && event.target.tagName === 'VIDEO') {
          reportVideoSize(event.target);
        }
      }, true);
    });
  }

  /* ---- YouTube Ad Auto-Skipper & "Continue watching?" dismiss ---- */
  var isYouTube = /(^|\.)youtube\.com$|youtu\.be$/i.test(location.hostname || '');
  if (isYouTube) {
    var PROMPT_TEXT = /continue watching|still watching|video paused|are you still there/i;
    var CONFIRM_BUTTON = /^\s*(yes|continue|continue watching|resume|ok|confirm)/i;

    function skipYouTubeAds() {
      try {
        var player = document.querySelector('#movie_player, .html5-video-player');
        if (player && (player.classList.contains('ad-showing') || player.classList.contains('ad-interrupting'))) {
          var v = player.querySelector('video');
          if (v) {
            v.muted = true;
            if (isFinite(v.duration) && v.duration > 0 && v.currentTime < v.duration - 0.1) {
              v.currentTime = v.duration;
            }
            v.playbackRate = 16;
          }
          var skipBtns = document.querySelectorAll(
            '.ytp-skip-ad-button, .ytp-ad-skip-button, .ytp-ad-skip-button-modern, button[class*="skip"]'
          );
          for (var i = 0; i < skipBtns.length; i++) {
            skipBtns[i].click();
          }
        }
      } catch (e) {}
    }

    function refreshActivity() {
      if (!backgroundPlay) return;
      try { window.wrappedJSObject._lact = Date.now(); } catch (e) {}
    }

    function dismissContinuePrompt() {
      if (!backgroundPlay) return;
      var containers = document.querySelectorAll(
        'yt-confirm-dialog-renderer, ytm-confirm-dialog-renderer, tp-yt-paper-dialog, [role="dialog"]'
      );
      for (var i = 0; i < containers.length; i++) {
        if (!PROMPT_TEXT.test(containers[i].textContent || '')) continue;
        var btns = containers[i].querySelectorAll('button, [role="button"]');
        for (var j = 0; j < btns.length; j++) {
          if (CONFIRM_BUTTON.test(btns[j].textContent || '')) {
            btns[j].click();
            var v = playingVideo();
            if (v && v.paused) { var r = v.play(); if (r && r.catch) r.catch(function () {}); }
            return;
          }
        }
      }
    }

    setInterval(skipYouTubeAds, 500);
    setInterval(refreshActivity, 30000);
    setInterval(dismissContinuePrompt, 3000);
  }

  applyConfig(DEFAULTS);
  try {
    browser.runtime.sendNativeMessage('aura', { type: 'getConfig' }).then(applyConfig, function () {
      applyConfig(DEFAULTS);
    });
  } catch (e) {
    applyConfig(DEFAULTS);
  }
})();
