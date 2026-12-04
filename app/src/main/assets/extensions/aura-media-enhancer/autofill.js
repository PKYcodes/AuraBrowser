/*
 * Aura Password Autofill content script: receives credentials over native port "aura-autofill"
 * and fills visible login inputs using React/Vue-compatible native value setters.
 */
(function () {
  'use strict';

  function setNativeValue(el, value) {
    var proto = Object.getPrototypeOf(el);
    var desc = Object.getOwnPropertyDescriptor(proto, 'value') ||
      Object.getOwnPropertyDescriptor(HTMLInputElement.prototype, 'value');
    if (desc && desc.set) {
      desc.set.call(el, value);
    } else {
      el.value = value;
    }
    el.dispatchEvent(new Event('input', { bubbles: true }));
    el.dispatchEvent(new Event('change', { bubbles: true }));
  }

  function isVisible(el) {
    if (!el) return false;
    var style = window.getComputedStyle(el);
    return style.display !== 'none' && style.visibility !== 'hidden' && el.offsetWidth > 0 && el.offsetHeight > 0;
  }

  function fillLogin(username, password) {
    var inputs = Array.prototype.slice.call(document.querySelectorAll('input'));
    var visible = inputs.filter(function (i) { return !i.disabled && !i.readOnly && isVisible(i); });

    var passInput = visible.filter(function (i) { return (i.type || '').toLowerCase() === 'password'; })[0] || null;
    var userInput = visible.filter(function (i) {
      var t = (i.type || '').toLowerCase();
      var n = ((i.name || '') + ' ' + (i.id || '') + ' ' + (i.autocomplete || '') + ' ' + (i.placeholder || '')).toLowerCase();
      return t === 'email' || ((t === 'text' || t === 'tel') && /email|user|login|account|phone|identifier/.test(n));
    })[0] || null;

    if (!userInput && passInput) {
      var idx = visible.indexOf(passInput);
      for (var k = idx - 1; k >= 0; k--) {
        var t2 = (visible[k].type || '').toLowerCase();
        if (t2 === 'text' || t2 === 'email' || t2 === 'tel') {
          userInput = visible[k];
          break;
        }
      }
    }

    if (userInput && username) {
      userInput.focus();
      setNativeValue(userInput, username);
    }
    if (passInput && password) {
      passInput.focus();
      setNativeValue(passInput, password);
    }
  }

  try {
    var port = browser.runtime.connectNative('aura-autofill');
    port.onMessage.addListener(function (message) {
      if (message && message.type === 'fill') {
        fillLogin(String(message.username || ''), String(message.password || ''));
      }
    });
    port.onDisconnect.addListener(function () { port = null; });
  } catch (e) { /* no native port */ }
})();
