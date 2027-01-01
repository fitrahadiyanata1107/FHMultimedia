package com.fh.multimedia.data.remote

import android.webkit.WebResourceResponse
import java.io.ByteArrayInputStream
import java.net.URI

/**
 * Built-in network & DOM ad/popup shield protecting OkHttp calls and WebView video embeds
 * from pop-unders, modal banner ads, trackers, and malicious redirects — while preserving
 * legitimate HTML5 video players, HLS/MP4 media segments, subframes, and subtitle tracks.
 */
object AdBlocker {

    private val whitelistedMediaHosts = setOf(
        "vidlink.pro",
        "vidnest.fun",
        "vidsrc-embed.ru",
        "vixsrc.to",
        "player.vidzee.wtf",
        "vidzee.wtf",
        "embed.su",
        "vidy.st",
        "www.vidy.st",
        "embed.filmu.in",
        "primesrc.me",
        "abyssplayer.com",
        "player.abyssplayer.com",
        "playhydrax.com",
        "morencius.com",
        "server-1.layar.asia",
        "anime-indo.lol",
        "animasuid.com",
        "donghuaworld.com",
        "dramaboxdb.com",
        "www.dramaboxdb.com",
        "hwztvideo.dramaboxdb.com",
        "webdracin.com",
        "www.webdracin.com",
        "dramashort.web.id",
        "shorttv.live",
        "dracinema.com",
        "www.dracinema.com",
        "anoboy.art",
        "v21.kuramanime.bet",
        "kuramanime.bet",
        "kuronime.sbs",
        "oploverz.mov",
        "nimegami.id",
        "nontonanimeid.stream",
        "animeku.im",
        "tv14.lk21official.cc",
        "lk21official.cc",
        "lk21.film",
        "klikxxi.stream",
        "inicdn.net",
        "tobrutmelolo.inicdn.net",
        "reelshort.com",
        "www.reelshort.com",
        "v-mps.crazymaplestudios.com",
        "crazymaplestudios.com",
        "anichin.com.co",
        "www.anichin.com.co",
        "animexin.dev",
        "www.animexin.dev",
        "odysee.com",
        "anichin.my",
        "geo.dailymotion.com",
        "www.dailymotion.com",
        "static1.dmcdn.net",
        "cdndirector.dailymotion.com",
        "ok.ru",
        "vkuser.net",
        "play.d.tube",
        "morencius.com",
        "sankavollerei.web.id",
        "www.sankavollerei.web.id",
        "sektenovel.id",
        "novelringan.com",
        "i0.wp.com",
        "kakuyomu.jp",
        "ncode.syosetu.com",
        "gutendex.com",
        "api.themoviedb.org",
        "image.tmdb.org",
        "graphql.anilist.co",
        "vidrock.net",
        "vidsrc.sh",
        "vidsrc.cc",
        "vsembed.ru",
        "vsembed.su",
        "vidsrc.vip",
        "multiembed.mov",
        "streamingnow.mov",
        "vidsrc.to",
        "videasy.xyz",
        "animex.one",
        "pp.animex.one",
        "flixcloud.cc",
        "hellscape.vercel.app",
        "heavenscape.vercel.app",
        "allmanga.to",
        "ytimgf.youtube-anime.com",
        "screenscapeapi.dev",
        "api-drama.dobda.id",
        "sub.wyzie.ru",
        "opensubtitles-v3.strem.io",
        "v3-cinemeta.strem.io",
        "translate.google.com",
        "clients5.google.com",
        "generativelanguage.googleapis.com",
        "api.openai.com",
        "api.groq.com",
        "openrouter.ai",
        "api.anthropic.com",
        "esm.run",
        "cdn.jsdelivr.net",
        "huggingface.co",
        "cdn-lfs.huggingface.co",
        "cdn-lfs-us-1.huggingface.co",
        "cas-bridge.xethub.hf.co",
        "raw.githubusercontent.com",
        "fh-local-llm.invalid"
    )

    private val allowedEmbedHostFragments = listOf(
        "vidlink",
        "vidnest",
        "vidsrc-embed",
        "vixsrc",
        "vidzee",
        "vidrock",
        "videasy",
        "vidsrc",
        "vsembed",
        "multiembed",
        "streamingnow",
        "embed.su",
        "vidy.st",
        "animex.one",
        "flixcloud",
        "megacloud",
        "rabbitstream",
        "vidcloud",
        "dokicloud",
        "streamwish",
        "wishembed",
        "filemoon",
        "moonplayer",
        "dood",
        "do0od",
        "mp4upload",
        "krakenfiles",
        "vidhide",
        "mixdrop",
        "streamtape",
        "abyss",
        "hydrax",
        "byse",
        "upns",
        "strp2p",
        "p2pstream",
        "desustream",
        "odcdn",
        "filedon",
        "googlevideo",
        "googleusercontent",
        "blogger.com",
        "ok.ru",
        "vk.com",
        "mega.nz",
        "cloudflare",
        "cloudfront",
        "akamai",
        "fastly",
        "b-cdn.net",
        "bunnycdn",
        "jwplatform",
        "jwpcdn",
        "jwpsrv",
        "vimeocdn",
        "brightcove",
        "dramabox",
        "sametv",
        "rumble.com",
        "odcloud.net",
        "filelions",
        "vidguard",
        "listeamed",
        "yourupload",
        "pixeldrain",
        "acefile",
        "autoembed",
        "2embed",
        "smashystream",
        "moviesapi",
        "nontongo",
        "smoothpre",
        "earnvids",
        "rpmplay",
        "dhcplay",
        "embedpk",
        "webdracin",
        "dramashort",
        "shorttv",
        "dracinema",
        "anoboy",
        "kuramanime",
        "kuronime",
        "oploverz",
        "nimegami",
        "nontonanimeid",
        "animeku",
        "lk21",
        "klikxxi",
        "inicdn",
        "crazymaplestudios",
        "reelshort",
        "vkuser",
        "d.tube"
    )

    private val mediaOrSubtitleExtensions = listOf(
        ".m3u8", ".mp4", ".m4s", ".mpd", ".webm", ".mkv", ".ts", ".aac", ".mp3",
        ".vtt", ".srt", ".ass", ".ssa", ".sub", ".key", ".woff2", ".woff"
    )

    private val blockedHostFragments = listOf(
        "doubleclick.net",
        "googlesyndication.com",
        "googleadservices.com",
        "adservice.google.",
        "imasdk.googleapis.com",
        "dai.google.com",
        "pagead2.googlesyndication",
        "tpc.googlesyndication",
        "pubads.g.doubleclick",
        "securepubads.g.doubleclick",
        "dmxleo.dailymotion",
        "dm-event.net",
        "ads.dailymotion",
        "amazon-adsystem.com",
        "prebid",
        "springserve.com",
        "spotxchange.com",
        "innovid.com",
        "fwmrm.net",
        "lkqd.net",
        "aniview.com",
        "connatix.com",
        "adsafeprotected.com",
        "doubleverify.com",
        "scorecardresearch.com",
        "moatads.com",
        "adform.net",
        "indexww.com",
        "33across.com",
        "magsrv.com",
        "ad-delivery.net",
        "bidr.io",
        "genjotin",
        "incesvip",
        "chapelsspecif",
        "cloudflareinsights.com",
        "googletagmanager.com",
        "google-analytics.com",
        "popads.net",
        "popcash.net",
        "propellerads.com",
        "propellerclick.com",
        "exoclick.com",
        "juicyads.com",
        "adsterra.com",
        "highperformanceformat.com",
        "profitablecpmrate.com",
        "topcreativeformat.com",
        "effectivegatecpm.com",
        "hilltopads.net",
        "onclickads.net",
        "onclkds.com",
        "acscdn.com",
        "dtscout.com",
        "tsyndicate.com",
        "a-ads.com",
        "taboola.com",
        "outbrain.com",
        "mgid.com",
        "adnxs.com",
        "criteo.com",
        "pubmatic.com",
        "rubiconproject.com",
        "smartadserver.com",
        "2mdn.net",
        "histats.com",
        "mc.yandex.ru",
        "whos.amung.us",
        "bidgear.com",
        "monetag.com",
        "alwingulla.com",
        "in-page-push.com",
        "notifpush.com",
        "pushwhy.com",
        "realsrv.com",
        "trafficfactory.biz",
        "trafficjunky.net",
        "ad-maven.com",
        "admaven",
        "adsco.re",
        "revcontent.com",
        "zergnet.com",
        "bidswitch.net",
        "casalemedia.com",
        "openx.net",
        "sharethrough.com",
        "teads.tv",
        "yandexadexchange",
        "adxpansion",
        "clickadu",
        "galaksion",
        "richpush",
        "evadav",
        "pushub",
        "shorte.st",
        "linkvertise",
        "ouo.io",
        "bc.vc",
        "adf.ly",
        "1xbet",
        "bet365",
        "judol",
        "slotgacor",
        "togel"
    )

    private val blockedUrlPathPatterns = listOf(
        "/pagead/",
        "/adsid/",
        "/vast.xml",
        "/vast?",
        "/vast.",
        "/vmap",
        "/ima3",
        "/gampad/",
        "/pcs/view",
        "adunit",
        "prebid",
        "/ads/",
        "adtag",
        "ad_break",
        "popunder",
        "/popup_ad",
        "/banner_ad",
        "/affiliates/",
        "doubleclick.net",
        "pagead2.googlesyndication"
    )

    fun isWhitelistedMediaHost(hostname: String?): Boolean {
        val host = hostname?.trim()?.lowercase().orEmpty()
        if (host.isBlank()) return false
        if (whitelistedMediaHosts.any { host == it || host.endsWith(".$it") }) return true
        return allowedEmbedHostFragments.any { host.contains(it) }
    }

    fun isStrictAdHost(hostname: String?): Boolean {
        val host = hostname?.trim()?.lowercase().orEmpty()
        if (host.isBlank()) return false
        if (isWhitelistedMediaHost(host)) return false
        if (host.startsWith("ads.") || host.startsWith("adserver.") || host.startsWith("pop.")) {
            return true
        }
        return blockedHostFragments.any { host.contains(it) }
    }

    fun isAdRequest(url: String?, pageHost: String? = null): Boolean {
        if (url.isNullOrBlank()) return false
        val low = url.lowercase()
        if (low.startsWith("data:") || low.startsWith("blob:") || low.startsWith("about:")) return false

        val pathOnly = low.substringBefore("?").substringBefore("#")
        // Never block actual video segments, manifests, subtitles, or DRM/AES keys
        if (mediaOrSubtitleExtensions.any { pathOnly.endsWith(it) } && !low.contains("doubleclick") && !low.contains("googlesyndication")) {
            return false
        }

        val host = extractHost(low)
        if (host.isNotBlank()) {
            // Check explicit ad/IMA/tracker domains BEFORE whitelist checks so ad subdomains
            // (e.g. dmxleo.dailymotion.com, imasdk.googleapis.com) are never allowed.
            if (host.startsWith("ads.") || host.startsWith("adserver.") || host.startsWith("pop.")) {
                return true
            }
            if (blockedHostFragments.any { host.contains(it) }) {
                return true
            }
            if (isWhitelistedMediaHost(host)) {
                return blockedUrlPathPatterns.any { low.contains(it) }
            }
        }
        return blockedUrlPathPatterns.any { low.contains(it) }
    }

    fun isSameOrAllowedPlayerHost(url: String, embedUrl: String): Boolean {
        val low = url.lowercase()
        if (low.startsWith("about:") || low.startsWith("blob:") || low.startsWith("data:")) return true
        val targetHost = extractHost(low)
        val originHost = extractHost(embedUrl.lowercase())
        if (targetHost.isBlank()) return true
        if (isAdRequest(url, originHost)) return false
        if (targetHost == originHost || (originHost.isNotBlank() && targetHost.endsWith(".$originHost"))) return true
        if (isWhitelistedMediaHost(targetHost)) return true
        val pathOnly = low.substringBefore("?").substringBefore("#")
        return mediaOrSubtitleExtensions.any { pathOnly.endsWith(it) }
    }

    private fun extractHost(url: String): String {
        val normalized = if (url.startsWith("//")) "https:$url" else url
        return runCatching { URI(normalized).host?.lowercase().orEmpty() }
            .getOrElse {
                normalized.substringAfter("://", "")
                    .substringBefore("/")
                    .substringBefore(":")
                    .lowercase()
            }
    }

    fun emptyResponseForUrl(url: String?): WebResourceResponse {
        val path = url?.lowercase()?.substringBefore("?")?.substringBefore("#").orEmpty()
        return when {
            path.endsWith(".js") || path.endsWith(".mjs") ->
                WebResourceResponse("application/javascript", "utf-8", ByteArrayInputStream("/* fh-blocked */".toByteArray()))
            path.endsWith(".css") ->
                WebResourceResponse("text/css", "utf-8", ByteArrayInputStream("/* fh-blocked */".toByteArray()))
            path.endsWith(".json") ->
                WebResourceResponse("application/json", "utf-8", ByteArrayInputStream("{}".toByteArray()))
            else ->
                WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))
        }
    }

    fun emptyResponse(): WebResourceResponse = emptyResponseForUrl(null)

    const val ANTI_POPUP_JS = """
        (function() {
            try {
                window.open = function() { return null; };
                window.alert = function() {};
                window.confirm = function() { return false; };
                if (!document.getElementById('fh-adblock-style')) {
                    var st = document.createElement('style');
                    st.id = 'fh-adblock-style';
                    st.textContent =
                        'ins.adsbygoogle, [id^="google_ads"], iframe[src*="doubleclick"], ' +
                        'iframe[src*="googlesyndication"], iframe[src*="adsterra"], iframe[src*="popads"], ' +
                        'iframe[src*="exoclick"], .ima-ad-container, [id*="ima_"], .dmp_AdOverlay, ' +
                        '[class*="AdOverlay" i], [class*="preroll" i], .kln, .blox, .ads-box, ' +
                        '[class*="popunder" i], [id*="popunder" i], [class*="sponsored" i], ' +
                        '[class*="modal-ad" i], [class*="ad-banner" i], [class*="adsbox" i] { ' +
                        '  display: none !important; visibility: hidden !important; pointer-events: none !important; ' +
                        '}';
                    (document.head || document.documentElement).appendChild(st);
                }
                var safeTokenRe = /(player|video|jw-|vjs-|plyr|art-|shaka|control|caption|subtitle|track|spinner|loader|buffering)/i;
                var adTokenRe = /(^|[-_\s])(adsense|adsbygoogle|popunder|popup[-_]?ad|ad[-_]?banner|ad[-_]?overlay|ad[-_]?slot|ad[-_]?wrapper|judol|slotgacor)([-_\s]|$)/i;
                var cleanOverlays = function() {
                    var els = document.querySelectorAll('div, section, aside, a, ins');
                    for (var i = 0; i < els.length; i++) {
                        var el = els[i];
                        if (!el || !el.isConnected) continue;
                        if (el.tagName === 'VIDEO' || el.tagName === 'IFRAME') continue;
                        if (el.querySelector && el.querySelector('video, iframe:not([src*="doubleclick"]):not([src*="googlesyndication"]):not([src*="adsterra"])')) continue;
                        var idAndCls = ((el.id || '') + ' ' + ((el.className || '').toString())).trim();
                        if (safeTokenRe.test(idAndCls)) continue;

                        if (el.tagName === 'INS' && el.className && el.className.toString().indexOf('adsbygoogle') !== -1) {
                            el.style.setProperty('display', 'none', 'important');
                            continue;
                        }
                        var cs = window.getComputedStyle(el);
                        if (cs.position !== 'fixed' && cs.position !== 'absolute') continue;
                        var z = parseInt(cs.zIndex, 10);
                        if (isNaN(z) || z < 9999) continue;

                        var href = (el.getAttribute && (el.getAttribute('href') || '')) || '';
                        var txt = (el.innerText || '').toLowerCase();
                        var rect = el.getBoundingClientRect ? el.getBoundingClientRect() : null;
                        var coversBigScreen = rect && rect.width >= window.innerWidth * 0.7 && rect.height >= window.innerHeight * 0.7;

                        // Block transparent clickjacking shields or explicit ad modals without touching player controls
                        var isClickjackLink = el.tagName === 'A' && el.target === '_blank' && coversBigScreen;
                        var isExplicitAd = adTokenRe.test(idAndCls) ||
                            txt.indexOf('big sale') !== -1 || txt.indexOf('slot gacor') !== -1 ||
                            txt.indexOf('judol') !== -1 || txt.indexOf('claim bonus') !== -1;
                        var isBlankAdOverlay = coversBigScreen && !el.querySelector('button, input, video') && href.indexOf('http') === 0;

                        if (isClickjackLink || isExplicitAd || isBlankAdOverlay) {
                            el.style.setProperty('display', 'none', 'important');
                            el.style.setProperty('pointer-events', 'none', 'important');
                        }
                    }
                };
                cleanOverlays();
                if (!window.__fhAdClickGuard) {
                    window.__fhAdClickGuard = true;
                    document.addEventListener('click', function(ev) {
                        var a = ev.target && ev.target.closest ? ev.target.closest('a[href]') : null;
                        if (!a) return;
                        var h = (a.getAttribute('href') || '').toLowerCase();
                        if (a.target === '_blank' || h.indexOf('genjotin') !== -1 || h.indexOf('incesvip') !== -1 ||
                            h.indexOf('slotgacor') !== -1 || h.indexOf('judol') !== -1 || h.indexOf('doubleclick') !== -1) {
                            ev.preventDefault();
                            ev.stopPropagation();
                        }
                    }, true);
                }
                if (!window.__fhAdObs && document.body) {
                    window.__fhAdObs = new MutationObserver(cleanOverlays);
                    window.__fhAdObs.observe(document.body, { childList: true, subtree: true });
                }
                if (!window.__fhAdTimer) {
                    window.__fhAdTimer = window.setInterval(cleanOverlays, 1200);
                }
            } catch (e) {}
        })();
    """
}
