package com.kienhoang.dualsubreplay.ui

/**
 * YouTube plays a video at 2x while a finger holds its player ("press and hold"), which fights the
 * brightness and volume swipes that keep the finger on the video (owner request 2026-12-11). The
 * app does not offer that gesture: this page script, installed before the player loads, remembers
 * the speed when a finger presses the player and keeps the page from changing it for the length of
 * the press, so the hold finds the speed as it was. Nothing else changes: YouTube's own speed menu
 * is a tap, whose click lands after the finger lifts, and the app's slow replay, skip silence and
 * assistant speed writes pass outside a press.
 */
internal val WEB_PRESS_HOLD_SPEED_GUARD_SCRIPT: String =
    """
    (function() {
      const host = window.location.hostname.toLowerCase().replace(/\.$/, '');
      if (window.location.protocol !== 'https:' ||
          !(host === 'youtube.com' || host.endsWith('.youtube.com'))) return false;
      const key = '__dualSubPressHoldSpeed';
      let guard = window[key];
      if (!guard) guard = window[key] = { installed: false, until: 0, rate: null };
      if (guard.installed) return true;
      guard.installed = true;
      // Longer than YouTube's press and hold delay, and short enough that a lost finger end
      // (the app takes swipes over, so the page never sees that lift) cannot lock the speed for long.
      const guardMs = 2000;
      const active = function() { return performance.now() < guard.until; };
      const descriptor = Object.getOwnPropertyDescriptor(HTMLMediaElement.prototype, 'playbackRate');
      if (!descriptor || !descriptor.get || !descriptor.set) return false;
      Object.defineProperty(HTMLMediaElement.prototype, 'playbackRate', {
        configurable: true,
        enumerable: descriptor.enumerable,
        get: function() { return descriptor.get.call(this); },
        set: function(value) {
          // The player's press and hold is not the app's gesture: it must not change the speed.
          if (active()) return;
          descriptor.set.call(this, value);
        }
      });
      document.addEventListener('touchstart', function() {
        // Any touch on the page: the mobile web player arms its hold from its own control layer,
        // which is not inside the video's container, and a touch elsewhere lasts too short to matter.
        const video = document.querySelector('video');
        const rate = video && video.playbackRate;
        if (typeof rate === 'number' && rate > 0) guard.rate = rate;
        guard.until = performance.now() + guardMs;
      }, true);
      // A real lift ends the press. A touchcancel does not: that is the app taking a swipe over,
      // and the finger stays on the video, so the wait above has to cover the hold.
      document.addEventListener('touchend', function() {
        guard.until = 0;
      }, true);
      // A speed that still lands (a saved setter, an ad switch) goes back to the speed before the press.
      document.addEventListener('ratechange', function(event) {
        const video = event.target;
        const rate = guard.rate;
        if (!active() || !video || typeof rate !== 'number' || !(rate > 0) || video.playbackRate === rate) return;
        descriptor.set.call(video, rate);
      }, true);
      // The 2x badge belongs to the same gesture; the app does not show it either.
      const style = document.createElement('style');
      style.textContent = '.ytp-speedmaster-overlay { display: none !important; }';
      const addStyle = function() {
        const root = document.head || document.documentElement;
        if (!root) return false;
        if (!style.isConnected) root.appendChild(style);
        return true;
      };
      if (!addStyle()) document.addEventListener('DOMContentLoaded', addStyle, { once: true });
      return true;
    })();
    """.trimIndent()
