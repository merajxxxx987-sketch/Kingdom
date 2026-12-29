package com.kingdom.browser

/**
 * Compatibility adaptation of Firefox for Android's YouTube mobile PiP fix.
 *
 * Original upstream file: bug1956165-www.youtube.com-picture-in-picture-fix.js
 * Source license: Mozilla Public License 2.0 (MPL-2.0).
 * Adapted for Android WebView page-context injection by Kingdom.
 *
 * This only adjusts the mobile YouTube page's viewport/fullscreen checks while
 * Android Picture-in-Picture is active. It does not extract streams or bypass DRM.
 */
internal object YouTubePipCompat {
    const val SCRIPT = """(function(){
      if (location.hostname !== 'm.youtube.com' || window !== window.top || window.__kingdomPipFix) return;
      try {
        const width = Object.getOwnPropertyDescriptor(window, 'outerWidth');
        const height = Object.getOwnPropertyDescriptor(window, 'outerHeight');
        if (!width || !height || !width.get || !height.get) return;
        Object.defineProperty(window, '__kingdomPipFix', { value: true });
        const originalWidth = width.get;
        const originalHeight = height.get;
        let threshold;
        let largestArea = 0;
        function pipThreshold() {
          if (threshold !== undefined) return threshold;
          let value = 0.33;
          try {
            const configs = window.ytcfg && window.ytcfg.get('WEB_PLAYER_CONTEXT_CONFIGS');
            const experiment = configs && configs.WEB_PLAYER_CONTEXT_CONFIG_ID_MWEB_WATCH
              && configs.WEB_PLAYER_CONTEXT_CONFIG_ID_MWEB_WATCH.serializedExperimentFlags;
            const match = experiment && experiment.match(/html5_picture_in_picture_logging_onresize_ratio=(\\d+(\\.\\d+)?)/);
            if (match) value = parseFloat(match[1]) || value;
          } catch (_) {}
          threshold = value;
          return threshold;
        }
        function inPictureInPicture() {
          const screenArea = Math.max(1, screen.width * screen.height);
          const outerArea = Math.max(1, originalWidth.call(window) * originalHeight.call(window));
          largestArea = Math.max(largestArea, screenArea, outerArea);
          return outerArea / largestArea < pipThreshold();
        }
        width.get = function() { return inPictureInPicture() ? screen.width : originalWidth.call(window); };
        height.get = function() { return inPictureInPicture() ? screen.height : originalHeight.call(window); };
        Object.defineProperty(window, 'outerWidth', width);
        Object.defineProperty(window, 'outerHeight', height);
        const originalExitFullscreen = Document.prototype.exitFullscreen;
        if (typeof originalExitFullscreen === 'function') {
          Object.defineProperty(Document.prototype, 'exitFullscreen', {
            value: function() {
              return inPictureInPicture() ? undefined : originalExitFullscreen.apply(this, arguments);
            },
            writable: true,
            configurable: true
          });
        }
      } catch (_) {}
    })();"""
}
