// Onyx video sniffer: collects downloadable media URLs exposed by the page.
// Exposes window.__onyxCollectVideos() which returns a JSON string of
// [{"url":"...","kind":"file|hls|dash","label":"..."}] entries.
(function () {
    if (window.__onyxVideoSnifferInstalled) return;
    window.__onyxVideoSnifferInstalled = true;

    var VIDEO_EXT = /\.(mp4|m4v|mov|webm|mkv|avi|flv|wmv|mpg|mpeg|3gp|3g2|ogv|ts|m2ts|m4s)(\?|#|$)/i;
    var HLS_EXT = /\.m3u8(\?|#|$)/i;
    var DASH_EXT = /\.mpd(\?|#|$)/i;

    function classify(url) {
        if (HLS_EXT.test(url)) return 'hls';
        if (DASH_EXT.test(url)) return 'dash';
        if (VIDEO_EXT.test(url)) return 'file';
        return null;
    }

    function collect() {
        var results = [];
        var seen = {};

        function add(rawUrl, hint) {
            if (!rawUrl || typeof rawUrl !== 'string') return;
            var trimmed = rawUrl.trim();
            if (!trimmed || trimmed.indexOf('blob:') === 0 || trimmed.indexOf('data:') === 0) return;
            var abs;
            try {
                abs = new URL(trimmed, window.location.href).href;
            } catch (e) {
                return;
            }
            if (abs.indexOf('http://') !== 0 && abs.indexOf('https://') !== 0) return;
            var kind = classify(abs) || classify(trimmed);
            if (!kind || kind === 'dash') return;
            if (seen[abs]) return;
            seen[abs] = true;
            var name = '';
            try {
                var p = new URL(abs).pathname;
                name = decodeURIComponent(p.substring(p.lastIndexOf('/') + 1));
            } catch (e) {}
            if (!name || name.length > 80) name = hint || 'video';
            results.push({ url: abs, kind: kind, label: name });
        }

        // <video> elements: src attribute, currentSrc and <source> children
        var videos = document.querySelectorAll('video');
        for (var i = 0; i < videos.length; i++) {
            var v = videos[i];
            try { if (v.currentSrc) add(v.currentSrc, 'video'); } catch (e) {}
            try { if (v.src) add(v.src, 'video'); } catch (e) {}
            var sources = v.querySelectorAll('source');
            for (var j = 0; j < sources.length; j++) {
                try { add(sources[j].src || sources[j].getAttribute('src'), 'video'); } catch (e) {}
                try { add(sources[j].getAttribute('data-src'), 'video'); } catch (e) {}
            }
        }

        // Media-source / data attributes commonly used by players
        var candidates = document.querySelectorAll(
            '[data-src], [data-video], [data-video-src], [data-mp4], [data-hls], [poster]'
        );
        for (var k = 0; k < candidates.length && results.length < 25; k++) {
            var el = candidates[k];
            var attrs = ['data-src', 'data-video', 'data-video-src', 'data-mp4', 'data-hls'];
            for (var a = 0; a < attrs.length; a++) {
                try { add(el.getAttribute(attrs[a]), 'video'); } catch (e) {}
            }
        }

        return JSON.stringify(results.slice(0, 20));
    }

    window.__onyxCollectVideos = collect;
})();
