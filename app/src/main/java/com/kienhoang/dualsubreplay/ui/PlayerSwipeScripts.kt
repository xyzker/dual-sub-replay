package com.kienhoang.dualsubreplay.ui

import android.webkit.WebView

/**
 * YouTube plays a video at 2x while a finger holds its player (press and hold). A brightness or
 * volume swipe keeps the finger on the video for longer than that, and the page never learns the
 * finger went on to swipe, so its hold fires and the speed stays changed. These scripts give the
 * app a way to keep the speed where it was for the length of a swipe
 * (docs/specs/2026-12-11-player-brightness-and-volume-swipes.md).
 */
internal const val SWIPE_SPEED_GUARD_KEY = "__dualSubSwipeSpeedGuard"

/** A guard the app never ended (a lost touch, a page leaving fullscreen) lets go after this long. */
internal const val SWIPE_SPEED_GUARD_MAX_MS = 8_000L

/**
 * Installed before the player loads. It remembers the video's speed whenever a finger touches the
 * page and, while the app's swipe guard is on, drops the page's speed changes; YouTube's hold then
 * finds the speed as it was instead of starting 2x. Any other write (YouTube's own speed menu, the
 * app's slow replay and assistant) passes through because the guard is off outside a swipe.
 */
internal val WEB_SWIPE_SPEED_GUARD_SCRIPT: String =
    """
    (function() {
      const host = window.location.hostname.toLowerCase().replace(/\.$/, '');
      if (window.location.protocol !== 'https:' ||
          !(host === 'youtube.com' || host.endsWith('.youtube.com'))) return false;
      const key = '$SWIPE_SPEED_GUARD_KEY';
      let guard = window[key];
      // The speed to keep (recorded at the page's own touch start), and whether a swipe holds it.
      if (!guard) guard = window[key] = { active: false, until: 0, rate: null, installed: false };
      if (guard.installed) return true;
      const descriptor = Object.getOwnPropertyDescriptor(HTMLMediaElement.prototype, 'playbackRate');
      if (!descriptor || !descriptor.get || !descriptor.set) return false;
      Object.defineProperty(HTMLMediaElement.prototype, 'playbackRate', {
        configurable: true,
        enumerable: descriptor.enumerable,
        get: function() { return descriptor.get.call(this); },
        set: function(value) {
          const current = window[key];
          // A player swipe is the app's gesture from here: the page's hold must not change the speed.
          if (current && current.active && performance.now() < current.until) return;
          descriptor.set.call(this, value);
        }
      });
      // The speed before the hold started, kept per touch, so a hold that was already on when the
      // swipe began is undone instead of staying at 2x.
      document.addEventListener('touchstart', function() {
        const video = document.querySelector('video');
        const rate = video && video.playbackRate;
        if (typeof rate === 'number' && rate > 0) window[key].rate = rate;
      }, true);
      guard.installed = true;
      return true;
    })();
    """.trimIndent()

/**
 * Turns the guard on for the swipe that just took over, or off when the finger lifts. Turning it on
 * puts back the speed the page held before the touch, then keeps the page from changing it again.
 */
internal fun webSwipeSpeedGuardScript(active: Boolean): String {
    val body =
        if (active) {
            """
            guard.active = false;
            const video = document.querySelector('video');
            const rate = typeof guard.rate === 'number' ? guard.rate : (video && video.playbackRate);
            if (video && typeof rate === 'number' && rate > 0) video.playbackRate = rate;
            guard.active = true;
            guard.until = performance.now() + $SWIPE_SPEED_GUARD_MAX_MS;
            """.trimIndent()
        } else {
            "guard.active = false;"
        }
    return """
        (function() {
          const host = window.location.hostname.toLowerCase().replace(/\.$/, '');
          if (window.location.protocol !== 'https:' ||
              !(host === 'youtube.com' || host.endsWith('.youtube.com'))) return false;
          const guard = window['$SWIPE_SPEED_GUARD_KEY'];
          if (!guard) return false;
          $body
          return true;
        })();
        """.trimIndent()
}

/**
 * Reaches the page a swipe controller was built before: the controller is the page's view's own,
 * and the view can only be made after the controller exists. Touches call it on the main thread.
 */
internal class SwipePageScripts {
    private var webView: WebView? = null

    fun attach(view: WebView?) {
        webView = view
    }

    fun setSpeedGuard(active: Boolean) {
        webView?.evaluateJavascript(webSwipeSpeedGuardScript(active), null)
    }
}
