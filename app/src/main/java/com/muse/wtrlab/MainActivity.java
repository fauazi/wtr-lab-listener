package com.muse.wtrlab;

import android.app.Activity;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Intent;
import android.content.IntentFilter;
import android.net.ConnectivityManager;
import android.net.NetworkInfo;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.widget.SeekBar;
import org.json.JSONArray;
import android.app.AlertDialog;
import android.app.Dialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.net.Uri;
import android.webkit.WebResourceResponse;
import android.os.Bundle;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.speech.tts.Voice;
import android.webkit.JavascriptInterface;
import android.webkit.CookieManager;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.security.MessageDigest;
import java.text.SimpleDateFormat;
import java.util.Date;
import org.json.JSONObject;
import java.util.Arrays;
import java.util.HashSet;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * WTR-Lab Listener v14 — clean WebView wrapper for https://wtr-lab.com/.
 *
 * v14 adds all five comfort features: (1) sleep timer (Handler-based,
 * stops offline TTS after 15/30/60 min, only while the app is alive),
 * (2) auto-download of the next 2 chapters on WiFi only (never on
 * mobile data), (3) notification / lock-screen play-pause + stop
 * controls for offline TTS (plain notification, no foreground
 * service), (4) bookmark + reading history per novel (local only),
 * (5) in-app font-size + brightness sliders (persisted, applied to
 * the WebView and the offline reader).
 *
 *
 * v12 fixes the voice mismatch: v11 hard-coded Locale.ENGLISH in
 * initTts(), speakOfflineTts() and the polyfill bridge, so the app
 * spoke with a different voice than the one the user chose in
 * Android Settings > Text-to-speech. v12 uses the phone's own
 * default TTS voice by default (getDefaultVoice() / system default
 * language), respects utterance.lang / utterance.voice in the
 * polyfill, and adds an in-app voice picker ("Pilih Suara TTS" in
 * the menu and in the offline player settings) that lists the voices
 * actually installed on the phone and saves the choice for both the
 * offline player and the online polyfill. One voice the app CANNOT
 * change: the site's own AI TTS service (service=ai) plays
 * server-side audio, so its voice comes from WTR-Lab's server, not
 * from the phone.
 *
 *
 * v10 makes the offline reader's TTS feel like the site/browser TTS
 * player: a bottom player bar with prev/next sentence, play/pause
 * (true pause = stop + remember the exact sentence, resume from
 * there), stop, prev/next chapter, speed 0.5x-2x, and sentence
 * highlighting that scrolls the spoken sentence into view. Chapters
 * auto-continue to the next saved chapter when one finishes.
 *
 * v11 adds delete for offline chapters: the "Chapter Offline" list
 * now has a "Hapus" button per chapter (with confirmation) and a
 * "Hapus Semua" button. Deleting the chapter that is currently open
 * stops TTS and leaves offline mode first, so it cannot crash the
 * player. Deleted chapters cannot be recovered — download again
 * while online to get them back.
 *
 * v9 adds "Mode Hemat Baterai" (battery saver, toggle in the menu,
 * persisted in SharedPreferences): dark theme injected into the
 * WebView, screen brightness lowered while the app is in the
 * foreground, images blocked while saver is on, and WebView timers
 * paused when the app goes to the background. Native Android TTS
 * (offline reader + polyfill bridge) is NOT paused with the WebView,
 * so listening keeps playing when the screen locks. No wake lock,
 * no background service, no alarm, no new permission.
 *
 * v8 fixes the offline download that failed even while online: the
 * v7 code returned JSON.stringify(...) from evaluateJavascript and
 * then tried getJSONObject() on the (string) result, so every save
 * threw and showed the generic failure toast. v8 returns a plain
 * object from JS and parses the callback with a helper that handles
 * both a JSON object and a JSON-encoded string. v8 also accepts the
 * site's TTS page (/tts?service=ai) as a downloadable chapter, tries
 * [data-line] / chapter selectors before falling back to body text,
 * and retries once after 800 ms if the SPA has not rendered yet.
 *
 * v7 adds offline download + offline TTS: "Download Chapter Ini" saves
 * the current chapter's text to internal storage (on-device only), and
 * "Chapter Offline" opens a saved chapter in a local reader view with a
 * native "Dengarkan" button driven by Android TextToSpeech — so it works
 * with no data quota / no WiFi, unlike a page downloaded in Chrome whose
 * web TTS does not run. Chapters must be downloaded while online first;
 * the app cannot fetch new chapters with no connection.
 *
 * v6 remembers the last page: the last wtr-lab.com novel/chapter URL
 * (and its scroll position) is saved in SharedPreferences and reloaded
 * on launch, so closing and reopening the app returns to the novel
 * instead of the home page. Login/magic-link URLs (containing token=
 * or /auth/) are NEVER saved as the restore page.
 *
 * v5 adds a manual paste-link login path: Gmail opens magic links in
 * its own in-app browser, so Android's "Open with" chooser never
 * appears for this user. The app now has a small menu button with
 * "Tempel Link Login" (paste a copied wtr-lab.com link) and a
 * clipboard prompt on start/resume when the clipboard holds a
 * wtr-lab.com URL. No token or link is ever embedded in the app.
 *
 * v4 adds magic-link / deep-link login: tapping a wtr-lab.com link
 * (e.g. a login link from email) offers this app; the link URL is
 * loaded in the WebView instead of the home page, and cookies are
 * accepted/flushed so the login session sticks. No token or login
 * link is ever embedded in the app — the link comes from the user's
 * own tap each time.
 *
 * No built-in "Listen" button: WTR-Lab already has its own text-to-speech
 * feature on the site. The problem is that Android WebView does NOT support
 * the Web Speech API (window.speechSynthesis) that reader sites use, while
 * Chrome does — so a plain WebView silently breaks the site's TTS button.
 *
 * Fix: this activity injects a JavaScript polyfill that implements
 * window.speechSynthesis / window.SpeechSynthesisUtterance on top of
 * Android's native TextToSpeech, exposed through the "AndroidTTS"
 * JavascriptInterface bridge. The site's own TTS button then works
 * exactly as it does in Chrome.
 */
public class MainActivity extends Activity {

    private static final String HOME_URL = "https://wtr-lab.com/";

    // ------------------------------------------------------------------
    // Ad blocking (v3, Brave Shields style, on-device only: no network
    // calls, no VPN, no extra permissions).
    //
    // The block data comes from real filter lists — the same ones Brave
    // Shields uses: EasyList + EasyPrivacy + Brave's own lists
    // (brave-firstparty, brave-specific, brave-social,
    // brave-android-specific), downloaded 2026-12-10 and compiled into
    // assets/adblock-compiled.txt by /tmp/compile_lists.py:
    //   ~19,966 block hosts (||domain^ rules), ~4,000 block substrings
    //   (plain pattern rules, ad-domain fragments first), 13 allow hosts
    //   + 5 allow substrings (@@ exception rules, checked FIRST, like
    //   Brave), ~4,000 generic cosmetic selectors (## rules).
    // What was trimmed, honestly: regex rules (~1,581), uBO scriptlets,
    // $document/$popup rules, $domain= rules for other sites, and the
    // longest-tail substring/cosmetic rules (kept 4,000 of each, most
    // specific / ad-keyword first). Full counts are in README.md.
    //
    // Matching (shouldInterceptRequest): allow-list first, then host
    // suffix match, then substring scan (gated by a cheap keyword
    // pre-check so ordinary requests stay fast on a low-end phone).
    // wtr-lab.com itself, its subdomains, Google Fonts and TTS audio are
    // NEVER blocked (see isAdUrl guards).
    // ------------------------------------------------------------------
    // Famous ad/tracker hosts, always active — even before the compiled
    // asset finishes loading, and as a safety net for hosts the current
    // list version only names as subdomains (e.g. bare doubleclick.net).
    private static final HashSet<String> CORE_HOSTS = new HashSet<>(Arrays.asList(
            "doubleclick.net", "googlesyndication.com", "googleadservices.com",
            "adservice.google.com", "ads.google.com", "pagead2.googlesyndication.com",
            "googleads.g.doubleclick.net", "adnxs.com", "amazon-adsystem.com",
            "taboola.com", "outbrain.com", "criteo.com", "pubmatic.com",
            "moatads.com", "scorecardresearch.com", "google-analytics.com",
            "googletagmanager.com", "connect.facebook.net"));

    // Compiled filter lists, loaded once from assets on a background
    // thread (volatile refs are swapped in atomically when ready).
    private volatile HashSet<String> loadedBlockHosts = null;
    private volatile HashSet<String> loadedAllowHosts = null;
    private volatile java.util.ArrayList<String> loadedBlockSubs = null;
    private volatile java.util.ArrayList<String> loadedAllowSubs = null;
    private volatile String cosmeticCss = null;

    // Cheap pre-check tokens: the substring scan only runs when the URL
    // smells like an ad/tracker at all, so legit requests stay fast.
    private static final String[] SUB_GATE_TOKENS = {
            "ad", "track", "analytic", "popup", "popunder", "banner",
            "sponsor", "pixel", "doubleclick", "googlesyndication",
            "taboola", "outbrain", "criteo", "pubmatic", "adsense",
            "adservice", "adnxs", "amazon-adsystem", "scorecardresearch",
            "moatads", "advert", "beacon", "fingerprint", "facebook.net"
    };

    // Suffix match without scanning the whole ~20k-host set: walk up the
    // host's own parent domains (a.b.c -> b.c -> c) with hash lookups.
    // This keeps every request O(labels) instead of O(20,000) on a 3 GB phone.
    private static boolean hostInSet(String host, HashSet<String> set) {
        if (set == null) {
            return false;
        }
        String h = host;
        while (true) {
            if (set.contains(h)) {
                return true;
            }
            int dot = h.indexOf('.');
            if (dot < 0) {
                return false;
            }
            h = h.substring(dot + 1);
        }
    }

    private boolean isAdUrl(String url) {
        if (url == null) {
            return false;
        }
        String lower = url.toLowerCase(Locale.ROOT);
        String host = null;
        try {
            host = Uri.parse(url).getHost();
        } catch (Exception ignored) {
        }
        if (host != null) {
            String h = host.toLowerCase(Locale.ROOT);
            // Never block the site itself, its subdomains, or Google Fonts.
            if (h.equals("wtr-lab.com") || h.endsWith(".wtr-lab.com")
                    || h.equals("fonts.googleapis.com") || h.equals("fonts.gstatic.com")) {
                return false;
            }
            // Exception (allow) rules first, exactly like Brave/ABP.
            if (hostInSet(h, loadedAllowHosts)) {
                return false;
            }
        }
        // Allow-substring exceptions (@@ pattern rules) also beat ALL
        // blocking rules — including a block-host match — so they are
        // checked before the host block test below.
        java.util.ArrayList<String> allowSubs = loadedAllowSubs;
        if (allowSubs != null) {
            for (String pat : allowSubs) {
                if (lower.contains(pat)) {
                    return false;
                }
            }
        }
        if (host != null) {
            String h = host.toLowerCase(Locale.ROOT);
            if (hostInSet(h, CORE_HOSTS) || hostInSet(h, loadedBlockHosts)) {
                return true;
            }
        }
        boolean smellsLikeAd = false;
        for (String tok : SUB_GATE_TOKENS) {
            if (lower.contains(tok)) {
                smellsLikeAd = true;
                break;
            }
        }
        if (smellsLikeAd) {
            java.util.ArrayList<String> blockSubs = loadedBlockSubs;
            if (blockSubs != null) {
                for (String pat : blockSubs) {
                    if (lower.contains(pat)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private static WebResourceResponse emptyResponse() {
        return new WebResourceResponse("text/plain", "UTF-8",
                new ByteArrayInputStream(new byte[0]));
    }

    /** Loads assets/adblock-compiled.txt once, on a background thread. */
    private void loadAdLists() {
        new Thread(() -> {
            HashSet<String> bh = new HashSet<>();
            HashSet<String> ah = new HashSet<>();
            java.util.ArrayList<String> bs = new java.util.ArrayList<>();
            java.util.ArrayList<String> as = new java.util.ArrayList<>();
            java.util.ArrayList<String> cos = new java.util.ArrayList<>();
            try (java.io.BufferedReader r = new java.io.BufferedReader(
                    new java.io.InputStreamReader(
                            getAssets().open("adblock-compiled.txt"), "UTF-8"))) {
                String line;
                while ((line = r.readLine()) != null) {
                    if (line.length() < 3 || line.charAt(1) != ':') {
                        continue;
                    }
                    String v = line.substring(2);
                    switch (line.charAt(0)) {
                        case 'H': bh.add(v); break;
                        case 'P': bs.add(v); break;
                        case 'A': ah.add(v); break;
                        case 'X': as.add(v); break;
                        case 'C': cos.add(v); break;
                        default: break;
                    }
                }
            } catch (Exception ignored) {
                return; // Asset missing/unreadable: CORE_HOSTS still applies.
            }
            // Cosmetic CSS: chunk selectors 200 per rule so a single
            // invalid selector cannot void the whole stylesheet.
            StringBuilder css = new StringBuilder();
            for (int i = 0; i < cos.size(); i += 200) {
                int end = Math.min(i + 200, cos.size());
                for (int j = i; j < end; j++) {
                    if (j > i) {
                        css.append(",");
                    }
                    css.append(cos.get(j));
                }
                css.append("{display:none!important;visibility:hidden!important;"
                        + "height:0!important;}");
            }
            loadedBlockHosts = bh;
            loadedAllowHosts = ah;
            loadedBlockSubs = bs;
            loadedAllowSubs = as;
            cosmeticCss = css.toString();
        }).start();
    }

    /** Bridge for the injected cosmetic CSS (kept out of the JS source so
     * a ~150 KB stylesheet does not have to travel inside a JS string). */
    private class AdBlockBridge {
        @JavascriptInterface
        public String getCosmeticCss() {
            String css = cosmeticCss;
            return css == null ? "" : css;
        }
    }

    // Block window.open pop-ups: only same-site (wtr-lab.com) or relative
    // navigation is allowed; everything else returns null (no new window).
    private static final String OPEN_BLOCK_JS =
            "(function(){"
            + "if(window.__wtrOpenBlock){return;}"
            + "window.__wtrOpenBlock = true;"
            + "window.open = function(u){"
            + "try{"
            + "if(!u){return null;}"
            + "var s = String(u);"
            + "if(s.indexOf('wtr-lab.com') >= 0 || (s.length > 0 && s.charAt(0) === '/')){"
            + "window.location.href = s; return window;"
            + "}"
            + "}catch(e){}"
            + "return null;"
            + "};"
            + "})();";

    // Element hiding: CSS hides common ad containers; JS removes iframes
    // served from ad hosts and re-runs on DOM mutations (ads injected
    // late by scripts). Selectors are deliberately specific — never a
    // bare "ad" substring, which would match words like "header" or
    // "load" and could hide chapter text or reader controls.
    private static final String ADHIDE_JS =
            "(function(){"
            + "if(window.__wtrAdHide){return;}"
            + "window.__wtrAdHide = true;"
            + "var css = '.adsbygoogle,#adsbygoogle,[id^=\"google_ads\"],[id*=\"google_ads\"],' "
            + "+ '[class*=\"advertisement\"],[id*=\"advertisement\"],' "
            + "+ '[id^=\"ad-\"][id$=\"-ad\"],[id*=\"-ad-\"],[id*=\"_ad_\"],' "
            + "+ '[class*=\"banner-ad\"],[id*=\"banner-ad\"],[class*=\"banner_ads\"],[id*=\"banner_ads\"],' "
            + "+ '.ad-container,#ad-container,.ad-banner,#ad-banner,.ad-wrapper,#ad-wrapper,' "
            + "+ '[id^=\"ads-\"][id$=\"-ads\"],[class*=\"ads-\"],[class*=\"-ads-\"],' "
            + "+ '[class*=\"popunder\"],[id*=\"popunder\"],[class*=\"popup-ad\"],[id*=\"popup-ad\"],' "
            + "+ '[class*=\"interstitial\"],[id*=\"interstitial\"],' "
            + "+ '[class*=\"sponsored\"],[id*=\"sponsored\"],' "
            + "+ 'iframe[src*=\"doubleclick\"],iframe[src*=\"googlesyndication\"],' "
            + "+ 'iframe[src*=\"taboola\"],iframe[src*=\"outbrain\"],iframe[src*=\"adnxs\"],' "
            + "+ 'iframe[src*=\"amazon-adsystem\"],iframe[src*=\"criteo\"],iframe[src*=\"pubmatic\"],' "
            + "+ 'iframe[src*=\"popads\"],iframe[src*=\"adsterra\"],iframe[src*=\"propellerads\"]' "
            + "+ '{display:none !important; visibility:hidden !important; height:0 !important;}' "
            + "+ '.ad-container,.ad-banner,.ad-wrapper{display:none !important;}'; "
            + "try{ var st = document.createElement('style'); st.textContent = css; "
            + "(document.head || document.documentElement).appendChild(st); }catch(e){} "
            + "try{ var bcss = (window.AndroidAdBlock && window.AndroidAdBlock.getCosmeticCss) "
            + " ? window.AndroidAdBlock.getCosmeticCss() : ''; "
            + "if(bcss){ var st2 = document.createElement('style'); st2.textContent = bcss; "
            + "(document.head || document.documentElement).appendChild(st2); } }catch(e){} "
            + "function isAdSrc(s){ s = (s || '').toLowerCase(); "
            + "return s.indexOf('doubleclick')>=0 || s.indexOf('googlesyndication')>=0 "
            + " || s.indexOf('taboola')>=0 || s.indexOf('outbrain')>=0 "
            + " || s.indexOf('adnxs')>=0 || s.indexOf('amazon-adsystem')>=0 "
            + " || s.indexOf('criteo')>=0 || s.indexOf('pubmatic')>=0 "
            + " || s.indexOf('popads')>=0 || s.indexOf('adsterra')>=0 "
            + " || s.indexOf('propellerads')>=0 || s.indexOf('adsense')>=0; } "
            + "function hideAds(){ "
            + "try{ var f = document.querySelectorAll('iframe'); "
            + "for(var i=0;i<f.length;i++){ if(isAdSrc(f[i].src)){ f[i].remove(); } } "
            + "var g = document.querySelectorAll('.adsbygoogle,[id^=\"google_ads\"]'); "
            + "for(var j=0;j<g.length;j++){ g[j].remove(); } "
            + "}catch(e){} } "
            + "hideAds(); "
            + "try{ if(document.body && window.MutationObserver){ "
            + "var obs = new MutationObserver(function(){ hideAds(); }); "
            + "obs.observe(document.body, {childList:true, subtree:true}); "
            + "} }catch(e){} "
            + "})();";

    private static final int CHUNK_SIZE = 3500;

    private WebView webView;
    private String lastPromptedClipboard = null;
    private boolean linkDialogOpen = false;

    // v6: last-page restore. Stored in SharedPreferences (on-device only).
    private static final String PREFS_NAME = "wtr_prefs";
    private static final String KEY_LAST_URL = "last_url";
    private static final String KEY_LAST_SCROLL = "last_scroll";
    private String pendingRestoreUrl = null;
    private int pendingRestoreScroll = 0;
    private TextToSpeech tts;
    private boolean ttsReady = false;
    private TtsBridge bridge;

    // v12: voice selection. Null = use the phone's own default TTS
    // voice (the one set in Android Settings > Text-to-speech).
    // A saved voice name is used for BOTH the offline player and
    // the online speechSynthesis polyfill.
    private static final String KEY_TTS_VOICE = "tts_voice_name";
    private String chosenVoiceName = null;

    // v7: offline download + offline reader + offline TTS.
    private boolean offlineMode = false;
    private String offlineTitle = null;
    private String offlineText = null;
    private List<String> offlineChunks = null;
    private int offlineIndex = 0;
    private int offlineGen = 0;
    private boolean offlineSpeaking = false;
    private Button offlineListenBtn = null; // v7-v9 button; replaced by the v10 player bar.
    // v10: offline player like the site's TTS bar.
    private LinearLayout offlinePlayerBar = null;
    private TextView offlinePlayerTitle = null;
    private TextView offlinePlayerSpeed = null;
    private Button offlinePlayPauseBtn = null;
    private boolean offlinePaused = false;
    private float offlineSpeed = 1.0f;
    private List<String> offlineSentences = null;
    private List<JSONObject> offlineChapterAsc = null;
    private int offlineChapterPos = -1;
    private String offlineCurrentUrl = null;
    private static final String KEY_OFFLINE_SPEED = "offline_speed";
    private static final String KEY_OFFLINE_RESUME_PREFIX = "offline_resume_";

    // v14 fields -----------------------------------------------------
    // Sleep timer: Handler-based, only while the app is alive.
    private static final String KEY_SLEEP_TIMER = "sleep_timer_min";
    private int sleepMinutes = 0;
    private long sleepEndMillis = 0;
    private long sleepRemainingMillis = 0;
    private Handler sleepHandler = new Handler(Looper.getMainLooper());
    private Runnable sleepTickRunnable = new Runnable() {
        @Override public void run() { sleepTick(); }
    };
    // Auto-download next chapters on WiFi.
    private static final String KEY_AUTO_DL_WIFI = "auto_dl_wifi";
    private static final Pattern CHAPTER_NUM_PATTERN =
            Pattern.compile("/chapter[-/](\\d+)");
    private WebView hiddenWebView = null;
    private List<String> autoDlQueue = new ArrayList<>();
    private boolean autoDlActive = false;
    private int autoDlBudget = 0;
    private int autoDlSavedCount = 0;
    private String autoDlCurrentUrl = null;
    private int autoDlGen = 0;
    // Notification / lock-screen controls for offline TTS.
    private static final String TTS_CHANNEL_ID = "wtr_tts";
    private static final int TTS_NOTIF_ID = 1001;
    private static final String ACTION_TTS = "com.muse.wtrlab.TTS_ACTION";
    private BroadcastReceiver ttsActionReceiver = null;
    // Font size + brightness sliders.
    private static final String KEY_FONT_SIZE = "font_size_px";
    private static final String KEY_BRIGHTNESS = "brightness_pref";
    private int fontSizePx = 19;
    private float brightnessPref = -1f; // <0 = follow battery saver / system

    // v9: battery saver ("Mode Hemat Baterai"), persisted on-device.
    private static final String KEY_BATTERY_SAVER = "battery_saver";
    private boolean batterySaverOn = false;


    // ------------------------------------------------------------------
    // Battery saver (v9, "Mode Hemat Baterai").
    //
    // When ON: dark theme injected into the WebView (with a
    // MutationObserver so the SPA re-adding nodes cannot drop it),
    // screen brightness lowered while this app is in the foreground,
    // images blocked (saves data + rendering work on a 3 GB phone),
    // and animations / smooth scrolling disabled via CSS.
    // When OFF: the dark style element is removed and image loading
    // + normal brightness are restored. No wake lock is ever held.
    // ------------------------------------------------------------------
    // v9 eye-comfort: warm dark (sepia-ish) instead of stark black,
    // cream text instead of glaring white, larger font + roomy
    // line-height so the eyes tire less. Reading hurts his eyes —
    // that is why he listens to novels in the first place.
    private static final String DARK_CSS =
            "html{background:#1a1611 !important;}"
            + "body{background:#1a1611 !important;color:#e8e0d0 !important;"
            + "font-size:19px !important;line-height:1.9 !important;}"
            + "p,div,span,li,td,th{color:#e8e0d0 !important;line-height:1.9 !important;}"
            + "h1,h2,h3,h4,h5,h6{color:#f2e9d8 !important;line-height:1.6 !important;}"
            + "a{color:#f0c98a !important;}"
            + "img,video{opacity:0.85 !important;}"
            + "*{animation:none !important;transition:none !important;"
            + "scroll-behavior:auto !important;}";

    private static final String DARK_JS =
            "(function(){"
            + "if(window.__wtrDarkApplied){return;}"
            + "window.__wtrDarkApplied = true;"
            + "var st = document.createElement('style');"
            + "st.id = '__wtrDarkStyle';"
            + "st.textContent = '" + DARK_CSS.replace("'", "\\'") + "';"
            + "(document.head || document.documentElement).appendChild(st);"
            + "try{"
            + "var obs = new MutationObserver(function(){"
            + "if(!document.getElementById('__wtrDarkStyle')){"
            + "(document.head || document.documentElement).appendChild(st);"
            + "}});"
            + "obs.observe(document.documentElement, {childList:true, subtree:true});"
            + "}catch(e){}"
            + "try{"
            + "if(!document.getElementById('__wtrWarmOverlay')){"
            + "var ov = document.createElement('div');"
            + "ov.id = '__wtrWarmOverlay';"
            + "ov.style.cssText = 'position:fixed;top:0;left:0;right:0;bottom:0;"
            + "background:rgba(255,180,80,0.07);pointer-events:none;z-index:2147483647;';"
            + "(document.body || document.documentElement).appendChild(ov);"
            + "}}catch(e){}"
            + "})();";

    private static final String REMOVE_DARK_JS =
            "(function(){"
            + "window.__wtrDarkApplied = false;"
            + "try{var st = document.getElementById('__wtrDarkStyle');"
            + "if(st){st.remove();}}catch(e){}"
            + "try{var ov = document.getElementById('__wtrWarmOverlay');"
            + "if(ov){ov.remove();}}catch(e){}"
            + "})();";

    // v14: font size + brightness (persisted, applied on launch and
    // in the offline reader too).
    private int loadFontSize() {
        try {
            return getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .getInt(KEY_FONT_SIZE, 19);
        } catch (Exception ignored) {
            return 19;
        }
    }

    private void saveFontSize(int px) {
        try {
            getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .edit().putInt(KEY_FONT_SIZE, px).apply();
        } catch (Exception ignored) {
        }
    }

    private float loadBrightnessPref() {
        try {
            return getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .getFloat(KEY_BRIGHTNESS, -1f);
        } catch (Exception ignored) {
            return -1f;
        }
    }

    private void saveBrightnessPref(float b) {
        try {
            getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .edit().putFloat(KEY_BRIGHTNESS, b).apply();
        } catch (Exception ignored) {
        }
    }

    /** Effective screen brightness: the slider value if the user set
     * one, else 0.25 with the battery saver on, else system (-1). */
    private float getEffectiveBrightness() {
        if (brightnessPref >= 0f) {
            return brightnessPref;
        }
        return batterySaverOn ? 0.25f : -1f;
    }

    /** Brightness shown on the slider: explicit value, else the
     * effective one (saver 25%, otherwise 100%). */
    private float brightnessForSlider() {
        if (brightnessPref >= 0f) {
            return brightnessPref;
        }
        return batterySaverOn ? 0.25f : 1.0f;
    }

    private void applyFontSize() {
        try {
            if (webView != null) {
                webView.getSettings().setTextZoom((int) (fontSizePx / 16f * 100));
            }
        } catch (Exception ignored) {
        }
    }

    /** Dark CSS with the user's current font size (v9 CSS was fixed 19px). */
    private String buildDarkCss() {
        return DARK_CSS.replace("font-size:19px", "font-size:" + fontSizePx + "px");
    }

    private String buildDarkJs() {
        return "(function(){"
                + "if(window.__wtrDarkApplied){return;}"
                + "window.__wtrDarkApplied = true;"
                + "var st = document.createElement('style');"
                + "st.id = '__wtrDarkStyle';"
                + "st.textContent = '" + buildDarkCss().replace("'", "\\'") + "';"
                + "(document.head || document.documentElement).appendChild(st);"
                + "try{"
                + "var obs = new MutationObserver(function(){"
                + "if(!document.getElementById('__wtrDarkStyle')){"
                + "(document.head || document.documentElement).appendChild(st);"
                + "}});"
                + "obs.observe(document.documentElement, {childList:true, subtree:true});"
                + "}catch(e){}"
                + "try{"
                + "if(!document.getElementById('__wtrWarmOverlay')){"
                + "var ov = document.createElement('div');"
                + "ov.id = '__wtrWarmOverlay';"
                + "ov.style.cssText = 'position:fixed;top:0;left:0;right:0;bottom:0;"
                + "background:rgba(255,180,80,0.07);pointer-events:none;z-index:2147483647;';"
                + "(document.body || document.documentElement).appendChild(ov);"
                + "}}catch(e){}"
                + "})();";
    }

    /** "Ukuran Font & Cahaya" dialog: two sliders, live preview. */
    private void showFontBrightnessDialog() {
        final Dialog dialog = new Dialog(this);
        dialog.setTitle("Ukuran Font & Cahaya");
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (16 * getResources().getDisplayMetrics().density);
        root.setPadding(pad, pad, pad, pad);

        final TextView fontLabel = new TextView(this);
        fontLabel.setText("Ukuran font: " + fontSizePx);
        root.addView(fontLabel);
        SeekBar fontBar = new SeekBar(this);
        fontBar.setMax(12); // 14..26
        fontBar.setProgress(Math.max(0, Math.min(12, fontSizePx - 14)));
        fontBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar sb, int p, boolean fromUser) {
                fontSizePx = 14 + p;
                fontLabel.setText("Ukuran font: " + fontSizePx);
                applyFontSize();
                if (batterySaverOn && webView != null && !offlineMode) {
                    webView.evaluateJavascript(buildDarkJs(), null);
                }
            }
            @Override public void onStartTrackingTouch(SeekBar sb) {}
            @Override public void onStopTrackingTouch(SeekBar sb) {
                saveFontSize(fontSizePx);
            }
        });
        root.addView(fontBar);

        final TextView brightLabel = new TextView(this);
        brightLabel.setText("Cahaya: " + Math.round(brightnessForSlider() * 100) + "%");
        root.addView(brightLabel);
        SeekBar brightBar = new SeekBar(this);
        brightBar.setMax(90); // 10%..100%
        brightBar.setProgress(Math.max(0, Math.min(90, Math.round(brightnessForSlider() * 100) - 10)));
        brightBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar sb, int p, boolean fromUser) {
                brightnessPref = (10 + p) / 100f;
                brightLabel.setText("Cahaya: " + (10 + p) + "%");
                applyBatterySaver();
            }
            @Override public void onStartTrackingTouch(SeekBar sb) {}
            @Override public void onStopTrackingTouch(SeekBar sb) {
                saveBrightnessPref(brightnessPref);
            }
        });
        root.addView(brightBar);

        TextView hint = new TextView(this);
        hint.setText("Cahaya di sini hanya untuk aplikasi ini. Matikan layar saat mendengarkan offline untuk hemat baterai.");
        hint.setTextSize(13);
        root.addView(hint);

        Button closeBtn = new Button(this);
        closeBtn.setText("Tutup");
        closeBtn.setOnClickListener(v -> dialog.dismiss());
        root.addView(closeBtn);
        dialog.setContentView(root);
        dialog.show();
    }

    // ---- Sleep timer (v14) -------------------------------------------
    private int loadSleepTimer() {
        try {
            return getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .getInt(KEY_SLEEP_TIMER, 0);
        } catch (Exception ignored) {
            return 0;
        }
    }

    private void saveSleepTimerChoice(int minutes) {
        try {
            getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .edit().putInt(KEY_SLEEP_TIMER, minutes).apply();
        } catch (Exception ignored) {
        }
    }

    /** Set (or cancel with 0) the sleep timer. Counting starts when
     * TTS starts playing; pausing pauses the countdown too. */
    private void setSleepTimer(int minutes) {
        cancelSleepTimer();
        sleepMinutes = minutes;
        saveSleepTimerChoice(minutes);
        if (minutes <= 0) {
            updateOfflinePlayer();
            return;
        }
        if (offlineSpeaking && !offlinePaused) {
            sleepEndMillis = System.currentTimeMillis() + minutes * 60000L;
            sleepHandler.postDelayed(sleepTickRunnable, 30000);
        }
        Toast.makeText(this, "Sleep timer: " + minutes + " menit.",
                Toast.LENGTH_SHORT).show();
        updateOfflinePlayer();
    }

    private void startSleepCountdownIfArmed() {
        if (sleepMinutes > 0 && sleepEndMillis <= 0 && sleepRemainingMillis <= 0) {
            sleepEndMillis = System.currentTimeMillis() + sleepMinutes * 60000L;
            sleepHandler.postDelayed(sleepTickRunnable, 30000);
        }
    }

    private void pauseSleepTimer() {
        if (sleepEndMillis > 0) {
            sleepRemainingMillis = Math.max(0, sleepEndMillis - System.currentTimeMillis());
            sleepEndMillis = 0;
            sleepHandler.removeCallbacks(sleepTickRunnable);
        }
    }

    private void resumeSleepTimer() {
        if (sleepMinutes > 0 && sleepRemainingMillis > 0) {
            sleepEndMillis = System.currentTimeMillis() + sleepRemainingMillis;
            sleepRemainingMillis = 0;
            sleepHandler.postDelayed(sleepTickRunnable, 30000);
        }
    }

    private void cancelSleepTimer() {
        sleepHandler.removeCallbacks(sleepTickRunnable);
        sleepEndMillis = 0;
        sleepRemainingMillis = 0;
        sleepMinutes = 0;
    }

    private void sleepTick() {
        if (sleepEndMillis <= 0) {
            return;
        }
        long rem = sleepEndMillis - System.currentTimeMillis();
        if (rem <= 0) {
            sleepEndMillis = 0;
            sleepRemainingMillis = 0;
            sleepMinutes = 0;
            saveSleepTimerChoice(0);
            stopOfflineTts();
            Toast.makeText(this, "Sleep timer habis \u2014 TTS berhenti.",
                    Toast.LENGTH_LONG).show();
            return;
        }
        updateOfflinePlayer();
        sleepHandler.postDelayed(sleepTickRunnable, 30000);
    }

    private void showSleepTimerDialog() {
        final int[] values = {0, 15, 30, 60};
        String[] labels = {"Mati", "15 menit", "30 menit", "60 menit"};
        int checked = 0;
        for (int i = 0; i < values.length; i++) {
            if (values[i] == sleepMinutes) {
                checked = i;
            }
        }
        new AlertDialog.Builder(this)
                .setTitle("Sleep Timer")
                .setSingleChoiceItems(labels, checked, (dialog, which) -> {
                    setSleepTimer(values[which]);
                    dialog.dismiss();
                })
                .setNegativeButton("Tutup", null)
                .show();
    }

    private String sleepTimerLabel() {
        if (sleepMinutes <= 0) {
            return "Mati";
        }
        return sleepMinutes + " mnt";
    }

    private boolean isBatterySaverOn() {
        try {
            return getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .getBoolean(KEY_BATTERY_SAVER, false);
        } catch (Exception ignored) {
            return false;
        }
    }

    private void setBatterySaver(boolean on) {
        batterySaverOn = on;
        try {
            getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .edit().putBoolean(KEY_BATTERY_SAVER, on).apply();
        } catch (Exception ignored) {
        }
        applyBatterySaver();
        Toast.makeText(this,
                on ? "Mode Hemat Baterai & Nyaman Mata nyala — tema hangat gelap, font besar, gambar mati, layar diredupkan."
                        : "Mode Hemat Baterai & Nyaman Mata mati — tampilan normal.",
                Toast.LENGTH_LONG).show();
    }

    /** Applies the current saver state: brightness, image loading,
     * and the dark theme in the WebView. Safe to call repeatedly. */
    private void applyBatterySaver() {
        // Screen brightness while this app is in the foreground.
        // 0.25f is dim but still readable indoors; -1 restores system brightness.
        try {
            android.view.WindowManager.LayoutParams lp = getWindow().getAttributes();
            lp.screenBrightness = getEffectiveBrightness();
            getWindow().setAttributes(lp);
        } catch (Exception ignored) {
        }
        // Images: blocking them saves data and rendering work.
        try {
            if (webView != null) {
                WebSettings ws = webView.getSettings();
                ws.setBlockNetworkImage(batterySaverOn);
                ws.setLoadsImagesAutomatically(!batterySaverOn);
            }
        } catch (Exception ignored) {
        }
        // Dark theme in the live page (online view only; the offline
        // reader is a local page and is left as-is).
        try {
            if (webView != null && !offlineMode) {
                webView.evaluateJavascript(batterySaverOn ? buildDarkJs() : REMOVE_DARK_JS, null);
            }
        } catch (Exception ignored) {
        }
    }

    // ---- Notification / lock-screen controls (v14) ------------------
    private void createTtsNotificationChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            try {
                NotificationChannel ch = new NotificationChannel(
                        TTS_CHANNEL_ID, "Pemutar Offline",
                        NotificationManager.IMPORTANCE_LOW);
                ch.setDescription("Kontrol play/pause TTS offline dari notifikasi.");
                NotificationManager nm = (NotificationManager)
                        getSystemService(Context.NOTIFICATION_SERVICE);
                if (nm != null) {
                    nm.createNotificationChannel(ch);
                }
            } catch (Exception ignored) {
            }
        }
    }

    private void registerTtsActionReceiver() {
        ttsActionReceiver = new BroadcastReceiver() {
            @Override public void onReceive(Context context, Intent intent) {
                if (intent == null) {
                    return;
                }
                String cmd = intent.getStringExtra("cmd");
                if ("toggle".equals(cmd)) {
                    if (offlineMode) {
                        toggleOfflinePlayPause();
                    }
                } else if ("stop".equals(cmd)) {
                    stopOfflineTts();
                }
            }
        };
        try {
            IntentFilter f = new IntentFilter(ACTION_TTS);
            if (Build.VERSION.SDK_INT >= 33) {
                registerReceiver(ttsActionReceiver, f, Context.RECEIVER_NOT_EXPORTED);
            } else {
                registerReceiver(ttsActionReceiver, f);
            }
        } catch (Exception ignored) {
        }
    }

    private PendingIntent ttsActionPendingIntent(String cmd, int reqCode) {
        Intent i = new Intent(ACTION_TTS);
        i.putExtra("cmd", cmd);
        i.setPackage(getPackageName());
        return PendingIntent.getBroadcast(this, reqCode, i,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    /** Plain (non-foreground-service) notification while offline TTS
     * plays. Tapping an action sends a broadcast back to the Activity;
     * no service is used, so controls only work while the app is alive
     * — which is also true of the in-process TTS itself. */
    private void updateOfflineNotification() {
        NotificationManager nm = (NotificationManager)
                getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) {
            return;
        }
        if (!offlineMode || !offlineSpeaking) {
            try {
                nm.cancel(TTS_NOTIF_ID);
            } catch (Exception ignored) {
            }
            return;
        }
        try {
            Notification.Builder b;
            if (Build.VERSION.SDK_INT >= 26) {
                b = new Notification.Builder(this, TTS_CHANNEL_ID);
            } else {
                b = new Notification.Builder(this);
            }
            String label = offlineTitle != null ? offlineTitle : "Chapter Offline";
            String sub = "Kalimat ke-" + (offlineIndex + 1)
                    + (offlineSentences != null ? " dari " + offlineSentences.size() : "")
                    + " \u2022 " + formatSpeed(offlineSpeed);
            b.setSmallIcon(android.R.drawable.ic_media_play);
            b.setContentTitle(label);
            b.setContentText(sub);
            b.setOngoing(true);
            b.setOnlyAlertOnce(true);
            Intent open = new Intent(this, MainActivity.class);
            open.setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP);
            b.setContentIntent(PendingIntent.getActivity(this, 0, open,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));
            if (Build.VERSION.SDK_INT >= 23) {
                b.addAction(0, offlinePaused ? "\u25b6 Lanjut" : "\u23f8 Jeda",
                        ttsActionPendingIntent("toggle", 1));
                b.addAction(0, "\u25a0 Berhenti", ttsActionPendingIntent("stop", 2));
            }
            nm.notify(TTS_NOTIF_ID, b.build());
        } catch (Exception ignored) {
        }
    }

    private void cancelOfflineNotification() {
        try {
            NotificationManager nm = (NotificationManager)
                    getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null) {
                nm.cancel(TTS_NOTIF_ID);
            }
        } catch (Exception ignored) {
        }
    }

    // ---- Bookmark + reading history per novel (v14) -------------------
    private File novelsFile() {
        return new File(getFilesDir(), "novels.json");
    }

    private JSONArray loadNovels() {
        try {
            File f = novelsFile();
            if (!f.exists()) {
                return new JSONArray();
            }
            byte[] buf = new byte[(int) f.length()];
            try (FileInputStream in = new FileInputStream(f)) {
                int read = 0;
                while (read < buf.length) {
                    int n = in.read(buf, read, buf.length - read);
                    if (n < 0) {
                        break;
                    }
                    read += n;
                }
            }
            return new JSONArray(new String(buf, "UTF-8"));
        } catch (Exception ignored) {
            return new JSONArray();
        }
    }

    private void saveNovels(JSONArray arr) {
        try (FileOutputStream out = new FileOutputStream(novelsFile())) {
            out.write(arr.toString().getBytes("UTF-8"));
        } catch (Exception ignored) {
        }
    }

    /** Novel detail URL from any chapter/TTS page URL, or null. */
    private static String novelDetailUrl(String url) {
        if (url == null) {
            return null;
        }
        Matcher m = Pattern.compile(
                "^(https://wtr-lab\\.com/[^/]+/novel/\\d+/[^/?#]+)").matcher(url);
        return m.find() ? m.group(1) : null;
    }

    private static String novelTitleFromSlug(String detailUrl) {
        try {
            String slug = detailUrl.substring(detailUrl.lastIndexOf('/') + 1);
            String[] words = slug.split("-");
            StringBuilder sb = new StringBuilder();
            for (String w : words) {
                if (w.isEmpty()) {
                    continue;
                }
                if (sb.length() > 0) {
                    sb.append(' ');
                }
                sb.append(Character.toUpperCase(w.charAt(0)));
                if (w.length() > 1) {
                    sb.append(w.substring(1));
                }
            }
            return sb.length() > 0 ? sb.toString() : detailUrl;
        } catch (Exception ignored) {
            return detailUrl;
        }
    }

    private static String chapterLabelFromUrl(String url) {
        if (url == null) {
            return "Bab";
        }
        Matcher m = CHAPTER_NUM_PATTERN.matcher(url);
        if (m.find()) {
            return "Chapter " + m.group(1);
        }
        if (url.contains("/tts")) {
            return "Mode TTS";
        }
        return "Bab";
    }

    /** Record (or update) the novel in the local history list. Called
     * on every novel/chapter page load. Local only, no account. */
    private void recordNovelHistory(String url) {
        if (url == null || url.contains("/novel-list")) {
            return;
        }
        String detail = novelDetailUrl(url);
        if (detail == null) {
            return;
        }
        try {
            JSONArray arr = loadNovels();
            JSONObject found = null;
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o != null && detail.equals(o.optString("novelUrl", ""))) {
                    found = o;
                    break;
                }
            }
            if (found == null) {
                found = new JSONObject();
                found.put("novelUrl", detail);
                found.put("novelTitle", novelTitleFromSlug(detail));
                found.put("bookmarked", false);
                arr.put(found);
            }
            found.put("lastChapterUrl", url);
            found.put("lastChapterLabel", chapterLabelFromUrl(url));
            found.put("lastReadAt", System.currentTimeMillis());
            saveNovels(arr);
        } catch (Exception ignored) {
        }
    }

    private void toggleBookmarkCurrentNovel() {
        String url = webView != null ? webView.getUrl() : null;
        String detail = novelDetailUrl(url);
        if (detail == null) {
            Toast.makeText(this, "Buka halaman novel dulu, baru bookmark.",
                    Toast.LENGTH_SHORT).show();
            return;
        }
        try {
            JSONArray arr = loadNovels();
            JSONObject found = null;
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o != null && detail.equals(o.optString("novelUrl", ""))) {
                    found = o;
                    break;
                }
            }
            if (found == null) {
                recordNovelHistory(url);
                arr = loadNovels();
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject o = arr.optJSONObject(i);
                    if (o != null && detail.equals(o.optString("novelUrl", ""))) {
                        found = o;
                        break;
                    }
                }
            }
            if (found == null) {
                return;
            }
            boolean now = !found.optBoolean("bookmarked", false);
            found.put("bookmarked", now);
            saveNovels(arr);
            Toast.makeText(this, now ? "\u2605 Novel di-bookmark."
                    : "Bookmark dihapus.", Toast.LENGTH_SHORT).show();
        } catch (Exception ignored) {
        }
    }

    /** "Novel Saya / Bookmark": bookmarked novels first, then the rest
     * by last-read date. Tap a novel to open its last chapter. */
    private void showNovelsDialog() {
        JSONArray arr = loadNovels();
        List<JSONObject> list = new ArrayList<>();
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o != null) {
                list.add(o);
            }
        }
        if (list.isEmpty()) {
            Toast.makeText(this,
                    "Belum ada novel. Buka novel di WTR-Lab dulu, nanti muncul di sini.",
                    Toast.LENGTH_LONG).show();
            return;
        }
        list.sort((a, b) -> {
            boolean ba = a.optBoolean("bookmarked", false);
            boolean bb = b.optBoolean("bookmarked", false);
            if (ba != bb) {
                return ba ? -1 : 1;
            }
            return Long.compare(b.optLong("lastReadAt", 0), a.optLong("lastReadAt", 0));
        });
        final Dialog dialog = new Dialog(this);
        dialog.setTitle("Novel Saya");
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (16 * getResources().getDisplayMetrics().density);
        root.setPadding(pad, pad, pad, pad);
        ScrollView scroll = new ScrollView(this);
        LinearLayout listView = new LinearLayout(this);
        listView.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(listView);
        int listH = (int) (360 * getResources().getDisplayMetrics().density);
        root.addView(scroll, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, listH));
        SimpleDateFormat fmt = new SimpleDateFormat("dd MMM yyyy HH:mm", Locale.getDefault());
        for (int i = 0; i < list.size(); i++) {
            final JSONObject o = list.get(i);
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            int vpad = (int) (8 * getResources().getDisplayMetrics().density);
            row.setPadding(0, vpad, 0, vpad);
            TextView label = new TextView(this);
            String star = o.optBoolean("bookmarked", false) ? "\u2605 " : "";
            label.setText(star + o.optString("novelTitle", "Novel")
                    + "\nTerakhir: " + o.optString("lastChapterLabel", "Bab")
                    + " \u2022 " + fmt.format(new Date(o.optLong("lastReadAt", 0))));
            label.setTextSize(15);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,
                    LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            label.setLayoutParams(lp);
            label.setOnClickListener(v -> {
                dialog.dismiss();
                String lastUrl = o.optString("lastChapterUrl", "");
                if (!lastUrl.isEmpty() && webView != null) {
                    if (offlineMode) {
                        exitOfflineMode();
                    }
                    webView.loadUrl(lastUrl);
                }
            });
            row.addView(label);
            Button starBtn = new Button(this);
            starBtn.setText(o.optBoolean("bookmarked", false) ? "\u2605" : "\u2606");
            starBtn.setOnClickListener(v -> {
                try {
                    JSONArray all = loadNovels();
                    for (int j = 0; j < all.length(); j++) {
                        JSONObject x = all.optJSONObject(j);
                        if (x != null && o.optString("novelUrl", "")
                                .equals(x.optString("novelUrl", ""))) {
                            x.put("bookmarked", !x.optBoolean("bookmarked", false));
                            break;
                        }
                    }
                    saveNovels(all);
                } catch (Exception ignored) {
                }
                dialog.dismiss();
                showNovelsDialog();
            });
            row.addView(starBtn);
            listView.addView(row);
        }
        Button closeBtn = new Button(this);
        closeBtn.setText("Tutup");
        closeBtn.setOnClickListener(v -> dialog.dismiss());
        root.addView(closeBtn);
        dialog.setContentView(root);
        dialog.show();
    }

    // ---- Auto-download next chapters on WiFi (v14) --------------------
    private boolean isAutoDlWifiOn() {
        try {
            return getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .getBoolean(KEY_AUTO_DL_WIFI, true);
        } catch (Exception ignored) {
            return true;
        }
    }

    private void setAutoDlWifi(boolean on) {
        try {
            getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .edit().putBoolean(KEY_AUTO_DL_WIFI, on).apply();
        } catch (Exception ignored) {
        }
        Toast.makeText(this, on
                ? "Auto-download WiFi nyala \u2014 2 chapter berikutnya di-download otomatis saat WiFi."
                : "Auto-download WiFi mati \u2014 hanya chapter ini yang di-download.",
                Toast.LENGTH_LONG).show();
    }

    private boolean isOnWifi() {
        try {
            ConnectivityManager cm = (ConnectivityManager)
                    getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm == null) {
                return false;
            }
            if (Build.VERSION.SDK_INT >= 23) {
                android.net.Network net = cm.getActiveNetwork();
                if (net == null) {
                    return false;
                }
                android.net.NetworkCapabilities caps = cm.getNetworkCapabilities(net);
                return caps != null
                        && caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI);
            } else {
                NetworkInfo info = cm.getActiveNetworkInfo();
                return info != null && info.isConnected()
                        && info.getType() == ConnectivityManager.TYPE_WIFI;
            }
        } catch (Exception ignored) {
            return false;
        }
    }

    /** Save one chapter (shared by manual + auto download). */
    private boolean saveOfflineChapterFile(String title, String text, String url) {
        try {
            JSONObject saved = new JSONObject();
            saved.put("title", title == null || title.isEmpty() ? url : title);
            saved.put("url", url);
            saved.put("savedAt", System.currentTimeMillis());
            saved.put("text", text);
            File f = new File(offlineDir(), sha256Hex(url) + ".json");
            try (FileOutputStream out = new FileOutputStream(f)) {
                out.write(saved.toString().getBytes("UTF-8"));
            }
            return true;
        } catch (Exception ignored) {
            return false;
        }
    }

    private boolean isChapterSaved(String url) {
        if (url == null || url.isEmpty()) {
            return false;
        }
        return new File(offlineDir(), sha256Hex(url) + ".json").exists();
    }

    private static String parseJsStringResult(String value) {
        if (value == null) {
            return "";
        }
        String v = value.trim();
        if (v.equals("null") || v.isEmpty()) {
            return "";
        }
        try {
            Object tok = new org.json.JSONTokener(v).nextValue();
            if (tok instanceof String) {
                return (String) tok;
            }
        } catch (Exception ignored) {
        }
        if (v.length() >= 2 && v.startsWith("\"") && v.endsWith("\"")) {
            return v.substring(1, v.length() - 1);
        }
        return v;
    }

    /** After a manual download, queue the next 2 chapters — WiFi only,
     * never on mobile data (kuota!). Chapter-number pages derive the
     * next URLs directly; TTS pages look for the site's "next chapter"
     * link instead. */
    private void maybeAutoDownloadNext(String url) {
        if (!isAutoDlWifiOn()) {
            return;
        }
        if (!isOnWifi()) {
            Toast.makeText(this,
                    "Chapter berikutnya auto-download saat WiFi.",
                    Toast.LENGTH_SHORT).show();
            return;
        }
        Matcher m = CHAPTER_NUM_PATTERN.matcher(url);
        if (m.find()) {
            try {
                int n = Integer.parseInt(m.group(1));
                String base = url.substring(0, m.start(1));
                String tail = url.substring(m.end(1));
                List<String> next = new ArrayList<>();
                next.add(base + (n + 1) + tail);
                next.add(base + (n + 2) + tail);
                startAutoDownload(next);
            } catch (Exception ignored) {
            }
            return;
        }
        if (url.contains("/tts") && webView != null) {
            webView.evaluateJavascript(
                    "(function(){var as=document.querySelectorAll('a[href*=\"/chapter-\"]');"
                    + "for(var i=0;i<as.length;i++){var t=(as[i].innerText||'').toLowerCase();"
                    + "if(t.indexOf('next')>=0||t.indexOf('berikut')>=0"
                    + "||t.trim()==='>'||t.trim()==='>>'||t.trim()==='\u203a'){return as[i].href;}}"
                    + "return '';})()",
                    value -> {
                        String nextUrl = parseJsStringResult(value);
                        if (nextUrl != null && !nextUrl.isEmpty()
                                && nextUrl.contains("wtr-lab.com")) {
                            List<String> next = new ArrayList<>();
                            next.add(nextUrl);
                            startAutoDownload(next);
                        }
                    });
        }
    }

    private void startAutoDownload(List<String> urls) {
        List<String> fresh = new ArrayList<>();
        for (String u : urls) {
            if (u != null && !u.isEmpty() && !isChapterSaved(u)
                    && !autoDlQueue.contains(u)) {
                fresh.add(u);
            }
        }
        if (fresh.isEmpty()) {
            return;
        }
        autoDlQueue.addAll(fresh);
        autoDlBudget = 2;
        autoDlSavedCount = 0;
        Toast.makeText(this, "Auto-download " + fresh.size()
                + " chapter berikutnya (WiFi)\u2026", Toast.LENGTH_SHORT).show();
        processAutoDlQueue();
    }

    private void processAutoDlQueue() {
        if (autoDlQueue.isEmpty()) {
            if (autoDlActive) {
                autoDlActive = false;
                if (autoDlSavedCount > 0) {
                    Toast.makeText(this, "Auto-download selesai: "
                            + autoDlSavedCount + " chapter tersimpan.",
                            Toast.LENGTH_LONG).show();
                }
            }
            return;
        }
        autoDlActive = true;
        String url = autoDlQueue.remove(0);
        if (isChapterSaved(url)) {
            processAutoDlQueue();
            return;
        }
        autoDlCurrentUrl = url;
        ensureHiddenWebView();
        final int gen = ++autoDlGen;
        hiddenWebView.loadUrl(url);
        hiddenWebView.postDelayed(() -> {
            if (autoDlActive && gen == autoDlGen
                    && url.equals(autoDlCurrentUrl)) {
                // Page never finished: skip it.
                processAutoDlQueue();
            }
        }, 30000);
    }

    private void ensureHiddenWebView() {
        if (hiddenWebView != null) {
            return;
        }
        hiddenWebView = new WebView(this);
        WebSettings s = hiddenWebView.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setBlockNetworkImage(true);
        hiddenWebView.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageFinished(WebView view, String url) {
                super.onPageFinished(view, url);
                if (!autoDlActive || !url.equals(autoDlCurrentUrl)) {
                    return;
                }
                view.postDelayed(() -> extractAndSaveAutoChapter(url), 800);
            }

            @Override
            public void onReceivedError(WebView view, WebResourceRequest request,
                                        android.webkit.WebResourceError error) {
                super.onReceivedError(view, request, error);
                if (autoDlActive) {
                    processAutoDlQueue();
                }
            }
        });
    }

    /** Extract + save one auto-downloaded chapter, then chain its
     * successor while the budget (2 per manual download) lasts. */
    private void extractAndSaveAutoChapter(final String url) {
        if (hiddenWebView == null || !autoDlActive
                || !url.equals(autoDlCurrentUrl)) {
            return;
        }
        hiddenWebView.evaluateJavascript(EXTRACT_CHAPTER_JS, value -> {
            boolean saved = false;
            try {
                JSONObject obj = parseJsObjectResult(value);
                if (obj != null) {
                    String text = obj.optString("text", "").trim();
                    String title = obj.optString("title", "").trim();
                    if (text.length() >= 200) {
                        saved = saveOfflineChapterFile(title, text, url);
                    }
                }
            } catch (Exception ignored) {
            }
            if (saved) {
                autoDlSavedCount++;
                // Chain: a saved chapter-N page yields chapter N+1.
                if (autoDlBudget > 0) {
                    Matcher m = CHAPTER_NUM_PATTERN.matcher(url);
                    if (m.find()) {
                        try {
                            int n = Integer.parseInt(m.group(1));
                            String next = url.substring(0, m.start(1))
                                    + (n + 1) + url.substring(m.end(1));
                            if (!isChapterSaved(next) && !autoDlQueue.contains(next)) {
                                autoDlQueue.add(next);
                                autoDlBudget--;
                            }
                        } catch (Exception ignored) {
                        }
                    }
                }
            }
            processAutoDlQueue();
        });
    }

    // ------------------------------------------------------------------
    // speechSynthesis polyfill (injected into every loaded page).
    // Pure ASCII JavaScript; defines window.speechSynthesis and
    // window.SpeechSynthesisUtterance backed by the AndroidTTS bridge.
    // ------------------------------------------------------------------
    private static final String POLYFILL_JS =
            "(function(){"
            + "if(window.speechSynthesis && window.speechSynthesis.__wtrPolyfill){return;}"
            + "var bridge = window.AndroidTTS;"
            + "if(!bridge){return;}"
            + "var nextId = 1;"
            + "var queue = [];"
            + "var current = null;"
            + "var speakingFlag = false;"
            + "var pausedFlag = false;"
            + "var listeners = {};"
            + "function Utterance(text){"
            + "this.text = text || '';"
            + "this.lang = '';"
            + "this.pitch = 1;"
            + "this.rate = 1;"
            + "this.volume = 1;"
            + "this.voice = null;"
            + "this.onstart = null; this.onend = null; this.onerror = null;"
            + "this.onpause = null; this.onresume = null; this.onboundary = null; this.onmark = null;"
            + "this.__id = 0;"
            + "}"
            + "function fire(utt, name){"
            + "var fn = utt ? utt[name] : null;"
            + "if(typeof fn === 'function'){ try{ fn.call(utt, {utterance: utt}); }catch(e){} }"
            + "var arr = listeners[name] ? listeners[name].slice() : [];"
            + "for(var i=0;i<arr.length;i++){ try{ arr[i].call(synth, {utterance: utt}); }catch(e){} }"
            + "}"
            + "function processQueue(){"
            + "if(speakingFlag || pausedFlag){return;}"
            + "var utt = queue.shift();"
            + "if(!utt){return;}"
            + "current = utt; speakingFlag = true;"
            + "fire(utt, 'onstart');"
            + "try{"
            + "var lang = utt.lang || (utt.voice && utt.voice.lang) || '';"
            + "var vname = (utt.voice && utt.voice.name) ? String(utt.voice.name) : '';"
            + "bridge.speak(String(utt.text), String(lang), Number(utt.rate)||1, Number(utt.pitch)||1, String(utt.__id), vname);"
            + "}catch(e){ speakingFlag=false; current=null; fire(utt,'onerror'); processQueue(); }"
            + "}"
            + "var synth = {"
            + "__wtrPolyfill: true,"
            + "speak: function(utt){"
            + "if(!utt){return;}"
            + "if(typeof utt === 'string'){ utt = new Utterance(utt); }"
            + "if(!utt.__id){ utt.__id = nextId++; }"
            + "queue.push(utt);"
            + "processQueue();"
            + "},"
            + "cancel: function(){"
            + "queue.length = 0;"
            + "try{ bridge.cancel(); }catch(e){}"
            + "speakingFlag = false; pausedFlag = false; current = null;"
            + "},"
            + "pause: function(){"
            + "if(!speakingFlag || pausedFlag){return;}"
            + "pausedFlag = true;"
            + "try{ bridge.pause(); }catch(e){}"
            + "if(current){ fire(current, 'onpause'); }"
            + "},"
            + "resume: function(){"
            + "if(!pausedFlag){return;}"
            + "pausedFlag = false;"
            + "try{ bridge.resume(); }catch(e){}"
            + "if(current){ fire(current, 'onresume'); }"
            + "},"
            + "getVoices: function(){"
            + "try{"
            + "var raw = bridge.getVoices();"
            + "var arr = raw ? JSON.parse(raw) : [];"
            + "return arr.map(function(v){ return {name: v.name, lang: v.lang, voiceURI: v.name, localService: !!v.local, default: !!v.def}; });"
            + "}catch(e){ return []; }"
            + "},"
            + "addEventListener: function(name, fn){ (listeners[name]=listeners[name]||[]).push(fn); },"
            + "removeEventListener: function(name, fn){ var a=listeners[name]; if(!a){return;} var i=a.indexOf(fn); if(i>=0){a.splice(i,1);} },"
            + "dispatchEvent: function(){ return true; }"
            + "};"
            + "Object.defineProperty(synth, 'speaking', {get: function(){ return speakingFlag; }});"
            + "Object.defineProperty(synth, 'pending', {get: function(){ return queue.length > 0; }});"
            + "Object.defineProperty(synth, 'paused', {get: function(){ return pausedFlag; }});"
            + "window.__wtrTtsOnEnd = function(id){"
            + "if(!current || String(current.__id) !== String(id)){ speakingFlag = false; processQueue(); return; }"
            + "var utt = current; current = null; speakingFlag = false;"
            + "fire(utt, 'onend');"
            + "processQueue();"
            + "};"
            + "window.__wtrTtsOnError = function(id){"
            + "if(!current || String(current.__id) !== String(id)){ speakingFlag = false; processQueue(); return; }"
            + "var utt = current; current = null; speakingFlag = false;"
            + "fire(utt, 'onerror');"
            + "processQueue();"
            + "};"
            + "window.SpeechSynthesisUtterance = Utterance;"
            + "window.speechSynthesis = synth;"
            + "try{"
            + "var ev = new Event('voiceschanged');"
            + "window.dispatchEvent(ev);"
            + "}catch(e){}"
            + "})();";



    // ------------------------------------------------------------------
    // Manual paste-link login (v5). Gmail opens magic links in its own
    // in-app browser, so the v4 intent-filter chooser never appears for
    // this user. He copies the link in Gmail (long-press > Copy link
    // address) and pastes it here instead. Only https wtr-lab.com URLs
    // are accepted — anything else is rejected with a toast. No token
    // or link is ever stored in the app or in any file.
    // ------------------------------------------------------------------
    private static final Pattern URL_PATTERN =
            Pattern.compile("https?://[^\\s\"'<>]+");

    /** First wtr-lab.com URL found in the given text, or null. */
    private static String extractWtrUrl(String text) {
        if (text == null) {
            return null;
        }
        Matcher m = URL_PATTERN.matcher(text);
        while (m.find()) {
            String u = m.group();
            if (u.contains("wtr-lab.com")) {
                return u;
            }
        }
        return null;
    }

    /** The clipboard text, if it contains a wtr-lab.com URL; else null. */
    private String clipboardWtrUrl() {
        try {
            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm == null || !cm.hasPrimaryClip()) {
                return null;
            }
            ClipData clip = cm.getPrimaryClip();
            if (clip == null || clip.getItemCount() == 0) {
                return null;
            }
            CharSequence cs = clip.getItemAt(0).coerceToText(this);
            if (cs == null) {
                return null;
            }
            return extractWtrUrl(cs.toString());
        } catch (Exception ignored) {
            return null;
        }
    }

    /** Same validation as deepLinkUrl, but for a pasted String. */
    private static String validatePastedUrl(String raw) {
        if (raw == null) {
            return null;
        }
        String u = raw.trim();
        if (u.isEmpty()) {
            return null;
        }
        // Allow pasting the whole copied text (e.g. with surrounding words):
        // pull the URL out of it first.
        String extracted = extractWtrUrl(u);
        if (extracted != null) {
            u = extracted;
        }
        Uri data;
        try {
            data = Uri.parse(u);
        } catch (Exception e) {
            return null;
        }
        String scheme = data.getScheme();
        String host = data.getHost();
        if (scheme == null || host == null) {
            return null;
        }
        if (!"https".equalsIgnoreCase(scheme)) {
            return null;
        }
        String h = host.toLowerCase(Locale.ROOT);
        if (!h.equals("wtr-lab.com") && !h.endsWith(".wtr-lab.com")) {
            return null;
        }
        return u;
    }

    private void openPastedLink(String raw) {
        String url = validatePastedUrl(raw);
        if (url == null) {
            Toast.makeText(this,
                    "Link tidak valid — hanya link wtr-lab.com (https) yang bisa dibuka.",
                    Toast.LENGTH_LONG).show();
            return;
        }
        lastPromptedClipboard = url;
        if (webView != null) {
            webView.loadUrl(url);
        }
        Toast.makeText(this, "Membuka link…", Toast.LENGTH_SHORT).show();
    }

    /** Dialog with an EditText + Tempel / Buka / Batal buttons. */
    private void showPasteLinkDialog() {
        if (linkDialogOpen) {
            return;
        }
        linkDialogOpen = true;
        final Dialog dialog = new Dialog(this);
        dialog.setTitle("Tempel Link Login");

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (16 * getResources().getDisplayMetrics().density);
        root.setPadding(pad, pad, pad, pad);

        TextView label = new TextView(this);
        label.setText("Tempel link login wtr-lab.com yang kamu salin dari Gmail:");
        root.addView(label);

        final EditText input = new EditText(this);
        input.setHint("https://wtr-lab.com/auth/magic-link?...");
        input.setSingleLine(false);
        input.setMinLines(2);
        String clip = clipboardWtrUrl();
        if (clip != null) {
            input.setText(clip);
            input.setSelection(clip.length());
        }
        root.addView(input);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.END);
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        bp.setMargins(8, 16, 0, 0);

        Button pasteBtn = new Button(this);
        pasteBtn.setText("Tempel");
        pasteBtn.setLayoutParams(bp);
        pasteBtn.setOnClickListener(v -> {
            String c = clipboardWtrUrl();
            if (c != null) {
                input.setText(c);
                input.setSelection(c.length());
            } else {
                Toast.makeText(this, "Clipboard tidak berisi link wtr-lab.com.",
                        Toast.LENGTH_SHORT).show();
            }
        });
        row.addView(pasteBtn);

        Button cancelBtn = new Button(this);
        cancelBtn.setText("Batal");
        cancelBtn.setLayoutParams(bp);
        cancelBtn.setOnClickListener(v -> dialog.dismiss());
        row.addView(cancelBtn);

        Button openBtn = new Button(this);
        openBtn.setText("Buka");
        openBtn.setLayoutParams(bp);
        openBtn.setOnClickListener(v -> {
            String raw = input.getText().toString();
            dialog.dismiss();
            openPastedLink(raw);
        });
        row.addView(openBtn);

        root.addView(row);
        dialog.setContentView(root);
        dialog.setOnDismissListener(d -> linkDialogOpen = false);
        dialog.show();
    }

    /** One-time prompt when the clipboard holds a wtr-lab.com URL. */
    private void maybePromptClipboardLink() {
        if (linkDialogOpen) {
            return;
        }
        String url = clipboardWtrUrl();
        if (url == null || url.equals(lastPromptedClipboard)) {
            return;
        }
        // Already on that page: nothing to prompt for.
        if (webView != null && url.equals(webView.getUrl())) {
            lastPromptedClipboard = url;
            return;
        }
        lastPromptedClipboard = url;
        linkDialogOpen = true;
        final Dialog dialog = new Dialog(this);
        dialog.setTitle("Buka link ini?");
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (16 * getResources().getDisplayMetrics().density);
        root.setPadding(pad, pad, pad, pad);
        TextView label = new TextView(this);
        String shown = url.length() > 90 ? url.substring(0, 90) + "…" : url;
        label.setText("Clipboard berisi link wtr-lab.com:\n" + shown);
        root.addView(label);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.END);
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        bp.setMargins(8, 16, 0, 0);
        Button cancelBtn = new Button(this);
        cancelBtn.setText("Batal");
        cancelBtn.setLayoutParams(bp);
        cancelBtn.setOnClickListener(v -> dialog.dismiss());
        row.addView(cancelBtn);
        Button openBtn = new Button(this);
        openBtn.setText("Buka");
        openBtn.setLayoutParams(bp);
        openBtn.setOnClickListener(v -> {
            dialog.dismiss();
            openPastedLink(url);
        });
        row.addView(openBtn);
        root.addView(row);
        dialog.setContentView(root);
        dialog.setOnDismissListener(d -> linkDialogOpen = false);
        dialog.show();
    }



    // ------------------------------------------------------------------
    // Offline download + offline reader + offline TTS (v7).
    //
    // A chapter is saved to internal storage only (getFilesDir()/offline/),
    // one JSON file per chapter, named by the SHA-256 hex of its URL — the
    // URL itself is never used as a filename. No token, cookie or
    // credential is ever written here: only title, URL, saved time and
    // the chapter text the user was already reading.
    // ------------------------------------------------------------------
    private File offlineDir() {
        File d = new File(getFilesDir(), "offline");
        if (!d.exists()) {
            d.mkdirs();
        }
        return d;
    }

    private static String sha256Hex(String s) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(s.getBytes("UTF-8"));
            StringBuilder sb = new StringBuilder();
            for (byte b : digest) {
                sb.append(String.format(Locale.ROOT, "%02x", b));
            }
            return sb.toString();
        } catch (Exception e) {
            return String.valueOf(s.hashCode());
        }
    }

    private static String htmlEscape(String s) {
        if (s == null) {
            return "";
        }
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    /** "Download Chapter Ini" from the menu. Only a real chapter page. */
    private void downloadCurrentChapter() {
        downloadCurrentChapterAttempt(0);
    }

    /** A chapter page for downloading: any wtr-lab.com novel page that
     * is a chapter or the site's TTS view. The TTS view URL looks like
     * /id/novel/<id>/<slug>/tts?service=ai — it has no /chapter- segment
     * but it IS a chapter, and it is the page the user actually reads
     * from (the site's TTS player bar is visible there). Home, the novel
     * list and login pages are not chapters. */
    private static boolean isDownloadableChapter(String url) {
        if (!isSavableUrl(url)) {
            return false;
        }
        String l = url.toLowerCase(Locale.ROOT);
        if (l.equals("https://wtr-lab.com") || l.equals("https://wtr-lab.com/")
                || l.endsWith("/novel-list") || l.contains("/novel-list")) {
            return false;
        }
        if (l.contains("/chapter-") || l.contains("/chapter/") || l.contains("/tts")) {
            return true;
        }
        // Any other /novel/ page: try it — the extraction step below
        // still requires real chapter text (>= 200 chars), so a detail
        // page with only a short summary cannot be saved as a chapter.
        return l.contains("/novel/");
    }

    /** Parse the value evaluateJavascript hands to its callback. The
     * callback value is JSON-encoded: if the JS returns an object it
     * arrives as a JSON object string; if the JS returns a string it
     * arrives as a quoted, escaped JSON string ("null" for null). v7
     * assumed the first form only and crashed on the second — that was
     * the bug behind "Gagal menyimpan chapter" while online. */
    private static JSONObject parseJsObjectResult(String value) {
        if (value == null) {
            return null;
        }
        String v = value.trim();
        if (v.isEmpty() || v.equals("null")) {
            return null;
        }
        try {
            return new JSONObject(v);
        } catch (Exception e1) {
            try {
                Object tok = new org.json.JSONTokener(v).nextValue();
                if (tok instanceof String) {
                    return new JSONObject((String) tok);
                }
            } catch (Exception e2) {
                // fall through
            }
            return null;
        }
    }

    /** Robust chapter-text extraction. Tries, in order:
     *  (1) [data-line] elements (the site marks chapter lines this way)
     *      joined with newlines,
     *  (2) chapter selectors (.chapter-content, #chapter-content,
     *      [class*="chapter-content"], article, main, [class*="chapter"],
     *      [data-chapter-id]),
     *  (3) document.body / document.documentElement innerText.
     * Returns a plain JS object {title, text, url} — NOT a JSON string,
     * so the Java callback can parse it with parseJsObjectResult. */
    private static final String EXTRACT_CHAPTER_JS =
            "(function(){"
            + "function clean(s){return (s||'').replace(/\\n{3,}/g,'\\n\\n').trim();}"
            + "function textOf(el){return el?clean(el.innerText||el.textContent||''):'';}"
            + "var t='';"
            + "try{var lines=document.querySelectorAll('[data-line]');"
            + "if(lines&&lines.length>0){var parts=[];"
            + "for(var i=0;i<lines.length;i++){var s=clean(lines[i].innerText||lines[i].textContent||'');if(s){parts.push(s);}}"
            + "t=parts.join('\\n');}}catch(e){}"
            + "if(!t){var sels=['.chapter-content','#chapter-content','[class*=\"chapter-content\"]','article','main','[class*=\"chapter\"]','[data-chapter-id]'];"
            + "for(var j=0;j<sels.length;j++){try{var e=document.querySelector(sels[j]);var x=textOf(e);if(x&&x.length>=200){t=x;break;}}catch(err){}}}"
            + "if(!t){t=textOf(document.body)||textOf(document.documentElement);}"
            + "var title=(document.title||'').replace(/\\s*[-|]\\s*WTR-LAB.*$/i,'').trim();"
            + "return {title:title,text:t,url:window.location.href};"
            + "})()";

    private void downloadCurrentChapterAttempt(final int attempt) {
        if (offlineMode) {
            Toast.makeText(this, "Kamu sedang di mode offline.", Toast.LENGTH_SHORT).show();
            return;
        }
        if (webView == null) {
            return;
        }
        final String url = webView.getUrl();
        if (url == null || !isDownloadableChapter(url)) {
            Toast.makeText(this,
                    "Bukan halaman chapter — buka chapter dulu, baru download.",
                    Toast.LENGTH_LONG).show();
            return;
        }
        if (attempt == 0) {
            Toast.makeText(this, "Menyimpan chapter untuk offline…", Toast.LENGTH_SHORT).show();
        }
        webView.evaluateJavascript(EXTRACT_CHAPTER_JS, value -> {
            try {
                JSONObject obj = parseJsObjectResult(value);
                if (obj == null) {
                    if (attempt == 0) {
                        // SPA may still be rendering: retry once after 800 ms.
                        webView.postDelayed(() -> downloadCurrentChapterAttempt(1), 800);
                        return;
                    }
                    Toast.makeText(this,
                            "Gagal membaca halaman, coba lagi.",
                            Toast.LENGTH_LONG).show();
                    return;
                }
                String title = obj.optString("title", "").trim();
                String text = obj.optString("text", "").trim();
                if (text.isEmpty()) {
                    if (attempt == 0) {
                        webView.postDelayed(() -> downloadCurrentChapterAttempt(1), 800);
                        return;
                    }
                    Toast.makeText(this,
                            "Teks chapter kosong (0 karakter).",
                            Toast.LENGTH_LONG).show();
                    return;
                }
                if (text.length() < 200) {
                    if (attempt == 0) {
                        webView.postDelayed(() -> downloadCurrentChapterAttempt(1), 800);
                        return;
                    }
                    Toast.makeText(this,
                            "Teks chapter terlalu pendek (" + text.length() + " karakter) — tunggu halaman selesai dimuat lalu coba lagi.",
                            Toast.LENGTH_LONG).show();
                    return;
                }
                if (title.isEmpty()) {
                    title = url;
                }
                saveOfflineChapterFile(title, text, url);
                Toast.makeText(this,
                        "Chapter tersimpan untuk offline: " + title,
                        Toast.LENGTH_LONG).show();
                maybeAutoDownloadNext(url);
            } catch (Exception e) {
                Toast.makeText(this,
                        "Gagal menyimpan chapter. Coba lagi.",
                        Toast.LENGTH_LONG).show();
            }
        });
    }

    /** All saved chapters, newest first. */
    private List<JSONObject> listSavedChapters() {
        List<JSONObject> list = new ArrayList<>();
        File dir = offlineDir();
        File[] files = dir.listFiles();
        if (files == null) {
            return list;
        }
        for (File f : files) {
            if (!f.getName().endsWith(".json")) {
                continue;
            }
            try (FileInputStream in = new FileInputStream(f)) {
                byte[] buf = new byte[(int) f.length()];
                int read = 0;
                while (read < buf.length) {
                    int n = in.read(buf, read, buf.length - read);
                    if (n < 0) {
                        break;
                    }
                    read += n;
                }
                list.add(new JSONObject(new String(buf, "UTF-8")));
            } catch (Exception ignored) {
            }
        }
        list.sort((a, b) -> Long.compare(b.optLong("savedAt", 0), a.optLong("savedAt", 0)));
        return list;
    }

    /** "Chapter Offline" from the menu: list saved chapters, each with
     * a "Hapus" button, plus "Hapus Semua" at the bottom. (v11: v7-v10
     * had no delete option at all, so saved chapters could not be
     * removed.) The list is rebuilt after every delete. */
    private void showOfflineList() {
        final List<JSONObject> saved = listSavedChapters();
        if (saved.isEmpty()) {
            Toast.makeText(this,
                    "Belum ada chapter offline. Buka chapter saat online, lalu tap menu > Download Chapter Ini.",
                    Toast.LENGTH_LONG).show();
            return;
        }
        final Dialog dialog = new Dialog(this);
        dialog.setTitle("Chapter Offline");
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (16 * getResources().getDisplayMetrics().density);
        root.setPadding(pad, pad, pad, pad);

        ScrollView scroll = new ScrollView(this);
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(list);
        int listH = (int) (360 * getResources().getDisplayMetrics().density);
        root.addView(scroll, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, listH));

        SimpleDateFormat fmt = new SimpleDateFormat("dd MMM yyyy HH:mm", Locale.getDefault());
        for (int i = 0; i < saved.size(); i++) {
            final JSONObject o = saved.get(i);
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            int vpad = (int) (8 * getResources().getDisplayMetrics().density);
            row.setPadding(0, vpad, 0, vpad);

            TextView label = new TextView(this);
            label.setText(o.optString("title", "Chapter")
                    + "\nDisimpan: " + fmt.format(new Date(o.optLong("savedAt", 0))));
            label.setTextSize(15);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,
                    LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            label.setLayoutParams(lp);
            label.setOnClickListener(v -> {
                dialog.dismiss();
                openOfflineChapter(o);
            });
            row.addView(label);

            Button delBtn = new Button(this);
            delBtn.setText("Hapus");
            delBtn.setOnClickListener(v -> confirmDeleteOfflineChapter(o, dialog));
            row.addView(delBtn);
            list.addView(row);
        }

        LinearLayout bottom = new LinearLayout(this);
        bottom.setOrientation(LinearLayout.HORIZONTAL);
        bottom.setGravity(Gravity.END);
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        bp.setMargins(8, 16, 0, 0);

        Button deleteAllBtn = new Button(this);
        deleteAllBtn.setText("Hapus Semua");
        deleteAllBtn.setLayoutParams(bp);
        deleteAllBtn.setOnClickListener(v -> confirmDeleteAllOfflineChapters(dialog));
        bottom.addView(deleteAllBtn);

        Button closeBtn = new Button(this);
        closeBtn.setText("Tutup");
        closeBtn.setLayoutParams(bp);
        closeBtn.setOnClickListener(v -> dialog.dismiss());
        bottom.addView(closeBtn);
        root.addView(bottom);

        dialog.setContentView(root);
        dialog.show();
    }

    /** Ask first, then delete one saved chapter and refresh the list. */
    private void confirmDeleteOfflineChapter(final JSONObject o, final Dialog listDialog) {
        new AlertDialog.Builder(this)
                .setTitle("Hapus chapter ini?")
                .setMessage(o.optString("title", "Chapter")
                        + "\nChapter yang dihapus tidak bisa dikembalikan. Download lagi saat online untuk mendapatkannya kembali.")
                .setPositiveButton("Ya, Hapus", (d, w) -> {
                    deleteOfflineChapter(o);
                    listDialog.dismiss();
                    if (!listSavedChapters().isEmpty()) {
                        showOfflineList();
                    }
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    /** Delete one saved chapter file. If it is the chapter currently
     * open in the offline reader (and possibly playing), stop TTS and
     * leave offline mode first so the player cannot keep reading a
     * chapter that no longer exists. */
    private void deleteOfflineChapter(JSONObject o) {
        String url = o.optString("url", "");
        if (offlineMode && url != null && !url.isEmpty() && url.equals(offlineCurrentUrl)) {
            stopOfflineTts();
            exitOfflineMode();
        }
        if (url != null && !url.isEmpty()) {
            File f = new File(offlineDir(), sha256Hex(url) + ".json");
            if (f.exists()) {
                f.delete();
            }
            clearSavedResumeIndex(url);
        }
        Toast.makeText(this, "Chapter dihapus.", Toast.LENGTH_SHORT).show();
    }

    /** Ask first, then delete every saved chapter. */
    private void confirmDeleteAllOfflineChapters(final Dialog listDialog) {
        new AlertDialog.Builder(this)
                .setTitle("Hapus semua chapter offline?")
                .setMessage("Semua chapter yang tersimpan akan dihapus dan tidak bisa dikembalikan. Download lagi saat online untuk mendapatkannya kembali.")
                .setPositiveButton("Ya, Hapus Semua", (d, w) -> {
                    deleteAllOfflineChapters();
                    listDialog.dismiss();
                    Toast.makeText(this, "Semua chapter offline dihapus.", Toast.LENGTH_LONG).show();
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    /** Delete all saved chapter files. If a chapter is open/playing,
     * stop TTS and leave offline mode first. Resume positions for
     * deleted chapters are harmless leftovers (they are only used when
     * that chapter is opened again), so they are left as-is. */
    private void deleteAllOfflineChapters() {
        if (offlineMode) {
            stopOfflineTts();
            exitOfflineMode();
        }
        File dir = offlineDir();
        File[] files = dir.listFiles();
        if (files != null) {
            for (File f : files) {
                if (f.getName().endsWith(".json")) {
                    f.delete();
                }
            }
        }
    }

    /** Open a saved chapter in the local offline reader view. */
    private void openOfflineChapter(JSONObject saved) {
        openOfflineChapter(saved, false);
    }

    private void openOfflineChapter(JSONObject saved, boolean autoPlay) {
        stopOfflineTts();
        offlineTitle = saved.optString("title", "Chapter");
        offlineText = saved.optString("text", "");
        offlineCurrentUrl = saved.optString("url", "");
        if (offlineText.isEmpty()) {
            Toast.makeText(this, "Chapter ini kosong.", Toast.LENGTH_SHORT).show();
            return;
        }
        offlineSentences = splitIntoSentences(offlineText);
        offlineChunks = offlineSentences;
        offlineIndex = 0;
        offlinePaused = false;
        // Position in the saved-chapter list (oldest first = reading order).
        offlineChapterAsc = listSavedChaptersAsc();
        offlineChapterPos = -1;
        for (int i = 0; i < offlineChapterAsc.size(); i++) {
            if (offlineChapterAsc.get(i).optString("url", "").equals(offlineCurrentUrl)) {
                offlineChapterPos = i;
                break;
            }
        }
        offlineMode = true;
        StringBuilder html = new StringBuilder();
        html.append("<html><head><meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">");
        html.append("<script>function __wtrHighlightSentence(i){try{var els=document.querySelectorAll('.sent');for(var k=0;k<els.length;k++){els[k].classList.remove('wtr-active');}if(i>=0){var el=document.getElementById('sent-'+i);if(el){el.classList.add('wtr-active');el.scrollIntoView({block:'center'});}}}catch(e){}}</script>");
        if (batterySaverOn) {
            html.append("<style>body{font-family:sans-serif;font-size:" + fontSizePx + "px;line-height:1.9;padding:16px;padding-bottom:140px;color:#e8e0d0;background:#1a1611;}h1{font-size:22px;color:#f2e9d8;line-height:1.6;}p{margin:0 0 16px 0;}.sent.wtr-active{background:#ffd54a !important;color:#1a1611 !important;}</style>");
        } else {
            html.append("<style>body{font-family:sans-serif;font-size:" + fontSizePx + "px;line-height:1.7;padding:16px;padding-bottom:140px;color:#222;background:#fff;}h1{font-size:20px;}p{margin:0 0 14px 0;}.sent.wtr-active{background:#ffd54a !important;color:#1a1611 !important;}</style>");
        }
        html.append("</head><body><h1>").append(htmlEscape(offlineTitle)).append("</h1>");
        html.append("<p style=\"color:" + (batterySaverOn ? "#c9bda6" : "#888") + ";font-size:14px;\">Mode offline \u2014 tersimpan di HP, tanpa kuota.</p>");
        int sentIdx = 0;
        for (String para : offlineText.split("\\n+")) {
            String p = para.trim();
            if (p.isEmpty()) {
                continue;
            }
            html.append("<p>");
            for (String sent : splitIntoSentences(p)) {
                html.append("<span class=\"sent\" id=\"sent-").append(sentIdx).append("\">")
                        .append(htmlEscape(sent)).append("</span> ");
                sentIdx++;
            }
            html.append("</p>");
        }
        html.append("</body></html>");
        if (webView != null) {
            webView.loadDataWithBaseURL(null, html.toString(), "text/html", "UTF-8", null);
        }
        updateOfflinePlayer();
        Toast.makeText(this, "Mode offline \u2014 tap \u25b6 untuk dibacakan.", Toast.LENGTH_LONG).show();
        // Resume: if this chapter was left mid-way, offer to continue there.
        final int resumeIdx = getSavedResumeIndex(offlineCurrentUrl);
        if (!autoPlay && resumeIdx > 5 && offlineSentences != null && resumeIdx < offlineSentences.size()) {
            new AlertDialog.Builder(this)
                    .setTitle("Lanjutkan mendengarkan?")
                    .setMessage("Terakhir berhenti di kalimat ke-" + (resumeIdx + 1)
                            + " dari " + offlineSentences.size() + ". Lanjutkan dari sana?")
                    .setPositiveButton("Lanjutkan", (d, w) -> {
                        offlineIndex = resumeIdx;
                        highlightOfflineSentence(offlineIndex);
                    })
                    .setNegativeButton("Dari awal", (d, w) -> {
                        offlineIndex = 0;
                        highlightOfflineSentence(-1);
                    })
                    .show();
        } else if (autoPlay) {
            if (webView != null) {
                webView.postDelayed(() -> speakOfflineTts(), 800);
            }
        }
    }

    /** Saved chapters in reading order (oldest saved first). */
    private List<JSONObject> listSavedChaptersAsc() {
        List<JSONObject> list = listSavedChapters();
        java.util.Collections.reverse(list);
        return list;
    }

    private void exitOfflineMode() {
        stopOfflineTts();
        offlineMode = false;
        offlineTitle = null;
        offlineText = null;
        offlineChunks = null;
        offlineSentences = null;
        offlineCurrentUrl = null;
        offlineChapterPos = -1;
        offlineChapterAsc = null;
        updateOfflineListenBtn();
        if (webView != null) {
            String saved = getSavedLastUrl();
            webView.loadUrl(saved != null ? saved : HOME_URL);
        }
    }

    private void updateOfflineListenBtn() {
        updateOfflinePlayer();
    }

    /** v10 player bar state: visible only in offline mode. */
    private void updateOfflinePlayer() {
        if (offlinePlayerBar == null) {
            return;
        }
        if (!offlineMode) {
            offlinePlayerBar.setVisibility(View.GONE);
            return;
        }
        offlinePlayerBar.setVisibility(View.VISIBLE);
        if (offlinePlayerTitle != null) {
            String titleTxt = offlineTitle != null ? offlineTitle : "Chapter Offline";
            if (sleepEndMillis > 0 && offlineSpeaking && !offlinePaused) {
                long remMin = Math.max(1, (sleepEndMillis - System.currentTimeMillis() + 59999) / 60000);
                titleTxt += "  \u2022  \u23f0 " + remMin + " mnt";
            } else if (sleepMinutes > 0 && sleepRemainingMillis > 0) {
                long remMin = Math.max(1, (sleepRemainingMillis + 59999) / 60000);
                titleTxt += "  \u2022  \u23f0 " + remMin + " mnt (jeda)";
            }
            offlinePlayerTitle.setText(titleTxt);
        }
        if (offlinePlayerSpeed != null) {
            offlinePlayerSpeed.setText(formatSpeed(offlineSpeed));
        }
        if (offlinePlayPauseBtn != null) {
            offlinePlayPauseBtn.setText((offlineSpeaking && !offlinePaused) ? "\u23f8" : "\u25b6");
        }
        updateOfflineNotification();
    }

    private static String formatSpeed(float speed) {
        if (speed == (int) speed) {
            return ((int) speed) + "x";
        }
        return String.valueOf(speed) + "x";
    }

    private float loadOfflineSpeed() {
        try {
            return getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .getFloat(KEY_OFFLINE_SPEED, 1.0f);
        } catch (Exception ignored) {
            return 1.0f;
        }
    }

    private void saveOfflineSpeed(float speed) {
        try {
            getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .edit().putFloat(KEY_OFFLINE_SPEED, speed).apply();
        } catch (Exception ignored) {
        }
    }

    private void saveResumePosition() {
        if (!offlineMode || offlineCurrentUrl == null || offlineCurrentUrl.isEmpty()) {
            return;
        }
        if (offlineIndex <= 0) {
            return;
        }
        try {
            getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .edit().putInt(KEY_OFFLINE_RESUME_PREFIX + sha256Hex(offlineCurrentUrl), offlineIndex).apply();
        } catch (Exception ignored) {
        }
    }

    private int getSavedResumeIndex(String url) {
        if (url == null || url.isEmpty()) {
            return 0;
        }
        try {
            return Math.max(0, getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .getInt(KEY_OFFLINE_RESUME_PREFIX + sha256Hex(url), 0));
        } catch (Exception ignored) {
            return 0;
        }
    }

    private void clearSavedResumeIndex(String url) {
        if (url == null || url.isEmpty()) {
            return;
        }
        try {
            getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .edit().remove(KEY_OFFLINE_RESUME_PREFIX + sha256Hex(url)).apply();
        } catch (Exception ignored) {
        }
    }

    /** Highlight the spoken sentence and scroll it into view. */
    private void highlightOfflineSentence(int index) {
        if (!offlineMode || webView == null) {
            return;
        }
        try {
            webView.evaluateJavascript(
                    "try{if(window.__wtrHighlightSentence){window.__wtrHighlightSentence(" + index + ");}}catch(e){}", null);
        } catch (Exception ignored) {
        }
    }

    /** Split chapter text into sentences for the player + highlighting.
     * Long sentences (>1000 chars) are split at commas/semicolons/spaces
     * near 800 chars so no single TTS utterance is huge. */
    private static List<String> splitIntoSentences(String text) {
        List<String> out = new ArrayList<>();
        if (text == null) {
            return out;
        }
        for (String para : text.split("\\n+")) {
            String p = para.trim();
            if (p.isEmpty()) {
                continue;
            }
            Matcher m = Pattern.compile("[^.!?\u2026\u201d]+[.!?\u2026\u201d]+[\"'\u201d)]?").matcher(p);
            int lastEnd = 0;
            boolean found = false;
            while (m.find()) {
                String s = m.group().trim();
                if (!s.isEmpty()) {
                    addSentencePieces(out, s);
                }
                lastEnd = m.end();
                found = true;
            }
            if (lastEnd < p.length()) {
                String tail = p.substring(lastEnd).trim();
                if (!tail.isEmpty()) {
                    addSentencePieces(out, tail);
                }
            }
            if (!found) {
                addSentencePieces(out, p);
            }
        }
        if (out.isEmpty() && !text.trim().isEmpty()) {
            out.add(text.trim());
        }
        return out;
    }

    private static void addSentencePieces(List<String> out, String s) {
        if (s.length() <= 1000) {
            out.add(s);
            return;
        }
        int start = 0;
        while (start < s.length()) {
            int end = Math.min(start + 800, s.length());
            if (end < s.length()) {
                int cut = -1;
                for (String sep : new String[]{", ", "; ", " "}) {
                    int i = s.lastIndexOf(sep, end);
                    if (i > start + 200) {
                        cut = i + sep.length();
                        break;
                    }
                }
                if (cut > 0) {
                    end = cut;
                }
            }
            String piece = s.substring(start, end).trim();
            if (!piece.isEmpty()) {
                out.add(piece);
            }
            start = end;
        }
    }

    /** Native offline TTS: speaks the saved chapter sentence by sentence. */
    private void speakOfflineTts() {
        if (offlineText == null || offlineText.trim().isEmpty()) {
            Toast.makeText(this, "Tidak ada teks untuk dibacakan.", Toast.LENGTH_SHORT).show();
            return;
        }
        if (tts == null || !ttsReady) {
            Toast.makeText(this,
                    "Suara (TTS) belum siap. Pastikan data suara terpasang di Pengaturan > Text-to-speech.",
                    Toast.LENGTH_LONG).show();
            return;
        }
        if (offlineSentences == null || offlineSentences.isEmpty()) {
            offlineSentences = splitIntoSentences(offlineText);
        }
        offlineChunks = offlineSentences;
        if (offlineIndex < 0 || offlineIndex >= offlineSentences.size()) {
            offlineIndex = 0;
        }
        offlineGen++;
        offlineSpeaking = true;
        offlinePaused = false;
        startSleepCountdownIfArmed();
        // v12: use the phone's own default voice (or the voice picked
        // in the app), NOT a hard-coded English voice.
        applyVoice(null, null);
        tts.setSpeechRate(offlineSpeed);
        tts.setPitch(1.0f);
        updateOfflinePlayer();
        speakOfflineChunk(offlineIndex, true);
    }

    /** True pause: Android TTS has no pause, so stop now and remember
     * the exact sentence; resume re-speaks it from its start (never
     * mid-word, never from the chapter start). */
    private void pauseOfflineTts() {
        if (!offlineSpeaking || offlinePaused) {
            return;
        }
        offlinePaused = true;
        offlineGen++;
        pauseSleepTimer();
        if (tts != null) {
            tts.stop();
        }
        saveResumePosition();
        updateOfflinePlayer();
        Toast.makeText(this, "Dijeda di kalimat ke-" + (offlineIndex + 1) + ".", Toast.LENGTH_SHORT).show();
    }

    private void resumeOfflineTts() {
        if (!offlinePaused || offlineSentences == null || offlineSentences.isEmpty()) {
            return;
        }
        offlinePaused = false;
        offlineGen++;
        resumeSleepTimer();
        applyVoice(null, null);
        tts.setSpeechRate(offlineSpeed);
        updateOfflinePlayer();
        speakOfflineChunk(offlineIndex, true);
    }

    private void toggleOfflinePlayPause() {
        if (!offlineSpeaking) {
            speakOfflineTts();
        } else if (offlinePaused) {
            resumeOfflineTts();
        } else {
            pauseOfflineTts();
        }
    }

    private void speakOfflineChunk(int index, boolean flush) {
        if (offlineChunks == null || index < 0 || index >= offlineChunks.size() || tts == null) {
            return;
        }
        offlineIndex = index;
        String chunk = offlineChunks.get(index);
        highlightOfflineSentence(index);
        if (chunk == null || chunk.isEmpty()) {
            onOfflineChunkDone(offlineChunkId(index));
            return;
        }
        applyVoice(null, null);
        tts.setSpeechRate(offlineSpeed);
        tts.speak(chunk, flush ? TextToSpeech.QUEUE_FLUSH : TextToSpeech.QUEUE_ADD,
                null, offlineChunkId(index));
    }

    private String offlineChunkId(int index) {
        return "off" + offlineGen + "-" + index;
    }

    private int parseOfflineChunkId(String utteranceId) {
        if (utteranceId == null) {
            return -1;
        }
        String prefix = "off" + offlineGen + "-";
        if (!utteranceId.startsWith(prefix)) {
            return -1;
        }
        try {
            return Integer.parseInt(utteranceId.substring(prefix.length()));
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    /** Called from UtteranceProgressListener when an offline sentence ends. */
    void onOfflineChunkDone(String utteranceId) {
        runOnUiThread(() -> {
            if (offlineChunks == null) {
                return;
            }
            int idx = parseOfflineChunkId(utteranceId);
            if (idx < 0) {
                return;
            }
            if (idx >= offlineChunks.size() - 1) {
                onOfflineChapterFinished();
            } else {
                speakOfflineChunk(idx + 1, false);
            }
        });
    }

    /** A chapter finished: auto-continue to the next saved chapter. */
    private void onOfflineChapterFinished() {
        offlineSpeaking = false;
        offlinePaused = false;
        offlineIndex = 0;
        if (offlineCurrentUrl != null) {
            clearSavedResumeIndex(offlineCurrentUrl);
        }
        updateOfflinePlayer();
        Toast.makeText(this, "Selesai dibacakan.", Toast.LENGTH_SHORT).show();
        if (offlineChapterAsc == null) {
            offlineChapterAsc = listSavedChaptersAsc();
        }
        if (offlineChapterPos >= 0 && offlineChapterPos + 1 < offlineChapterAsc.size()) {
            JSONObject next = offlineChapterAsc.get(offlineChapterPos + 1);
            Toast.makeText(this, "Lanjut ke chapter berikutnya\u2026", Toast.LENGTH_LONG).show();
            openOfflineChapter(next, true);
        }
    }

    void onOfflineChunkError(String utteranceId) {
        runOnUiThread(() -> {
            if (offlineChunks == null || parseOfflineChunkId(utteranceId) < 0) {
                return;
            }
            offlineSpeaking = false;
            offlinePaused = false;
            offlineIndex = 0;
            updateOfflinePlayer();
            Toast.makeText(this, "TTS gagal. Pastikan data suara terpasang di Pengaturan > Text-to-speech.",
                    Toast.LENGTH_LONG).show();
        });
    }

    private void stopOfflineTts() {
        cancelSleepTimer();
        offlineGen++;
        offlineSpeaking = false;
        offlinePaused = false;
        offlineIndex = 0;
        if (tts != null) {
            tts.stop();
        }
        highlightOfflineSentence(-1);
        updateOfflinePlayer();
    }

    /** Jump one sentence back/forward; keeps playing if it was playing. */
    private void moveOfflineSentence(int delta) {
        if (offlineSentences == null || offlineSentences.isEmpty()) {
            return;
        }
        int next = offlineIndex + delta;
        if (next < 0) {
            Toast.makeText(this, "Sudah di kalimat pertama.", Toast.LENGTH_SHORT).show();
            return;
        }
        if (next >= offlineSentences.size()) {
            Toast.makeText(this, "Sudah di kalimat terakhir.", Toast.LENGTH_SHORT).show();
            return;
        }
        offlineIndex = next;
        highlightOfflineSentence(offlineIndex);
        if (offlineSpeaking && !offlinePaused) {
            offlineGen++;
            speakOfflineChunk(offlineIndex, true);
        } else if (offlineSpeaking && offlinePaused) {
            // Paused: just move the position; resume plays from here.
            saveResumePosition();
        }
    }

    /** Jump to the previous/next saved chapter (reading order). */
    private void moveOfflineChapter(int delta) {
        if (offlineChapterAsc == null) {
            offlineChapterAsc = listSavedChaptersAsc();
        }
        if (offlineChapterPos < 0 || offlineChapterAsc.isEmpty()) {
            Toast.makeText(this, "Tidak ada chapter lain yang tersimpan.", Toast.LENGTH_SHORT).show();
            return;
        }
        int next = offlineChapterPos + delta;
        if (next < 0 || next >= offlineChapterAsc.size()) {
            Toast.makeText(this, delta < 0 ? "Sudah di chapter pertama yang tersimpan."
                    : "Sudah di chapter terakhir yang tersimpan.", Toast.LENGTH_SHORT).show();
            return;
        }
        boolean wasPlaying = offlineSpeaking && !offlinePaused;
        openOfflineChapter(offlineChapterAsc.get(next), wasPlaying);
    }

    /** Offline player settings (gear): speed or voice picker. */
    private void showOfflineSettingsDialog() {
        new AlertDialog.Builder(this)
                .setTitle("Pengaturan Suara Offline")
                .setItems(new String[]{"Kecepatan suara", "Pilih Suara TTS", "Sleep Timer"},
                        (dialog, which) -> {
                            if (which == 0) {
                                showOfflineSpeedDialog();
                            } else if (which == 1) {
                                showVoicePickerDialog();
                            } else {
                                showSleepTimerDialog();
                            }
                        })
                .setNegativeButton("Tutup", null)
                .show();
    }

    // ------------------------------------------------------------------
    // v12: TTS voice — use the phone's own voice + in-app picker.
    // ------------------------------------------------------------------
    private String loadVoiceName() {
        try {
            return getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .getString(KEY_TTS_VOICE, null);
        } catch (Exception ignored) {
            return null;
        }
    }

    private void saveVoiceName(String name) {
        chosenVoiceName = name;
        try {
            getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .edit().putString(KEY_TTS_VOICE, name).apply();
        } catch (Exception ignored) {
        }
    }

    private Voice findVoiceByName(String name) {
        if (tts == null || name == null || name.isEmpty()) {
            return null;
        }
        try {
            Set<Voice> voices = tts.getVoices();
            if (voices == null) {
                return null;
            }
            for (Voice v : voices) {
                if (v != null && name.equals(v.getName())) {
                    return v;
                }
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    private Voice getDefaultVoiceSafe() {
        if (tts == null) {
            return null;
        }
        try {
            return tts.getDefaultVoice();
        } catch (Exception ignored) {
            return null;
        }
    }

    private static String voiceLabel(Voice v) {
        if (v == null) {
            return "?";
        }
        Locale loc = v.getLocale();
        String lang = loc != null ? loc.getDisplayName(Locale.getDefault()) : "";
        String tag = loc != null ? loc.toLanguageTag() : "";
        String name = v.getName() != null ? v.getName() : "";
        // Keep the label short: language + voice name (name often
        // already contains the language, so avoid doubling it).
        if (!lang.isEmpty() && !name.isEmpty()) {
            return lang + " (" + tag + ") — " + name;
        }
        return name.isEmpty() ? tag : name;
    }

    /**
     * Central voice choice, used by the offline player and the
     * polyfill bridge. Priority:
     * 1. An explicitly requested voice name (utterance.voice, or the
     *    voice the user picked in the app — saved in chosenVoiceName).
     * 2. A requested locale: the phone's default voice for that
     *    language if it matches, otherwise the engine's own default
     *    voice for that language (setLanguage picks it, honouring
     *    what the user set in Android Settings).
     * 3. No request: the phone's own default voice
     *    (getDefaultVoice()), else the system default language,
     *    else English as a last resort only.
     * Never hard-codes English when a phone default exists.
     */
    private void applyVoice(Locale requestedLocale, String requestedVoiceName) {
        if (tts == null || !ttsReady) {
            return;
        }
        String name = (requestedVoiceName != null && !requestedVoiceName.trim().isEmpty())
                ? requestedVoiceName.trim() : chosenVoiceName;
        if (name != null && !name.isEmpty()) {
            Voice v = findVoiceByName(name);
            if (v != null) {
                try {
                    if (tts.setVoice(v) == TextToSpeech.SUCCESS) {
                        return;
                    }
                } catch (Exception ignored) {
                }
            }
        }
        if (requestedLocale != null) {
            Voice def = getDefaultVoiceSafe();
            if (def != null && def.getLocale() != null
                    && def.getLocale().getLanguage().equals(requestedLocale.getLanguage())) {
                try {
                    if (tts.setVoice(def) == TextToSpeech.SUCCESS) {
                        return;
                    }
                } catch (Exception ignored) {
                }
            }
            try {
                int res = tts.setLanguage(requestedLocale);
                if (res != TextToSpeech.LANG_MISSING_DATA
                        && res != TextToSpeech.LANG_NOT_SUPPORTED) {
                    return;
                }
            } catch (Exception ignored) {
            }
        }
        Voice def = getDefaultVoiceSafe();
        if (def != null) {
            try {
                if (tts.setVoice(def) == TextToSpeech.SUCCESS) {
                    return;
                }
            } catch (Exception ignored) {
            }
        }
        try {
            int res = tts.setLanguage(Locale.getDefault());
            if (res == TextToSpeech.LANG_MISSING_DATA
                    || res == TextToSpeech.LANG_NOT_SUPPORTED) {
                tts.setLanguage(Locale.ENGLISH);
            }
        } catch (Exception ignored) {
        }
    }

    /** Voice picker: lists the voices actually installed on the phone.
     * First item = the phone's own default voice. The choice is saved
     * and used for both the offline player and the online polyfill. */
    private void showVoicePickerDialog() {
        if (tts == null || !ttsReady) {
            Toast.makeText(this,
                    "Suara (TTS) belum siap. Coba lagi sebentar lagi.",
                    Toast.LENGTH_SHORT).show();
            return;
        }
        List<Voice> voices = new ArrayList<>();
        try {
            Set<Voice> all = tts.getVoices();
            if (all != null) {
                voices.addAll(all);
            }
        } catch (Exception ignored) {
        }
        if (voices.isEmpty()) {
            Toast.makeText(this,
                    "Tidak ada suara TTS terpasang. Instal data suara di Pengaturan > Text-to-speech.",
                    Toast.LENGTH_LONG).show();
            return;
        }
        voices.sort((a, b) -> {
            String la = a != null && a.getLocale() != null ? a.getLocale().toLanguageTag() : "";
            String lb = b != null && b.getLocale() != null ? b.getLocale().toLanguageTag() : "";
            int c = la.compareTo(lb);
            if (c != 0) {
                return c;
            }
            String na = a != null && a.getName() != null ? a.getName() : "";
            String nb = b != null && b.getName() != null ? b.getName() : "";
            return na.compareTo(nb);
        });
        List<String> labels = new ArrayList<>();
        labels.add("Suara bawaan HP (default)");
        for (Voice v : voices) {
            labels.add(voiceLabel(v));
        }
        int checked = 0;
        if (chosenVoiceName != null) {
            for (int i = 0; i < voices.size(); i++) {
                if (chosenVoiceName.equals(voices.get(i).getName())) {
                    checked = i + 1;
                    break;
                }
            }
        }
        new AlertDialog.Builder(this)
                .setTitle("Pilih Suara TTS")
                .setSingleChoiceItems(labels.toArray(new String[0]), checked, (dialog, which) -> {
                    if (which == 0) {
                        saveVoiceName(null);
                        applyVoice(null, null);
                        Toast.makeText(this,
                                "Suara kembali ke suara bawaan HP.",
                                Toast.LENGTH_SHORT).show();
                    } else {
                        Voice v = voices.get(which - 1);
                        saveVoiceName(v.getName());
                        applyVoice(null, null);
                        Toast.makeText(this, "Suara: " + voiceLabel(v),
                                Toast.LENGTH_LONG).show();
                    }
                    // If offline playback is running, restart the
                    // current sentence with the new voice.
                    if (offlineSpeaking && !offlinePaused && offlineSentences != null
                            && !offlineSentences.isEmpty()) {
                        offlineGen++;
                        speakOfflineChunk(offlineIndex, true);
                    }
                    dialog.dismiss();
                })
                .setNegativeButton("Tutup", null)
                .show();
    }

    /** Speed picker: 0.5x - 2x, persisted. Applies immediately. */
    private void showOfflineSpeedDialog() {
        final float[] speeds = {0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f};
        String[] labels = {"0.5x", "0.75x", "1x", "1.25x", "1.5x", "2x"};
        int checked = 2;
        for (int i = 0; i < speeds.length; i++) {
            if (Math.abs(speeds[i] - offlineSpeed) < 0.001f) {
                checked = i;
            }
        }
        new AlertDialog.Builder(this)
                .setTitle("Kecepatan suara")
                .setSingleChoiceItems(labels, checked, (dialog, which) -> {
                    offlineSpeed = speeds[which];
                    saveOfflineSpeed(offlineSpeed);
                    updateOfflinePlayer();
                    if (offlineSpeaking && !offlinePaused) {
                        offlineGen++;
                        speakOfflineChunk(offlineIndex, true);
                    }
                    Toast.makeText(this, "Kecepatan: " + formatSpeed(offlineSpeed),
                            Toast.LENGTH_SHORT).show();
                    dialog.dismiss();
                })
                .setNegativeButton("Tutup", null)
                .show();
    }

    // ------------------------------------------------------------------
    // Last-page restore (v6).
    //
    // A URL is only savable if it is an https wtr-lab.com page that is
    // NOT a login URL: magic-link URLs contain "token=" and live under
    // /auth/, so they are never saved — the app restores the previous
    // novel/chapter URL (or home) instead. No token or credential is
    // ever written to SharedPreferences or any file.
    // ------------------------------------------------------------------
    private static boolean isSavableUrl(String url) {
        if (url == null || url.isEmpty()) {
            return false;
        }
        String lower = url.toLowerCase(Locale.ROOT);
        if (lower.contains("token=") || lower.contains("/auth/")) {
            return false;
        }
        Uri data;
        try {
            data = Uri.parse(url);
        } catch (Exception e) {
            return false;
        }
        String scheme = data.getScheme();
        String host = data.getHost();
        if (scheme == null || host == null) {
            return false;
        }
        if (!"https".equalsIgnoreCase(scheme)) {
            return false;
        }
        String h = host.toLowerCase(Locale.ROOT);
        return h.equals("wtr-lab.com") || h.endsWith(".wtr-lab.com");
    }

    private void saveLastPage(String url, int scrollY) {
        if (!isSavableUrl(url)) {
            return;
        }
        try {
            getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .edit()
                    .putString(KEY_LAST_URL, url)
                    .putInt(KEY_LAST_SCROLL, Math.max(0, scrollY))
                    .apply();
        } catch (Exception ignored) {
        }
    }

    private String getSavedLastUrl() {
        try {
            String url = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .getString(KEY_LAST_URL, null);
            return isSavableUrl(url) ? url : null;
        } catch (Exception ignored) {
            return null;
        }
    }

    private int getSavedLastScroll() {
        try {
            return Math.max(0, getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .getInt(KEY_LAST_SCROLL, 0));
        } catch (Exception ignored) {
            return 0;
        }
    }

    /** URL from the launch intent, if it is an https wtr-lab.com link
     * (e.g. a magic-link login link the user tapped). Otherwise null. */
    private String deepLinkUrl(android.content.Intent intent) {
        if (intent == null) {
            return null;
        }
        Uri data = intent.getData();
        if (data == null) {
            return null;
        }
        String scheme = data.getScheme();
        String host = data.getHost();
        if (scheme == null || host == null) {
            return null;
        }
        if (!"https".equalsIgnoreCase(scheme)) {
            return null;
        }
        String h = host.toLowerCase(java.util.Locale.ROOT);
        if (!h.equals("wtr-lab.com") && !h.endsWith(".wtr-lab.com")) {
            return null;
        }
        return data.toString();
    }

    @Override
    protected void onNewIntent(android.content.Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        // App was already running and the user tapped another wtr-lab.com
        // link (e.g. a fresh magic link): load it in the existing WebView.
        String url = deepLinkUrl(intent);
        if (url != null && webView != null) {
            webView.loadUrl(url);
        }
    }


    @Override
    protected void onResume() {
        super.onResume();
        // v9: WebView timers were paused in onPause (battery saver /
        // always-on efficiency) — resume them now that we are back.
        // Native Android TTS was never paused, so listening continues.
        try {
            if (webView != null) {
                webView.resumeTimers();
                webView.onResume();
            }
        } catch (Exception ignored) {
        }
        // Brightness is per-window, so re-apply it after returning.
        try {
            applyBatterySaver();
        } catch (Exception ignored) {
        }
        // Clipboard prompt (v5): if he copied a magic link in Gmail,
        // offer to open it as soon as the app comes to the foreground.
        // Guarded by lastPromptedClipboard so it fires once per link.
        try {
            maybePromptClipboardLink();
        } catch (Exception ignored) {
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        // v9: pause the WebView (timers + rendering) while the app is
        // in the background, so it stops burning battery / data.
        // Native Android TTS is separate from the WebView and is NOT
        // paused here, so offline listening (and the polyfill bridge
        // speech already queued in Android TTS) keeps playing when
        // the screen locks. The site's web TTS may pause with the
        // WebView — that is expected; use offline TTS for listening
        // with the screen off.
        try {
            if (webView != null) {
                webView.onPause();
                webView.pauseTimers();
            }
        } catch (Exception ignored) {
        }
        // Restore system brightness when leaving the app, so other
        // apps are not dimmed by our window setting.
        try {
            android.view.WindowManager.LayoutParams lp = getWindow().getAttributes();
            lp.screenBrightness = -1f;
            getWindow().setAttributes(lp);
        } catch (Exception ignored) {
        }
        // Persist login cookies so the magic-link session survives
        // leaving the app.
        try {
            CookieManager.getInstance().flush();
        } catch (Exception ignored) {
        }
        // v10: remember the offline sentence too, so reopening the
        // app can offer to continue listening from the same sentence.
        try {
            saveResumePosition();
        } catch (Exception ignored) {
        }
        // v6 safety net: remember where he was reading (URL + scroll),
        // so reopening the app returns to the same novel/chapter.
        try {
            if (webView != null) {
                saveLastPage(webView.getUrl(), webView.getScrollY());
            }
        } catch (Exception ignored) {
        }
    }

    @Override
    protected void onStop() {
        super.onStop();
        // Second safety net for the same restore data (e.g. if the app
        // is swiped away from recents without a normal onPause path).
        try {
            if (webView != null) {
                saveLastPage(webView.getUrl(), webView.getScrollY());
            }
        } catch (Exception ignored) {
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        webView = findViewById(R.id.webview);

        // v9: restore the saved battery-saver setting.
        batterySaverOn = isBatterySaverOn();
        // v12: restore the voice the user picked in the app (if any).
        chosenVoiceName = loadVoiceName();
        // v14: restore font size, brightness, sleep-timer choice.
        fontSizePx = loadFontSize();
        brightnessPref = loadBrightnessPref();
        sleepMinutes = loadSleepTimer();
        createTtsNotificationChannel();
        registerTtsActionReceiver();

        // Small menu button (v5): "Tempel Link Login" for manual
        // magic-link login when Gmail swallows the deep link.
        View menuButton = findViewById(R.id.menu_button);
        if (menuButton != null) {
            menuButton.setOnClickListener(v -> {
                PopupMenu popup = new PopupMenu(MainActivity.this, v);
                popup.getMenu().add(0, 1, 0, "Tempel Link Login");
                popup.getMenu().add(0, 2, 0, "Download Chapter Ini");
                popup.getMenu().add(0, 3, 0, "Chapter Offline");
                popup.getMenu().add(0, 5, 0, "Mode Hemat Baterai & Nyaman Mata: "
                        + (batterySaverOn ? "Nyala" : "Mati"));
                popup.getMenu().add(0, 6, 0, "Pilih Suara TTS");
                popup.getMenu().add(0, 7, 0, "Auto-download WiFi: "
                        + (isAutoDlWifiOn() ? "Nyala" : "Mati"));
                popup.getMenu().add(0, 8, 0, "Bookmark novel ini");
                popup.getMenu().add(0, 9, 0, "Novel Saya / Bookmark");
                popup.getMenu().add(0, 10, 0, "Ukuran Font & Cahaya");
                popup.getMenu().add(0, 11, 0, "Sleep Timer: " + sleepTimerLabel());
                if (offlineMode) {
                    popup.getMenu().add(0, 4, 0, "Kembali ke WTR-Lab (Online)");
                }
                popup.setOnMenuItemClickListener(item -> {
                    if (item.getItemId() == 1) {
                        showPasteLinkDialog();
                        return true;
                    }
                    if (item.getItemId() == 2) {
                        downloadCurrentChapter();
                        return true;
                    }
                    if (item.getItemId() == 3) {
                        showOfflineList();
                        return true;
                    }
                    if (item.getItemId() == 4) {
                        exitOfflineMode();
                        return true;
                    }
                    if (item.getItemId() == 5) {
                        setBatterySaver(!batterySaverOn);
                        return true;
                    }
                    if (item.getItemId() == 6) {
                        showVoicePickerDialog();
                        return true;
                    }
                    if (item.getItemId() == 7) {
                        setAutoDlWifi(!isAutoDlWifiOn());
                        return true;
                    }
                    if (item.getItemId() == 8) {
                        toggleBookmarkCurrentNovel();
                        return true;
                    }
                    if (item.getItemId() == 9) {
                        showNovelsDialog();
                        return true;
                    }
                    if (item.getItemId() == 10) {
                        showFontBrightnessDialog();
                        return true;
                    }
                    if (item.getItemId() == 11) {
                        showSleepTimerDialog();
                        return true;
                    }
                    return false;
                });
                popup.show();
            });
        }

        // v10: offline player bar (like the site's TTS bar).
        offlineSpeed = loadOfflineSpeed();
        offlinePlayerBar = findViewById(R.id.offline_player_bar);
        offlinePlayerTitle = findViewById(R.id.offline_player_title);
        offlinePlayerSpeed = findViewById(R.id.offline_player_speed);
        offlinePlayPauseBtn = findViewById(R.id.offline_btn_play);
        if (offlinePlayerSpeed != null) {
            offlinePlayerSpeed.setOnClickListener(v -> showOfflineSpeedDialog());
        }
        if (offlinePlayPauseBtn != null) {
            offlinePlayPauseBtn.setOnClickListener(v -> toggleOfflinePlayPause());
        }
        View prevChapterBtn = findViewById(R.id.offline_btn_prev_chapter);
        if (prevChapterBtn != null) {
            prevChapterBtn.setOnClickListener(v -> moveOfflineChapter(-1));
        }
        View prevSentBtn = findViewById(R.id.offline_btn_prev_sentence);
        if (prevSentBtn != null) {
            prevSentBtn.setOnClickListener(v -> moveOfflineSentence(-1));
        }
        View stopBtn = findViewById(R.id.offline_btn_stop);
        if (stopBtn != null) {
            stopBtn.setOnClickListener(v -> stopOfflineTts());
        }
        View nextSentBtn = findViewById(R.id.offline_btn_next_sentence);
        if (nextSentBtn != null) {
            nextSentBtn.setOnClickListener(v -> moveOfflineSentence(1));
        }
        View nextChapterBtn = findViewById(R.id.offline_btn_next_chapter);
        if (nextChapterBtn != null) {
            nextChapterBtn.setOnClickListener(v -> moveOfflineChapter(1));
        }
        View settingsBtn = findViewById(R.id.offline_btn_settings);
        if (settingsBtn != null) {
            settingsBtn.setOnClickListener(v -> showOfflineSettingsDialog());
        }

        // Cookies must be accepted (incl. third-party) and flushed, or a
        // magic-link login will not stick after the link is opened.
        try {
            CookieManager cm = CookieManager.getInstance();
            cm.setAcceptCookie(true);
            CookieManager.setAcceptFileSchemeCookies(true);
            cm.setAcceptThirdPartyCookies(webView, true);
        } catch (Exception ignored) {
        }

        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setDatabaseEnabled(true);
        settings.setLoadWithOverviewMode(true);
        settings.setUseWideViewPort(true);
        settings.setBuiltInZoomControls(true);
        settings.setDisplayZoomControls(false);
        settings.setSupportZoom(true);
        // HTML5 <audio> TTS (if the site uses audio files instead of
        // speechSynthesis) must be allowed to autoplay without a tap.
        settings.setSupportMultipleWindows(false);
        settings.setJavaScriptCanOpenWindowsAutomatically(false);
        settings.setMediaPlaybackRequiresUserGesture(false);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE);
        settings.setAllowFileAccess(true);
        settings.setAllowContentAccess(true);
        settings.setAllowFileAccessFromFileURLs(false);
        settings.setAllowUniversalAccessFromFileURLs(false);
        settings.setCacheMode(WebSettings.LOAD_DEFAULT);
        // Modern mobile Chrome user-agent so the site serves its mobile
        // reader (with its TTS button) instead of a desktop layout.
        String defaultUa = WebSettings.getDefaultUserAgent(this);
        if (defaultUa == null || defaultUa.isEmpty()) {
            defaultUa = "Mozilla/5.0 (Linux; Android 10; Realme C12) "
                    + "AppleWebKit/537.36 (KHTML, like Gecko) "
                    + "Chrome/126.0.0.0 Mobile Safari/537.36";
        }
        settings.setUserAgentString(defaultUa);

        // v9: apply the restored saver state (brightness + image
        // blocking) before the first page loads.
        applyBatterySaver();
        applyFontSize();

        bridge = new TtsBridge();
        webView.addJavascriptInterface(bridge, "AndroidTTS");
        webView.addJavascriptInterface(new AdBlockBridge(), "AndroidAdBlock");
        loadAdLists();

        // WebChromeClient is required for HTML5 media/audio to work
        // properly inside the WebView.
        webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onCreateWindow(WebView view, boolean isDialog,
                                          boolean isUserGesture, android.os.Message resultMsg) {
                // Pop-up windows are blocked; navigation stays in this WebView.
                return false;
            }
        });

        webView.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageStarted(WebView view, String url, android.graphics.Bitmap favicon) {
                super.onPageStarted(view, url, favicon);
                if (offlineMode) {
                    return;
                }
                // Inject early too: some sites feature-detect speechSynthesis
                // at load time and hide their TTS button if it is missing.
                // The polyfill is idempotent, so injecting twice is safe.
                view.evaluateJavascript(POLYFILL_JS, null);
                view.evaluateJavascript(OPEN_BLOCK_JS, null);
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                super.onPageFinished(view, url);
                if (offlineMode) {
                    return;
                }
                view.evaluateJavascript(POLYFILL_JS, null);
                view.evaluateJavascript(ADHIDE_JS, null);
                // v9: re-apply the dark theme on every page load
                // (SPA navigation / reloads would otherwise drop it).
                if (batterySaverOn) {
                    view.evaluateJavascript(buildDarkJs(), null);
                }
                // v6: remember this page. Keep the previously saved scroll
                // position when it is the same URL (the page has only just
                // finished loading, so its scroll is still 0 here).
                try {
                    if (isSavableUrl(url)) {
                        String saved = getSavedLastUrl();
                        int scroll = (saved != null && saved.equals(url))
                                ? getSavedLastScroll() : 0;
                        saveLastPage(url, scroll);
                        recordNovelHistory(url);
                    }
                } catch (Exception ignored) {
                }
                // v6: if this load is the restored last page, jump back to
                // where he was reading. Delayed: chapter content is often
                // laid out after onPageFinished, so an immediate scrollTo
                // would be undone by the layout.
                if (pendingRestoreUrl != null && pendingRestoreUrl.equals(url)
                        && pendingRestoreScroll > 0) {
                    final int target = pendingRestoreScroll;
                    pendingRestoreUrl = null;
                    pendingRestoreScroll = 0;
                    view.postDelayed(() -> {
                        try {
                            view.evaluateJavascript(
                                    "window.scrollTo(0," + target + ");", null);
                        } catch (Exception ignored) {
                        }
                    }, 600);
                } else if (pendingRestoreUrl != null && pendingRestoreUrl.equals(url)) {
                    pendingRestoreUrl = null;
                    pendingRestoreScroll = 0;
                }
            }

            @Override
            public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                try {
                    if (request != null && !request.isForMainFrame()
                            && request.getUrl() != null
                            && isAdUrl(request.getUrl().toString())) {
                        return emptyResponse();
                    }
                } catch (Exception ignored) {
                }
                return super.shouldInterceptRequest(view, request);
            }

            @Override
            public WebResourceResponse shouldInterceptRequest(WebView view, String url) {
                try {
                    if (isAdUrl(url)) {
                        return emptyResponse();
                    }
                } catch (Exception ignored) {
                }
                return super.shouldInterceptRequest(view, url);
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                String host = request.getUrl().getHost();
                // Stay inside wtr-lab.com; anything else opens in the external browser.
                if (host != null && (host.equals("wtr-lab.com") || host.endsWith(".wtr-lab.com"))) {
                    return false;
                }
                try {
                    android.content.Intent intent = new android.content.Intent(
                            android.content.Intent.ACTION_VIEW, request.getUrl());
                    startActivity(intent);
                } catch (Exception ignored) {
                }
                return true;
            }
        });

        // Launch priority (v6): tapped/pasted deep link first, then the
        // saved last page (the novel/chapter he was reading), then home.
        // The clipboard prompt in onResume can still offer a copied link.
        String startUrl = deepLinkUrl(getIntent());
        if (startUrl == null) {
            String saved = getSavedLastUrl();
            if (saved != null) {
                startUrl = saved;
                pendingRestoreUrl = saved;
                pendingRestoreScroll = getSavedLastScroll();
            }
        }
        webView.loadUrl(startUrl != null ? startUrl : HOME_URL);

        initTts();
    }

    private void initTts() {
        tts = new TextToSpeech(this, status -> {
            if (status == TextToSpeech.SUCCESS) {
                // v12: use the phone's own default voice (or the voice
                // picked in the app), NOT a hard-coded English voice.
                // That was why the APK sounded different from the phone.
                chosenVoiceName = loadVoiceName();
                // Mark ready BEFORE applying the voice: applyVoice()
                // early-returns while !ttsReady.
                ttsReady = true;
                applyVoice(null, null);
                tts.setSpeechRate(1.0f);
                tts.setPitch(1.0f);
                tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                    @Override
                    public void onStart(String utteranceId) {
                    }

                    @Override
                    public void onDone(String utteranceId) {
                        if (utteranceId != null && utteranceId.startsWith("off")) {
                            onOfflineChunkDone(utteranceId);
                        } else if (bridge != null) {
                            bridge.onChunkDone(utteranceId);
                        }
                    }

                    @Override
                    public void onError(String utteranceId) {
                        if (utteranceId != null && utteranceId.startsWith("off")) {
                            onOfflineChunkError(utteranceId);
                        } else if (bridge != null) {
                            bridge.onChunkError(utteranceId);
                        }
                    }

                    @Override
                    public void onError(String utteranceId, int errorCode) {
                        if (utteranceId != null && utteranceId.startsWith("off")) {
                            onOfflineChunkError(utteranceId);
                        } else if (bridge != null) {
                            bridge.onChunkError(utteranceId);
                        }
                    }

                    @Override
                    public void onStop(String utteranceId, boolean interrupted) {
                        // stop() from pause()/cancel(): ignore, the bridge
                        // already updated its own state (generation check).
                    }
                });
                // Tell the page new voices are available.
                runOnUiThread(() -> {
                    if (webView != null) {
                        webView.evaluateJavascript(
                                "try{window.dispatchEvent(new Event('voiceschanged'));}catch(e){}",
                                null);
                    }
                });
            } else {
                ttsReady = false;
            }
        });
    }

    /** Bridge called from the injected speechSynthesis polyfill. */
    private class TtsBridge {
        private int gen = 0;
        private String curId = null;
        private List<String> curChunks = null;
        private int curIndex = 0;
        private boolean busy = false;
        private boolean paused = false;

        @JavascriptInterface
        public void speak(String text, String lang, double rate, double pitch, String utteranceId, String voiceName) {
            runOnUiThread(() -> {
                if (tts == null || !ttsReady || text == null || text.trim().isEmpty()) {
                    notifyError(utteranceId);
                    return;
                }
                gen++;
                curId = utteranceId;
                curChunks = chunkText(text);
                curIndex = 0;
                busy = true;
                paused = false;
                applyVoice(lang, rate, pitch, voiceName);
                speakChunk(0, true);
            });
        }

        @JavascriptInterface
        public void cancel() {
            runOnUiThread(() -> {
                gen++;
                busy = false;
                paused = false;
                curId = null;
                curChunks = null;
                curIndex = 0;
                if (tts != null) {
                    tts.stop();
                }
            });
        }

        @JavascriptInterface
        public void pause() {
            runOnUiThread(() -> {
                if (!busy || paused) {
                    return;
                }
                // Android TTS has no true pause: stop now and remember the
                // interrupted chunk; resume() re-speaks it from its start.
                gen++;
                paused = true;
                if (tts != null) {
                    tts.stop();
                }
            });
        }

        @JavascriptInterface
        public void resume() {
            runOnUiThread(() -> {
                if (!paused || curChunks == null || curId == null) {
                    return;
                }
                gen++;
                paused = false;
                speakChunk(curIndex, true);
            });
        }

        @JavascriptInterface
        public boolean isSpeaking() {
            return busy && !paused;
        }

        @JavascriptInterface
        public String getVoices() {
            if (tts == null || !ttsReady) {
                return "[]";
            }
            try {
                Set<Voice> voices = tts.getVoices();
                if (voices == null || voices.isEmpty()) {
                    return "[]";
                }
                Voice defVoice = null;
                try {
                    defVoice = tts.getDefaultVoice();
                } catch (Exception ignored) {
                }
                StringBuilder sb = new StringBuilder("[");
                boolean first = true;
                for (Voice v : voices) {
                    if (v == null || v.getLocale() == null) {
                        continue;
                    }
                    if (!first) {
                        sb.append(",");
                    }
                    first = false;
                    sb.append("{\"name\":\"").append(escapeJson(v.getName())).append("\"");
                    sb.append(",\"lang\":\"").append(escapeJson(v.getLocale().toLanguageTag())).append("\"");
                    sb.append(",\"local\":").append(!v.isNetworkConnectionRequired());
                    sb.append(",\"def\":").append(v.equals(defVoice));
                    sb.append("}");
                }
                sb.append("]");
                return sb.toString();
            } catch (Exception e) {
                return "[]";
            }
        }

        /** Called from UtteranceProgressListener.onDone (binder thread). */
        void onChunkDone(String utteranceId) {
            runOnUiThread(() -> {
                if (curChunks == null || curId == null) {
                    return;
                }
                int idx = parseChunkId(utteranceId);
                if (idx < 0) {
                    return;
                }
                if (idx >= curChunks.size() - 1) {
                    String doneId = curId;
                    busy = false;
                    curId = null;
                    curChunks = null;
                    curIndex = 0;
                    notifyEnd(doneId);
                } else {
                    speakChunk(idx + 1, false);
                }
            });
        }

        /** Called from UtteranceProgressListener.onError (binder thread). */
        void onChunkError(String utteranceId) {
            runOnUiThread(() -> {
                if (curChunks == null || curId == null) {
                    return;
                }
                if (parseChunkId(utteranceId) < 0) {
                    return;
                }
                String errId = curId;
                busy = false;
                paused = false;
                curId = null;
                curChunks = null;
                curIndex = 0;
                notifyError(errId);
            });
        }

        private void speakChunk(int index, boolean flush) {
            if (curChunks == null || index < 0 || index >= curChunks.size() || tts == null) {
                return;
            }
            curIndex = index;
            String chunk = curChunks.get(index);
            if (chunk == null || chunk.isEmpty()) {
                onChunkDone(chunkId(index));
                return;
            }
            tts.speak(chunk,
                    flush ? TextToSpeech.QUEUE_FLUSH : TextToSpeech.QUEUE_ADD,
                    null, chunkId(index));
        }

        private String chunkId(int index) {
            return "wtr" + gen + "-" + index;
        }

        /** -1 when the id belongs to an old generation (stale callback). */
        private int parseChunkId(String utteranceId) {
            if (utteranceId == null) {
                return -1;
            }
            String prefix = "wtr" + gen + "-";
            if (!utteranceId.startsWith(prefix)) {
                return -1;
            }
            try {
                return Integer.parseInt(utteranceId.substring(prefix.length()));
            } catch (NumberFormatException e) {
                return -1;
            }
        }

        private void applyVoice(String lang, double rate, double pitch, String voiceName) {
            // v12: an explicit voice name (utterance.voice, or the
            // voice picked in the app) wins; a lang picks the phone's
            // default voice for that language; no lang at all means
            // the phone's own default voice. English is only a last
            // resort when nothing else is available.
            Locale locale = null;
            if (lang != null && !lang.trim().isEmpty()) {
                try {
                    locale = Locale.forLanguageTag(lang.trim());
                } catch (Exception ignored) {
                }
            }
            MainActivity.this.applyVoice(locale, voiceName);
            float r = (float) Math.max(0.25, Math.min(4.0, rate));
            float p = (float) Math.max(0.5, Math.min(2.0, pitch));
            tts.setSpeechRate(r);
            tts.setPitch(p);
        }

        private void notifyEnd(String utteranceId) {
            if (webView == null || utteranceId == null) {
                return;
            }
            webView.evaluateJavascript(
                    "try{if(window.__wtrTtsOnEnd){window.__wtrTtsOnEnd('"
                            + escapeJs(utteranceId) + "');}}catch(e){}", null);
        }

        private void notifyError(String utteranceId) {
            if (webView == null || utteranceId == null) {
                return;
            }
            webView.evaluateJavascript(
                    "try{if(window.__wtrTtsOnError){window.__wtrTtsOnError('"
                            + escapeJs(utteranceId) + "');}}catch(e){}", null);
        }

        private String escapeJs(String s) {
            return s.replace("\\", "\\\\").replace("'", "\\'");
        }

        private String escapeJson(String s) {
            if (s == null) {
                return "";
            }
            return s.replace("\\", "\\\\").replace("\"", "\\\"");
        }
    }

    private List<String> chunkText(String text) {
        List<String> chunks = new ArrayList<>();
        int start = 0;
        while (start < text.length()) {
            int end = Math.min(start + CHUNK_SIZE, text.length());
            if (end < text.length()) {
                int dot = text.lastIndexOf(". ", end);
                int space = text.lastIndexOf(' ', end);
                int cut = dot > start ? dot + 1 : (space > start ? space : end);
                end = cut;
            }
            String chunk = text.substring(start, end).trim();
            if (!chunk.isEmpty()) {
                chunks.add(chunk);
            }
            start = end;
        }
        if (chunks.isEmpty()) {
            chunks.add(text.trim());
        }
        return chunks;
    }

    @Override
    public void onBackPressed() {
        if (offlineMode) {
            exitOfflineMode();
            return;
        }
        if (webView != null && webView.canGoBack()) {
            webView.goBack();
        } else {
            super.onBackPressed();
        }
    }

    @Override
    protected void onDestroy() {
        try {
            if (ttsActionReceiver != null) {
                unregisterReceiver(ttsActionReceiver);
            }
        } catch (Exception ignored) {
        }
        cancelOfflineNotification();
        if (tts != null) {
            tts.stop();
            tts.shutdown();
            tts = null;
        }
        if (webView != null) {
            webView.destroy();
        }
        super.onDestroy();
    }
}
