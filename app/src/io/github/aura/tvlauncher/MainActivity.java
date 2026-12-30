package io.github.aura.tvlauncher;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.util.Log;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.view.animation.DecelerateInterpolator;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Aura TV — live-aurora focus-preview launcher for Hisense VIDAA Android 8.0.
 * Derived from CleanYourTV's home launcher approach, rewritten as one Activity:
 * live aurora backdrop, hero preview with description, dock, weather + time, all-apps
 * grid with recents, and a manual-city settings panel (remote MENU key).
 */
public final class MainActivity extends Activity {
    private static final String TAG = "AuraTV";
    private static final int MODE_HOME = 0;
    private static final int MODE_GRID = 1;
    private static final int MAX_APPS = 12;
    private static final long WEATHER_INTERVAL_MS = 30L * 60L * 1000L;
    private static final long AUTO_ROTATE_MS = 15000L;
    private static final String PREFS = "aura_prefs";
    private static final String KEY_RECENTS = "recent_pkgs";

    private static final class Def {
        final String pkg, name, category, desc;
        final int main, accent;

        Def(String pkg, String name, String category, String desc, int main, int accent) {
            this.pkg = pkg;
            this.name = name;
            this.category = category;
            this.desc = desc;
            this.main = main;
            this.accent = accent;
        }
    }

    /**
     * CURATED: optional polish, never a whitelist. Entries only enrich an instalment of
     * these popular apps with a hand-written category/description and a tuned brand
     * palette. Anything not listed here - Netflix, YouTube, Plex, a local IPTV box, a
     * game - still works exactly the same: its name comes from the launcher label, its
     * colours are extracted from its icon (BrandPalette), and if the app ships a leanback
     * banner that banner becomes the big focus card.
     */
    private static final List<Def> CURATED = Arrays.asList(
            new Def("com.hunantv.license", "芒果TV", "视频 · 影视",
                    "湖南卫视王牌综艺与独播剧集，热门内容一站看。", 0xFFFF7A1A, 0xFFFF3B4E),
            new Def("com.hisensecpa.tv", "银河奇异果", "视频 · 影视",
                    "爱奇艺电视版，电影、剧集、综艺与动漫。", 0xFF16D45B, 0xFF0FBFCB),
            new Def("com.cibn.tv", "CIBN酷喵", "视频 · 影视",
                    "优酷电视版，热播剧集、电影和综艺。", 0xFF1E9BFF, 0xFF3F5BFF),
            new Def("com.ktcp.video", "云视听极光", "视频 · 影视",
                    "腾讯视频电视版，热门剧集、电影与综艺。", 0xFF2F86FF, 0xFF20D6F2),
            new Def("com.newtv.cboxtv", "央视频TV版", "视频 · 直播",
                    "央视及卫视直播、新闻体育与精品纪录片。", 0xFFFF3B30, 0xFFFF7A2F),
            new Def("com.xiaodianshi.tv.yst", "云视听小电视", "视频 · 影视",
                    "哔哩哔哩电视版，番剧、动画与知识视频。", 0xFFFF6FA8, 0xFF4FD8FF),
            new Def("com.huya.nftv", "云视听虎电竞", "视频 · 电竞",
                    "虎牙直播电视版，游戏与电竞直播。", 0xFFFF9F1C, 0xFFFFD23F),
            new Def("rocks.aston.hongguotv", "红果短剧", "短剧",
                    "红果短剧 TV 客户端，真人短剧与漫剧随心看。", 0xFFFF4D2E, 0xFFFF8C1A),
            new Def("com.dangbeimarket", "当贝市场", "应用 · 市场",
                    "电视应用市场，可安装与管理电视应用。", 0, 0),
            new Def("com.jamdeo.tv.mediacenter", "媒体中心", "媒体 · 本地",
                    "浏览和播放本地图片、视频与音乐。", 0, 0),
            new Def("com.hisense.multiscreen.screenhelper", "Hi投屏", "工具 · 投屏",
                    "把手机或电脑画面投到电视大屏。", 0, 0),
            new Def("com.android.tv.settings", "设置", "系统 · 设置",
                    "系统与电视设置入口。", 0xFF3A3A44, 0xFF4A4A5A)
    );

    /**
     * DEFAULT_DOCK: what a fresh install shows before the user picks anything. Every
     * package is skipped when absent, so this list is safe on any TV. The moment the
     * user saves its own selection in Settings, that selection replaces this list.
     */
    private static final List<String> DEFAULT_DOCK = Arrays.asList(
            "com.hunantv.license", "com.hisensecpa.tv", "com.cibn.tv", "com.ktcp.video",
            "com.newtv.cboxtv", "com.xiaodianshi.tv.yst", "com.huya.nftv",
            "rocks.aston.hongguotv");

    private static final String KEY_DOCK_PKGS = "dock_pkgs";   // user's own dock order

    private FrameLayout rootView;
    private AuroraBackdropView aurora;
    private FocusPreviewView preview;
    private DockView dockView;
    private AllAppsView allAppsView;
    private TextView greetingView, timeView, gridTitleView, gridSubView;
    private WeatherIconView weatherIcon;
    private TextView weatherTemp, weatherCity;
    private WeatherRepository weatherRepo;
    private SharedPreferences prefs;
    private Sfx sfx;
    private boolean soundEnabled;
    private TextView soundToggleView;
    private boolean autoRotateEnabled;
    private boolean autoRotateActive;
    private TextView autoRotateToggleView;

    private FrameLayout settingsOverlay;
    private EditText settingsEdit;
    private TextView settingsStatus;
    private BootIntroView bootIntro;
    private boolean introActive = false;
    private boolean bootIntroEnabled;
    private TextView bootIntroToggleView;
    private TextView dockEditView;

    private final List<AppEntry> dockItems = new ArrayList<>();
    private final List<AppEntry> allApps = new ArrayList<>();

    private int mode = MODE_HOME;
    private int selectedDock = 0;
    private int selectedGrid = 0;
    private int lastGrid = 0;
    private boolean launching = false;
    private boolean allAppsLoaded = false;
    private boolean settingsVisible = false;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable clockTick = new Runnable() {
        @Override
        public void run() {
            updateClock();
            handler.postDelayed(this, 10000L);
        }
    };
    private final Runnable weatherTick = new Runnable() {
        @Override
        public void run() {
            refreshWeather(false);
            handler.postDelayed(this, WEATHER_INTERVAL_MS);
        }
    };
    private final Runnable autoRotateTick = new Runnable() {
        @Override
        public void run() {
            if (!autoRotateEnabled || mode != MODE_HOME || settingsVisible || launching) return;
            autoRotateActive = true;
            autoAdvance();
            handler.postDelayed(this, AUTO_ROTATE_MS);
        }
    };

    /** Idle rotation: next real app every 15 s, silent, after any key it stops/resets. */
    private void autoAdvance() {
        if (dockItems.size() <= 1) return;
        int n = dockItems.size();
        int next = selectedDock;
        for (int k = 0; k < n; k++) {
            next = (next + 1) % n;
            if (!dockItems.get(next).virtualAll) break;
        }
        if (next == selectedDock) return;
        selectedDock = next;
        applyHomeSelection(true);
    }

    private void scheduleAutoRotate() {
        handler.removeCallbacks(autoRotateTick);
        if (autoRotateEnabled && mode == MODE_HOME && !settingsVisible && !launching && allAppsLoaded) {
            handler.postDelayed(autoRotateTick, AUTO_ROTATE_MS);
        }
    }

    private void stopAutoRotateAndReschedule() {
        autoRotateActive = false;
        scheduleAutoRotate();
    }

    /** Hisense's boot manager can disable third-party boot receivers; re-enable our own. */
    private void reenableBootReceiver() {
        try {
            getPackageManager().setComponentEnabledSetting(
                    new android.content.ComponentName(this, BootReceiver.class),
                    android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                    android.content.pm.PackageManager.DONT_KILL_APP);
        } catch (Throwable t) {
            Log.w(TAG, "re-enable boot receiver failed: " + t);
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        reenableBootReceiver();
        prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        weatherRepo = new WeatherRepository(this);
        soundEnabled = prefs.getBoolean("sound_enabled", true);
        autoRotateEnabled = prefs.getBoolean("auto_rotate", true);
        bootIntroEnabled = prefs.getBoolean("boot_intro_enabled", true);
        sfx = new Sfx(this);
        sfx.setEnabled(soundEnabled);

        Window w = getWindow();
        w.setFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN, WindowManager.LayoutParams.FLAG_FULLSCREEN);
        w.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
        w.setNavigationBarColor(Color.BLACK);
        w.setStatusBarColor(Color.BLACK);

        rootView = new FrameLayout(this);
        rootView.setBackgroundColor(0xFF04050B);
        rootView.setClipChildren(false);

        aurora = new AuroraBackdropView(this);
        rootView.addView(aurora, match());

        preview = new FocusPreviewView(this);
        rootView.addView(preview, match());

        allAppsView = new AllAppsView(this);
        allAppsView.setVisibility(View.INVISIBLE);
        allAppsView.setAlpha(0f);
        rootView.addView(allAppsView, match());

        dockView = new DockView(this);
        FrameLayout.LayoutParams dockLp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, dpi(156f));
        dockLp.gravity = Gravity.BOTTOM;
        rootView.addView(dockView, dockLp);

        greetingView = new TextView(this);
        greetingView.setTextColor(0xD9FFFFFF);
        greetingView.setTypeface(Ui.MEDIUM);
        greetingView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f);
        greetingView.setLetterSpacing(0.02f);
        greetingView.setIncludeFontPadding(false);
        FrameLayout.LayoutParams greetLp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT);
        greetLp.gravity = Gravity.TOP | Gravity.START;
        greetLp.leftMargin = dpi(56f);
        greetLp.topMargin = dpi(25f);
        rootView.addView(greetingView, greetLp);

        LinearLayout weatherBar = new LinearLayout(this);
        weatherBar.setOrientation(LinearLayout.HORIZONTAL);
        weatherBar.setGravity(Gravity.CENTER_VERTICAL);

        timeView = new TextView(this);
        timeView.setTextColor(0xE6FFFFFF);
        timeView.setTypeface(Ui.MEDIUM);
        timeView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f);
        timeView.setLetterSpacing(0.045f);
        timeView.setIncludeFontPadding(false);
        timeView.setFontFeatureSettings("tnum");
        weatherBar.addView(timeView, wrap());

        weatherIcon = new WeatherIconView(this);
        LinearLayout.LayoutParams iconLp = new LinearLayout.LayoutParams(dpi(25f), dpi(25f));
        iconLp.leftMargin = dpi(14f);
        weatherBar.addView(weatherIcon, iconLp);

        weatherTemp = new TextView(this);
        weatherTemp.setTextColor(0xF2FFFFFF);
        weatherTemp.setTypeface(Ui.MEDIUM);
        weatherTemp.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f);
        weatherTemp.setIncludeFontPadding(false);
        weatherTemp.setFontFeatureSettings("tnum");
        LinearLayout.LayoutParams tempLp = wrap();
        tempLp.leftMargin = dpi(6f);
        weatherBar.addView(weatherTemp, tempLp);

        weatherCity = new TextView(this);
        weatherCity.setTextColor(0xCCFFFFFF);
        weatherCity.setTypeface(Ui.MEDIUM);
        weatherCity.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f);
        weatherCity.setIncludeFontPadding(false);
        LinearLayout.LayoutParams cityLp = wrap();
        cityLp.leftMargin = dpi(9f);
        weatherBar.addView(weatherCity, cityLp);

        weatherIcon.setVisibility(View.GONE);
        weatherTemp.setVisibility(View.GONE);
        weatherCity.setVisibility(View.GONE);

        FrameLayout.LayoutParams weatherLp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT);
        weatherLp.gravity = Gravity.TOP | Gravity.END;
        weatherLp.rightMargin = dpi(56f);
        weatherLp.topMargin = dpi(23f);
        rootView.addView(weatherBar, weatherLp);

        gridTitleView = new TextView(this);
        gridTitleView.setText("全部应用");
        gridTitleView.setTextColor(0xFFFFFFFF);
        gridTitleView.setTypeface(Ui.BOLD);
        gridTitleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 26f);
        gridTitleView.setLetterSpacing(-0.02f);
        gridTitleView.setIncludeFontPadding(false);
        gridTitleView.setVisibility(View.INVISIBLE);
        gridTitleView.setAlpha(0f);
        FrameLayout.LayoutParams gtLp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT);
        gtLp.gravity = Gravity.TOP | Gravity.START;
        gtLp.leftMargin = dpi(56f);
        gtLp.topMargin = dpi(21f);
        rootView.addView(gridTitleView, gtLp);

        gridSubView = new TextView(this);
        gridSubView.setTextColor(0x99FFFFFF);
        gridSubView.setTypeface(Ui.MEDIUM);
        gridSubView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        gridSubView.setIncludeFontPadding(false);
        gridSubView.setVisibility(View.INVISIBLE);
        gridSubView.setAlpha(0f);
        FrameLayout.LayoutParams gsLp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT);
        gsLp.gravity = Gravity.TOP | Gravity.START;
        gsLp.leftMargin = dpi(56f);
        gsLp.topMargin = dpi(58f);
        rootView.addView(gridSubView, gsLp);

        setContentView(rootView);
        updateClock();
        loadApps();
        applyHomeSelection(false);

        WeatherRepository.WeatherData cached = weatherRepo.cached();
        if (cached != null) applyWeather(cached);
        refreshWeather(false);
        handleCityExtra(getIntent());
        boolean forceIntro = getIntent().getBooleanExtra("force_intro", false);
        getIntent().removeExtra("force_intro");
        getIntent().removeExtra("boot_intro");
        maybePlayBootIntro(forceIntro);
    }

    /** ADB-friendly manual city override: am start ... --es set_city CITY */
    private void handleCityExtra(Intent intent) {
        if (intent == null) return;
        String city = intent.getStringExtra("set_city");
        if (city == null || city.trim().length() == 0) return;
        intent.removeExtra("set_city");
        weatherRepo.setManualCity(city.trim(), new WeatherRepository.Callback() {
            @Override
            public void onResult(WeatherRepository.WeatherData data, String status) {
                weatherCallback(data, status);
                if (settingsVisible && settingsEdit != null) {
                    settingsEdit.setText(weatherRepo.manualCity());
                }
            }
        });
    }

    private FrameLayout.LayoutParams match() {
        return new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT);
    }

    private static LinearLayout.LayoutParams wrap() {
        return new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
    }

    private int dpi(float dp) {
        return Ui.dpi(this, dp);
    }

    // ------------------------------------------------------------------ apps

    private void loadApps() {
        PackageManager pm = getPackageManager();
        Set<String> seen = new HashSet<>();
        Map<String, Def> curated = new HashMap<>();
        for (Def d : CURATED) curated.put(d.pkg, d);

        List<AppEntry> favorites = new ArrayList<>();

        // 1) The dock follows the user's saved selection. On a fresh install that list
        //    is empty, so DEFAULT_DOCK seeds it. Either way, packages that are not
        //    installed are skipped silently - the launcher adapts to any TV.
        List<String> wanted = prefs.getStringSet(KEY_DOCK_PKGS, null) == null
                ? DEFAULT_DOCK : new ArrayList<>(prefs.getStringSet(KEY_DOCK_PKGS, new HashSet<String>()));
        for (String pkg : wanted) {
            if (pkg == null || pkg.length() == 0 || seen.contains(pkg)) continue;
            Def d = curated.containsKey(pkg) ? curated.get(pkg) : null;
            AppEntry e = d != null
                    ? AppEntry.load(this, pm, pkg, d.name, d.category, d.desc, d.main, d.accent)
                    : AppEntry.load(this, pm, pkg, null, "", "", 0, 0);
            if (e == null) {
                Log.w(TAG, "dock: not installed, skipped: " + pkg);
                continue;
            }
            seen.add(pkg);
            allApps.add(e);
            favorites.add(e);
            logEntry(e);
        }

        // 2) Curated apps that are installed but not on the dock still belong in the
        //    all-apps grid (they are real apps, the user may want them one keypress away).
        for (Def d : CURATED) {
            if (seen.contains(d.pkg) || allApps.size() >= MAX_APPS) continue;
            AppEntry e = AppEntry.load(this, pm, d.pkg, d.name, d.category, d.desc, d.main, d.accent);
            if (e == null) continue;
            seen.add(e.pkg);
            allApps.add(e);
            logEntry(e);
        }

        // 3) Everything else the TV has. Curated metadata does not apply here, but the
        //    launcher stays fully generic: display name from the app itself, colours
        //    extracted from its icon, banner used as the focus card when it exists.
        if (allApps.size() < MAX_APPS) {
            Set<String> skip = new HashSet<>(Arrays.asList(
                    getPackageName(), "com.dangbei.tvlauncher", "com.android.settings"));
            Intent q = new Intent(Intent.ACTION_MAIN);
            q.addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER);
            List<ResolveInfo> ris = pm.queryIntentActivities(q, 0);
            if (ris.isEmpty()) {   // TVs without leanback metadata fall back to plain launcher
                q = new Intent(Intent.ACTION_MAIN);
                q.addCategory(Intent.CATEGORY_LAUNCHER);
                ris = pm.queryIntentActivities(q, 0);
            }
            for (ResolveInfo ri : ris) {
                if (allApps.size() >= MAX_APPS) break;
                if (ri.activityInfo == null) continue;
                String pkg = ri.activityInfo.packageName;
                if (pkg == null || seen.contains(pkg) || skip.contains(pkg)) continue;
                ApplicationInfo ai = ri.activityInfo.applicationInfo;
                if (ai == null || (ai.flags & ApplicationInfo.FLAG_SYSTEM) != 0) continue;
                CharSequence label = ri.loadLabel(pm);
                String display = label == null ? pkg : label.toString().trim();
                if (display.length() == 0) display = pkg;
                AppEntry e = AppEntry.load(this, pm, pkg, display, "", "", 0, 0);
                if (e == null) continue;
                seen.add(pkg);
                allApps.add(e);
                logEntry(e);
            }
        }

        AppEntry allEntry = AppEntry.virtualAllApps(this, IconArt.makeAllAppsDrawable(this));
        logEntry(allEntry);
        dockItems.addAll(favorites);
        dockItems.add(allEntry);

        dockView.setItems(dockItems);
        allAppsView.setApps(allApps);
        allAppsView.setRecents(buildRecents());
        gridSubView.setText("共 " + allApps.size() + " 个应用 · 按返回键回首页");
        allAppsLoaded = !allApps.isEmpty();
        selectedDock = 0;
        selectedGrid = 0;
        lastGrid = 0;
        Log.i(TAG, "loaded: dock=" + dockItems.size() + " all=" + allApps.size()
                + " userDock=" + (prefs.getStringSet(KEY_DOCK_PKGS, null) != null));
    }

    /** Dock entries only (without the trailing 全部应用 tile). */
    private List<String> dockPkgs() {
        List<String> out = new ArrayList<>();
        for (AppEntry e : dockItems) {
            if (e != null && !e.virtualAll) out.add(e.pkg);
        }
        return out;
    }

    /** Keeps the settings row's count in step after the picker changed the dock. */
    private void refreshDockRow() {
        if (dockEditView != null) {
            dockEditView.setText("Dock 应用（当前 " + dockPkgs().size() + " 个）· 点此选择");
        }
    }

    /** Rebuilds dock + grid after the user edits its selection. */
    private void reloadApps() {
        dockItems.clear();
        allApps.clear();
        allAppsLoaded = false;
        loadApps();
        if (!dockItems.isEmpty()) applyHomeSelection(false);
    }

    private void logEntry(AppEntry e) {
        Log.i(TAG, String.format(Locale.US,
                "APP %s | %s | main=%s accent=%s src=%s | banner=%s icon=%dx%d",
                e.pkg, e.name, Ui.hex(e.mainColor), Ui.hex(e.accentColor), e.colorSource,
                e.banner != null ? String.format(Locale.US, "%.2f", e.bannerAspect) : "none",
                e.iconIntrinsicW, e.iconIntrinsicH));
    }

    private AppEntry currentHomeEntry() {
        if (dockItems.isEmpty()) return null;
        return dockItems.get(Math.max(0, Math.min(selectedDock, dockItems.size() - 1)));
    }

    private void applyHomeSelection(boolean animate) {
        AppEntry e = currentHomeEntry();
        if (e == null) return;
        preview.show(e, false, animate);
        aurora.setPalette(e.mainColor, e.accentColor, animate);
        dockView.setSelected(selectedDock, animate);
    }

    private int indexOfPackage(List<AppEntry> list, String pkg) {
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i).pkg.equals(pkg)) return i;
        }
        return -1;
    }

    // ------------------------------------------------------------------ recents

    private void recordLaunch(AppEntry e) {
        if (e == null || e.virtualAll) return;
        String raw = prefs.getString(KEY_RECENTS, "");
        List<String> list = new ArrayList<>();
        if (raw.length() > 0) {
            for (String p : raw.split(",")) {
                if (p.length() > 0 && !p.equals(e.pkg) && !list.contains(p)) list.add(p);
            }
        }
        list.add(0, e.pkg);
        while (list.size() > 10) list.remove(list.size() - 1);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < list.size(); i++) {
            if (i > 0) sb.append(',');
            sb.append(list.get(i));
        }
        prefs.edit().putString(KEY_RECENTS, sb.toString()).apply();
    }

    private List<AppEntry> buildRecents() {
        List<AppEntry> out = new ArrayList<>();
        String raw = prefs.getString(KEY_RECENTS, "");
        if (raw.length() == 0) return out;
        for (String pkg : raw.split(",")) {
            if (out.size() >= 4) break;
            int idx = indexOfPackage(allApps, pkg);
            if (idx >= 0) {
                AppEntry e = allApps.get(idx);
                if (!out.contains(e)) out.add(e);
            }
        }
        return out;
    }

    // ------------------------------------------------------------------ transitions

    private void enterAllApps() {
        if (mode == MODE_GRID || !allAppsLoaded) return;
        handler.removeCallbacks(autoRotateTick);
        autoRotateActive = false;
        mode = MODE_GRID;
        AppEntry cur = currentHomeEntry();
        int idx = Math.max(0, Math.min(lastGrid, allApps.size() - 1));
        if (cur != null && !cur.virtualAll) {
            int found = indexOfPackage(allApps, cur.pkg);
            if (found >= 0) idx = found;
        }
        selectedGrid = idx;
        lastGrid = idx;
        allAppsView.setRecents(buildRecents());
        allAppsView.setSelected(idx, false);
        AppEntry focused = allApps.get(idx);
        preview.show(focused, true, true);
        aurora.setPalette(focused.mainColor, focused.accentColor, true);

        allAppsView.animate().cancel();
        allAppsView.setVisibility(View.VISIBLE);
        allAppsView.setAlpha(0f);
        allAppsView.setTranslationY(dpi(12f));
        allAppsView.animate().alpha(1f).translationY(0f)
                .setDuration(240L).setInterpolator(new DecelerateInterpolator(1.8f)).start();

        dockView.animate().cancel();
        dockView.animate().alpha(0f).translationY(dpi(14f))
                .setDuration(180L).setInterpolator(new DecelerateInterpolator(1.6f))
                .withEndAction(new Runnable() {
                    @Override
                    public void run() {
                        if (mode == MODE_GRID) dockView.setVisibility(View.INVISIBLE);
                    }
                }).start();
        greetingView.animate().cancel();
        greetingView.animate().alpha(0f).setDuration(140L)
                .withEndAction(new Runnable() {
                    @Override
                    public void run() {
                        if (mode == MODE_GRID) greetingView.setVisibility(View.INVISIBLE);
                    }
                }).start();
        showGridHeader(true);
    }

    private void exitToHome(boolean animate) {
        if (mode == MODE_HOME) return;
        mode = MODE_HOME;
        allAppsView.animate().cancel();
        if (animate) {
            allAppsView.animate().alpha(0f).translationY(dpi(10f)).setDuration(180L)
                    .withEndAction(new Runnable() {
                        @Override
                        public void run() {
                            if (mode == MODE_HOME) allAppsView.setVisibility(View.INVISIBLE);
                        }
                    }).start();
        } else {
            allAppsView.setVisibility(View.INVISIBLE);
            allAppsView.setAlpha(0f);
            allAppsView.setTranslationY(0f);
        }
        showGridHeader(false);

        greetingView.animate().cancel();
        greetingView.setVisibility(View.VISIBLE);
        dockView.animate().cancel();
        dockView.setVisibility(View.VISIBLE);
        if (animate) {
            greetingView.setAlpha(0f);
            greetingView.animate().alpha(1f).setDuration(220L).start();
            dockView.setAlpha(0f);
            dockView.setTranslationY(dpi(14f));
            dockView.animate().alpha(1f).translationY(0f)
                    .setDuration(240L).setInterpolator(new DecelerateInterpolator(1.8f)).start();
        } else {
            greetingView.setAlpha(1f);
            dockView.setAlpha(1f);
            dockView.setTranslationY(0f);
        }
        applyHomeSelection(animate);
        scheduleAutoRotate();
    }

    private void showGridHeader(final boolean show) {
        gridTitleView.animate().cancel();
        gridSubView.animate().cancel();
        if (show) {
            gridTitleView.setVisibility(View.VISIBLE);
            gridSubView.setVisibility(View.VISIBLE);
            gridTitleView.setAlpha(0f);
            gridSubView.setAlpha(0f);
            gridTitleView.animate().alpha(1f).setDuration(220L).start();
            gridSubView.animate().alpha(1f).setDuration(240L).start();
        } else if (gridTitleView.getVisibility() == View.VISIBLE) {
            gridTitleView.animate().alpha(0f).setDuration(130L)
                    .withEndAction(new Runnable() {
                        @Override
                        public void run() {
                            if (mode == MODE_HOME) gridTitleView.setVisibility(View.INVISIBLE);
                        }
                    }).start();
            gridSubView.animate().alpha(0f).setDuration(130L)
                    .withEndAction(new Runnable() {
                        @Override
                        public void run() {
                            if (mode == MODE_HOME) gridSubView.setVisibility(View.INVISIBLE);
                        }
                    }).start();
        }
    }

    private void moveDock(int delta) {
        if (dockItems.isEmpty()) return;
        int n = dockItems.size();
        int next = ((selectedDock + delta) % n + n) % n;
        if (next == selectedDock) return;
        selectedDock = next;
        sfx.playSwitch();
        applyHomeSelection(true);
    }

    private void moveGrid(int dx, int dy) {
        int next = allAppsView.moveFocus(dx, dy);
        if (next < 0 || next == selectedGrid) return;
        selectedGrid = next;
        lastGrid = next;
        sfx.playSwitch();
        AppEntry e = allApps.get(next);
        allAppsView.setSelected(next, true);
        preview.show(e, true, true);
        aurora.setPalette(e.mainColor, e.accentColor, true);
    }

    private void launchEntry(AppEntry e) {
        if (e == null) return;
        sfx.playConfirm();
        if (e.virtualAll || e.launchIntent == null) {
            enterAllApps();
            return;
        }
        handler.removeCallbacks(autoRotateTick);
        autoRotateActive = false;
        recordLaunch(e);
        allAppsView.setRecents(buildRecents());
        Intent i = new Intent(e.launchIntent);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
        launching = true;
        try {
            startActivity(i);
        } catch (Throwable t) {
            launching = false;
            Log.w(TAG, "launch failed " + e.pkg + ": " + t);
        }
    }

    // ------------------------------------------------------------------ weather

    private void refreshWeather(boolean force) {
        weatherRepo.refreshIfNeeded(force, new WeatherRepository.Callback() {
            @Override
            public void onResult(WeatherRepository.WeatherData data, String status) {
                if (data != null) applyWeather(data);
                if (settingsVisible && settingsStatus != null && status != null) {
                    settingsStatus.setText(status);
                }
            }
        });
    }

    private void applyWeather(WeatherRepository.WeatherData data) {
        if (data == null) return;
        weatherIcon.setVisibility(View.VISIBLE);
        weatherTemp.setVisibility(View.VISIBLE);
        weatherCity.setVisibility(View.VISIBLE);
        weatherIcon.setKind(WeatherIconView.kindFromWmo(data.weatherCode));
        weatherTemp.setText(Math.round(data.temperatureC) + "°C");
        weatherCity.setText(data.label);
    }

    // ------------------------------------------------------------------ manual city settings (MENU key)

    private GradientDrawable roundedBg(int color, float radiusDp, float strokeWidthDp, int strokeColor) {
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.RECTANGLE);
        d.setColor(color);
        d.setCornerRadius(Ui.dp(this, radiusDp));
        if (strokeWidthDp > 0) d.setStroke(dpi(strokeWidthDp), strokeColor);
        return d;
    }

    private StateListDrawable fieldBackground() {
        StateListDrawable s = new StateListDrawable();
        s.addState(new int[]{android.R.attr.state_focused}, roundedBg(0x2EFFFFFF, 12f, 1.2f, 0xB3FFFFFF));
        s.addState(new int[]{}, roundedBg(0x14FFFFFF, 12f, 1f, 0x22FFFFFF));
        return s;
    }

    private TextView makeButton(String label, final Runnable action) {
        TextView b = new TextView(this);
        b.setText(label);
        b.setTextColor(0xFFFFFFFF);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f);
        b.setTypeface(Ui.MEDIUM);
        b.setGravity(Gravity.CENTER);
        b.setIncludeFontPadding(false);
        b.setPadding(dpi(22f), dpi(13f), dpi(22f), dpi(13f));
        b.setFocusable(true);
        b.setClickable(true);
        b.setBackground(fieldBackground());
        b.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                action.run();
            }
        });
        return b;
    }

    private void showSettings() {
        if (settingsVisible) return;
        settingsVisible = true;
        aurora.pause();

        settingsOverlay = new FrameLayout(this);
        settingsOverlay.setBackgroundColor(0xFF04050B);
        settingsOverlay.setClickable(true);

        // Static aurora backdrop in the palette of the app behind: same tone as home,
        // rendered once (no animation, no timers) so the page feels part of the launcher.
        AppEntry cur = currentHomeEntry();
        if (mode == MODE_GRID && selectedGrid >= 0 && selectedGrid < allApps.size()) {
            cur = allApps.get(selectedGrid);
        }
        int mainColor = cur != null ? cur.mainColor : 0xFF2A2A33;
        int accentColor = cur != null ? cur.accentColor : 0xFF3F3F4D;
        StaticAuroraView backdrop = new StaticAuroraView(this);
        backdrop.setPalette(mainColor, accentColor);
        settingsOverlay.addView(backdrop, match());

        View scrim = new View(this);
        scrim.setBackgroundColor(0x4004050B);
        settingsOverlay.addView(scrim, match());

        // One rounded glass card: same corner language and white typography as home.
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setBackground(roundedBg(0xB80B0E16, 26f, 1f, 0x24FFFFFF));
        panel.setPadding(dpi(40f), dpi(22f), dpi(40f), dpi(16f));
        FrameLayout.LayoutParams panelLp = new FrameLayout.LayoutParams(dpi(780f),
                FrameLayout.LayoutParams.WRAP_CONTENT);
        panelLp.gravity = Gravity.TOP | Gravity.START;
        panelLp.leftMargin = dpi(64f);
        panelLp.topMargin = dpi(30f);

        TextView title = new TextView(this);
        title.setText("设置");
        title.setTextColor(0xFFFFFFFF);
        title.setTypeface(Ui.BOLD);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 32f);
        title.setIncludeFontPadding(false);
        panel.addView(title);

        TextView section = new TextView(this);
        section.setText("天气城市（手动兜底）");
        section.setTextColor(0xB3FFFFFF);
        section.setTypeface(Ui.MEDIUM);
        section.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f);
        section.setIncludeFontPadding(false);
        LinearLayout.LayoutParams secLp = wrap();
        secLp.topMargin = dpi(14f);
        panel.addView(section, secLp);

        settingsEdit = new EditText(this);
        settingsEdit.setSingleLine(true);
        settingsEdit.setTextSize(TypedValue.COMPLEX_UNIT_SP, 21f);
        settingsEdit.setTextColor(0xFFFFFFFF);
        settingsEdit.setHintTextColor(0x66FFFFFF);
        settingsEdit.setTypeface(Ui.REGULAR);
        settingsEdit.setHint("请输入城市名，请勿填写详细住址");
        settingsEdit.setInputType(InputType.TYPE_CLASS_TEXT);
        settingsEdit.setImeOptions(EditorInfo.IME_ACTION_DONE);
        settingsEdit.setPadding(dpi(18f), dpi(12f), dpi(18f), dpi(12f));
        settingsEdit.setBackground(fieldBackground());
        settingsEdit.setSelectAllOnFocus(true);
        settingsEdit.setText(weatherRepo.manualCity());
        LinearLayout.LayoutParams editLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dpi(48f));
        editLp.topMargin = dpi(8f);
        panel.addView(settingsEdit, editLp);

        // Pressing "done" on the IME, or OK on the remote while the field has focus, has
        // to commit the city. Without this the only way to save was to move focus down to
        // the button, and a user who typed a name and pressed OK saw the old city stay
        // put, which reads as "the search found nothing".
        settingsEdit.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            @Override
            public boolean onEditorAction(TextView v, int actionId, KeyEvent event) {
                boolean done = actionId == EditorInfo.IME_ACTION_DONE
                        || actionId == EditorInfo.IME_ACTION_GO
                        || (event != null && event.getKeyCode() == KeyEvent.KEYCODE_ENTER
                            && event.getAction() == KeyEvent.ACTION_DOWN);
                if (done) {
                    submitCity();
                    return true;
                }
                return false;
            }
        });

        settingsStatus = new TextView(this);
        settingsStatus.setText("留空并恢复自动定位；自动定位来自当前公网 IP，手动填写优先。");
        settingsStatus.setTextColor(0xB3FFFFFF);
        settingsStatus.setTypeface(Ui.REGULAR);
        settingsStatus.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
        settingsStatus.setIncludeFontPadding(false);
        LinearLayout.LayoutParams statusLp = wrap();
        statusLp.topMargin = dpi(6f);
        panel.addView(settingsStatus, statusLp);

        onCreateExtraSettings(panel);

        LinearLayout buttons = new LinearLayout(this);
        buttons.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams btnRowLp = wrap();
        btnRowLp.topMargin = dpi(12f);
        panel.addView(buttons, btnRowLp);

        TextView save = makeButton("保存并更新", new Runnable() {
            @Override
            public void run() {
                submitCity();
            }
        });
        buttons.addView(save);

        TextView auto = makeButton("恢复自动定位", new Runnable() {
            @Override
            public void run() {
                settingsStatus.setText("正在恢复自动定位…");
                weatherRepo.setManualCity("", new WeatherRepository.Callback() {
                    @Override
                    public void onResult(WeatherRepository.WeatherData data, String status) {
                        weatherCallback(data, status);
                        if (settingsVisible) settingsEdit.setText("");
                    }
                });
            }
        });
        LinearLayout.LayoutParams autoLp = wrap();
        autoLp.leftMargin = dpi(12f);
        buttons.addView(auto, autoLp);

        TextView close = makeButton("关闭", new Runnable() {
            @Override
            public void run() {
                hideSettings();
            }
        });
        LinearLayout.LayoutParams closeLp = wrap();
        closeLp.leftMargin = dpi(12f);
        buttons.addView(close, closeLp);

        TextView hint = new TextView(this);
        hint.setText("按遥控器菜单键打开本页 · 方向键移动焦点 · OK 确认 · 返回键关闭");
        hint.setTextColor(0x80FFFFFF);
        hint.setTypeface(Ui.REGULAR);
        hint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        hint.setIncludeFontPadding(false);
        LinearLayout.LayoutParams hintLp = wrap();
        hintLp.topMargin = dpi(10f);
        panel.addView(hint, hintLp);

        settingsOverlay.addView(panel, panelLp);
        rootView.addView(settingsOverlay, match());
        // Keep the focus inside the card for the same reason as the dock picker: a stray
        // down-press at the bottom would otherwise land on a launcher tile behind the scrim.
        if (close.getId() == View.NO_ID) close.setId(View.generateViewId());
        if (settingsEdit.getId() == View.NO_ID) settingsEdit.setId(View.generateViewId());
        close.setNextFocusDownId(settingsEdit.getId());
        settingsEdit.setNextFocusUpId(close.getId());
        settingsEdit.requestFocus();
    }

    /** Reads the city field and commits it. Shared by the button and the IME action. */
    private void submitCity() {
        if (settingsEdit == null || settingsStatus == null) return;
        String city = settingsEdit.getText().toString().trim();

        // An IME that commits the pinyin and the chosen candidate in one go can leave the
        // same word stranded twice ("AA"). Collapse an immediately repeated tail once.
        int len = city.length();
        if (len >= 4) {
            int half = len / 2;
            if (len % 2 == 0 && city.substring(0, half).equals(city.substring(half))) {
                city = city.substring(0, half);
            }
        }

        if (city.length() == 0) {
            settingsStatus.setText("正在恢复自动定位…");
            weatherRepo.setManualCity("", new WeatherRepository.Callback() {
                @Override
                public void onResult(WeatherRepository.WeatherData data, String status) {
                    weatherCallback(data, status);
                    if (settingsVisible) settingsEdit.setText("");
                }
            });
        } else {
            settingsStatus.setText("正在查找城市并更新天气…");
            weatherRepo.setManualCity(city, new WeatherRepository.Callback() {
                @Override
                public void onResult(WeatherRepository.WeatherData data, String status) {
                    weatherCallback(data, status);
                }
            });
        }
    }

    /** Adds the marimba sound toggle row to the settings panel (default ON). */
    private void onCreateExtraSettings(LinearLayout panel) {
        soundToggleView = new TextView(this);
        soundToggleView.setText(soundEnabled ? "按键音效：开" : "按键音效：关");
        soundToggleView.setTextColor(0xFFFFFFFF);
        soundToggleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f);
        soundToggleView.setTypeface(Ui.MEDIUM);
        soundToggleView.setGravity(Gravity.CENTER_VERTICAL);
        soundToggleView.setIncludeFontPadding(false);
        soundToggleView.setPadding(dpi(18f), dpi(13f), dpi(18f), dpi(13f));
        soundToggleView.setFocusable(true);
        soundToggleView.setClickable(true);
        soundToggleView.setBackground(fieldBackground());
        soundToggleView.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                soundEnabled = !soundEnabled;
                prefs.edit().putBoolean("sound_enabled", soundEnabled).apply();
                sfx.setEnabled(soundEnabled);
                soundToggleView.setText(soundEnabled ? "按键音效：开" : "按键音效：关");
                if (soundEnabled) sfx.playSwitch();
            }
        });
        LinearLayout.LayoutParams toggleLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dpi(44f));
        toggleLp.topMargin = dpi(8f);
        panel.addView(soundToggleView, toggleLp);

        autoRotateToggleView = new TextView(this);
        autoRotateToggleView.setText(autoRotateEnabled ? "待机轮换：开（15 秒）" : "待机轮换：关");
        autoRotateToggleView.setTextColor(0xFFFFFFFF);
        autoRotateToggleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f);
        autoRotateToggleView.setTypeface(Ui.MEDIUM);
        autoRotateToggleView.setGravity(Gravity.CENTER_VERTICAL);
        autoRotateToggleView.setIncludeFontPadding(false);
        autoRotateToggleView.setPadding(dpi(18f), dpi(13f), dpi(18f), dpi(13f));
        autoRotateToggleView.setFocusable(true);
        autoRotateToggleView.setClickable(true);
        autoRotateToggleView.setBackground(fieldBackground());
        autoRotateToggleView.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                autoRotateEnabled = !autoRotateEnabled;
                prefs.edit().putBoolean("auto_rotate", autoRotateEnabled).apply();
                autoRotateToggleView.setText(autoRotateEnabled ? "待机轮换：开（15 秒）" : "待机轮换：关");
                if (autoRotateEnabled) {
                    scheduleAutoRotate();
                } else {
                    handler.removeCallbacks(autoRotateTick);
                    autoRotateActive = false;
                }
                if (soundEnabled) sfx.playSwitch();
            }
        });
        LinearLayout.LayoutParams rotLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dpi(44f));
        rotLp.topMargin = dpi(6f);
        panel.addView(autoRotateToggleView, rotLp);

        bootIntroToggleView = new TextView(this);
        bootIntroToggleView.setText(bootIntroEnabled ? "开机动画：开" : "开机动画：关");
        bootIntroToggleView.setTextColor(0xFFFFFFFF);
        bootIntroToggleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f);
        bootIntroToggleView.setTypeface(Ui.MEDIUM);
        bootIntroToggleView.setGravity(Gravity.CENTER_VERTICAL);
        bootIntroToggleView.setIncludeFontPadding(false);
        bootIntroToggleView.setPadding(dpi(18f), dpi(11f), dpi(18f), dpi(11f));
        bootIntroToggleView.setFocusable(true);
        bootIntroToggleView.setClickable(true);
        bootIntroToggleView.setBackground(fieldBackground());
        bootIntroToggleView.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                bootIntroEnabled = !bootIntroEnabled;
                prefs.edit().putBoolean("boot_intro_enabled", bootIntroEnabled).apply();
                bootIntroToggleView.setText(bootIntroEnabled ? "开机动画：开" : "开机动画：关");
                if (soundEnabled) sfx.playSwitch();
            }
        });
        LinearLayout.LayoutParams bootLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dpi(44f));
        bootLp.topMargin = dpi(6f);
        panel.addView(bootIntroToggleView, bootLp);

        dockEditView = new TextView(this);
        dockEditView.setText("Dock 应用（当前 " + dockPkgs().size() + " 个）· 点此选择");
        dockEditView.setTextColor(0xFFFFFFFF);
        dockEditView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f);
        dockEditView.setTypeface(Ui.MEDIUM);
        dockEditView.setGravity(Gravity.CENTER_VERTICAL);
        dockEditView.setIncludeFontPadding(false);
        dockEditView.setPadding(dpi(18f), dpi(11f), dpi(18f), dpi(11f));
        dockEditView.setFocusable(true);
        dockEditView.setClickable(true);
        dockEditView.setBackground(fieldBackground());
        dockEditView.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (soundEnabled) sfx.playSwitch();
                showDockPicker();
            }
        });
        LinearLayout.LayoutParams dockLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dpi(44f));
        dockLp.topMargin = dpi(6f);
        panel.addView(dockEditView, dockLp);
    }

    /**
     * Second-level panel: every launchable app on the TV with a checkbox-style row.
     * Tapping a row toggles dock membership; the dock order is the order shown here.
     * Works for any package, curated or not - the launcher is not tied to a brand list.
     */
    private void showDockPicker() {
        List<AppEntry> candidates = loadLaunchableApps();
        if (candidates.isEmpty()) return;

        FrameLayout overlay = new FrameLayout(this);
        overlay.setBackgroundColor(0xCC04050B);
        overlay.setFocusable(true);

        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setBackground(roundedBg(0xB80B0E16, 26f, 1f, 0x24FFFFFF));
        panel.setPadding(dpi(34f), dpi(20f), dpi(34f), dpi(16f));
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(dpi(720f),
                FrameLayout.LayoutParams.WRAP_CONTENT);
        lp.gravity = Gravity.CENTER;

        TextView title = new TextView(this);
        title.setText("Dock 应用");
        title.setTextColor(0xFFFFFFFF);
        title.setTypeface(Ui.BOLD);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 28f);
        title.setIncludeFontPadding(false);
        panel.addView(title);

        TextView sub = new TextView(this);
        sub.setText("勾选的应用会出现在首页图标栏 · 顺序即列表顺序 · 未安装的自动跳过");
        sub.setTextColor(0xB3FFFFFF);
        sub.setTypeface(Ui.REGULAR);
        sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        sub.setIncludeFontPadding(false);
        LinearLayout.LayoutParams subLp = wrap();
        subLp.topMargin = dpi(6f);
        subLp.bottomMargin = dpi(8f);
        panel.addView(sub, subLp);

        final List<String> current = new ArrayList<>(dockPkgs());
        final List<TextView> rows = new ArrayList<>();

        // The list is scrollable: any TV can carry dozens of apps, and the panel must
        // never push its buttons off the bottom of a 1080p screen.
        ScrollView scroller = new ScrollView(this);
        scroller.setVerticalScrollBarEnabled(false);
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        scroller.addView(list);

        for (final AppEntry e : candidates) {
            final TextView row = new TextView(this);
            final boolean on = current.contains(e.pkg);
            row.setText((on ? "✓  " : "     ") + e.name);
            row.setTextColor(on ? 0xFFFFFFFF : 0xB3FFFFFF);
            row.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f);
            row.setTypeface(Ui.MEDIUM);
            row.setIncludeFontPadding(false);
            row.setPadding(dpi(14f), dpi(9f), dpi(14f), dpi(9f));
            row.setFocusable(true);
            row.setClickable(true);
            row.setBackground(fieldBackground());
            row.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (current.contains(e.pkg)) {
                        current.remove(e.pkg);
                    } else {
                        current.add(e.pkg);
                    }
                    final boolean nowOn = current.contains(e.pkg);
                    row.setText((nowOn ? "✓  " : "     ") + e.name);
                    row.setTextColor(nowOn ? 0xFFFFFFFF : 0xB3FFFFFF);
                    if (soundEnabled) sfx.playSwitch();
                }
            });
            row.setOnFocusChangeListener(new View.OnFocusChangeListener() {
                @Override
                public void onFocusChange(View v, boolean hasFocus) {
                    if (hasFocus) scroller.smoothScrollTo(0, Math.max(0, v.getTop() - dpi(30f)));
                }
            });
            LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, dpi(40f));
            rowLp.topMargin = dpi(4f);
            list.addView(row, rowLp);
            rows.add(row);
        }
        LinearLayout.LayoutParams scLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dpi(290f));
        scLp.topMargin = dpi(4f);
        panel.addView(scroller, scLp);

        LinearLayout buttons = new LinearLayout(this);
        buttons.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams btnLp = wrap();
        btnLp.topMargin = dpi(12f);
        panel.addView(buttons, btnLp);

        TextView save = makeButton("保存", new Runnable() {
            @Override
            public void run() {
                prefs.edit().putStringSet(KEY_DOCK_PKGS, new HashSet<>(current)).apply();
                rootView.removeView(overlay);
                reloadApps();
                refreshDockRow();
                if (!settingsVisible) showSettings();
            }
        });
        buttons.addView(save);

        TextView reset = makeButton("恢复推荐", new Runnable() {
            @Override
            public void run() {
                prefs.edit().remove(KEY_DOCK_PKGS).apply();
                rootView.removeView(overlay);
                reloadApps();
                refreshDockRow();
                if (!settingsVisible) showSettings();
            }
        });
        LinearLayout.LayoutParams resetLp = wrap();
        resetLp.leftMargin = dpi(12f);
        buttons.addView(reset, resetLp);

        TextView cancel = makeButton("取消", new Runnable() {
            @Override
            public void run() {
                rootView.removeView(overlay);
            }
        });
        LinearLayout.LayoutParams cancelLp = wrap();
        cancelLp.leftMargin = dpi(12f);
        buttons.addView(cancel, cancelLp);

        overlay.addView(panel, lp);
        rootView.addView(overlay, match());
        // Focus must never escape a modal: on a remote there is no pointer to steer back,
        // and the home tiles underneath would steal the OK press. Pin the last row to the
        // button row, the buttons back up to the last row, and the first row's "up" to the
        // first button, so the panel behaves like one closed loop.
        if (!rows.isEmpty()) {
            TextView firstRow = rows.get(0);
            TextView lastRow = rows.get(rows.size() - 1);
            TextView[] btns = {save, reset, cancel};
            for (TextView b : btns) {
                if (b.getId() == View.NO_ID) b.setId(View.generateViewId());
                b.setNextFocusUpId(lastRow.getId());
                b.setNextFocusDownId(firstRow.getId());
            }
            if (lastRow.getId() == View.NO_ID) lastRow.setId(View.generateViewId());
            if (firstRow.getId() == View.NO_ID) firstRow.setId(View.generateViewId());
            lastRow.setNextFocusDownId(save.getId());
            firstRow.setNextFocusUpId(save.getId());
            firstRow.requestFocus();
        }
    }

    /** All launchable apps on this TV, curated ones first, then alphabetical. */
    private List<AppEntry> loadLaunchableApps() {
        PackageManager pm = getPackageManager();
        Map<String, Def> curated = new HashMap<>();
        for (Def d : CURATED) curated.put(d.pkg, d);
        List<AppEntry> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        Set<String> skip = new HashSet<>(Arrays.asList(
                getPackageName(), "com.dangbei.tvlauncher", "com.android.settings"));

        for (Def d : CURATED) {
            AppEntry e = AppEntry.load(this, pm, d.pkg, d.name, d.category, d.desc, d.main, d.accent);
            if (e == null) continue;
            seen.add(e.pkg);
            out.add(e);
        }
        Intent q = new Intent(Intent.ACTION_MAIN);
        q.addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER);
        List<ResolveInfo> ris = pm.queryIntentActivities(q, 0);
        if (ris.isEmpty()) {
            q = new Intent(Intent.ACTION_MAIN);
            q.addCategory(Intent.CATEGORY_LAUNCHER);
            ris = pm.queryIntentActivities(q, 0);
        }
        for (ResolveInfo ri : ris) {
            if (ri.activityInfo == null) continue;
            String pkg = ri.activityInfo.packageName;
            if (pkg == null || seen.contains(pkg) || skip.contains(pkg)) continue;
            AppEntry e = AppEntry.load(this, pm, pkg, null, "", "", 0, 0);
            if (e == null) continue;
            seen.add(pkg);
            out.add(e);
        }
        return out;
    }

    private void weatherCallback(WeatherRepository.WeatherData data, String status) {
        if (data != null) applyWeather(data);
        if (settingsVisible && settingsStatus != null && status != null) {
            settingsStatus.setText(status);
        }
    }

    private void hideSettings() {
        if (!settingsVisible) return;
        settingsVisible = false;
        if (settingsOverlay != null) {
            rootView.removeView(settingsOverlay);
            settingsOverlay = null;
        }
        settingsEdit = null;
        settingsStatus = null;
        aurora.wake();
        scheduleAutoRotate();
    }

    // ------------------------------------------------------------ boot transition

    /** Plays the short Aura intro once after boot (or via adb --ez boot_intro true). */
    private void playBootIntro() {
        if (!bootIntroEnabled) return;
        if (introActive || bootIntro != null || rootView == null) return;
        introActive = true;
        Log.i(TAG, "boot intro start");
        handler.removeCallbacks(autoRotateTick);
        autoRotateActive = false;
        for (View v : homeContentViews()) {
            if (v == null) continue;
            v.animate().cancel();
            v.setAlpha(0f);
        }
        bootIntro = new BootIntroView(this, new BootIntroView.Listener() {
            @Override
            public void onReveal() {
                revealHomeContent();
            }

            @Override
            public void onFinished() {
                finishBootIntro();
            }
        });
        rootView.addView(bootIntro, match());
        rootView.post(new Runnable() {
            @Override
            public void run() {
                if (bootIntro != null && introActive) bootIntro.start();
            }
        });
    }

    private View[] homeContentViews() {
        return new View[]{preview, greetingView, timeView, weatherIcon, weatherTemp, weatherCity, dockView};
    }

    private void revealHomeContent() {
        View[] content = homeContentViews();
        for (int i = 0; i < content.length; i++) {
            View v = content[i];
            if (v == null) continue;
            v.animate().cancel();
            v.setAlpha(0f);
            v.setTranslationY(dpi(14f));
            v.animate().alpha(1f).translationY(0f)
                    .setStartDelay(i * 45L)
                    .setDuration(480L)
                    .setInterpolator(new DecelerateInterpolator(1.6f))
                    .start();
        }
    }

    private void finishBootIntro() {
        if (bootIntro != null) {
            View v = bootIntro;
            bootIntro = null;
            v.animate().cancel();
            if (rootView != null) rootView.removeView(v);
        }
        introActive = false;
        Log.i(TAG, "boot intro finished");
        aurora.wake();
        scheduleAutoRotate();
    }

    private void cancelBootIntro() {
        if (bootIntro != null) {
            bootIntro.cancel();
            if (rootView != null) rootView.removeView(bootIntro);
            bootIntro = null;
        }
        if (introActive) {
            introActive = false;
            for (View v : homeContentViews()) {
                if (v == null) continue;
                v.animate().cancel();
                v.setAlpha(1f);
                v.setTranslationY(0f);
            }
        }
    }

    /** Any remote key skips the boot intro immediately and reveals the desk. */
    private void skipBootIntro() {
        if (!introActive && bootIntro == null) return;
        if (bootIntro != null) {
            bootIntro.cancel();
            if (rootView != null) rootView.removeView(bootIntro);
            bootIntro = null;
        }
        introActive = false;
        for (View v : homeContentViews()) {
            if (v == null) continue;
            v.animate().cancel();
            v.setAlpha(1f);
            v.setTranslationY(0f);
        }
        Log.i(TAG, "boot intro skipped");
        aurora.wake();
        scheduleAutoRotate();
    }

    // ------------------------------------------------------------------ keys

    private static boolean isOkKey(int keyCode) {
        return keyCode == KeyEvent.KEYCODE_DPAD_CENTER
                || keyCode == KeyEvent.KEYCODE_ENTER
                || keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER
                || keyCode == KeyEvent.KEYCODE_BUTTON_A;
    }

    private static boolean isHandledKey(int keyCode) {
        return keyCode == KeyEvent.KEYCODE_DPAD_LEFT
                || keyCode == KeyEvent.KEYCODE_DPAD_RIGHT
                || keyCode == KeyEvent.KEYCODE_DPAD_UP
                || keyCode == KeyEvent.KEYCODE_DPAD_DOWN
                || keyCode == KeyEvent.KEYCODE_BACK
                || keyCode == KeyEvent.KEYCODE_BUTTON_B
                || keyCode == KeyEvent.KEYCODE_MENU
                || keyCode == KeyEvent.KEYCODE_SETTINGS
                || isOkKey(keyCode);
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        final int kc = event.getKeyCode();
        if (introActive) {
            if (event.getAction() == KeyEvent.ACTION_DOWN) skipBootIntro();
            return true;
        }
        if (settingsVisible) {
            if (kc == KeyEvent.KEYCODE_BACK || kc == KeyEvent.KEYCODE_BUTTON_B) {
                if (event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) {
                    hideSettings();
                    sfx.playBack();
                }
                return true;
            }
            return super.dispatchKeyEvent(event);
        }
        if (kc == KeyEvent.KEYCODE_MENU || kc == KeyEvent.KEYCODE_SETTINGS) {
            if (event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) {
                handler.removeCallbacks(autoRotateTick);
                autoRotateActive = false;
                showSettings();
            }
            return true;
        }
        if (!isHandledKey(kc)) return super.dispatchKeyEvent(event);
        if (event.getAction() == KeyEvent.ACTION_UP) return true;
        if (event.getAction() != KeyEvent.ACTION_DOWN) return true;

        aurora.wake();
        stopAutoRotateAndReschedule();
        boolean repeat = event.getRepeatCount() > 0;
        if (mode == MODE_HOME) {
            switch (kc) {
                case KeyEvent.KEYCODE_DPAD_LEFT:
                    moveDock(-1);
                    return true;
                case KeyEvent.KEYCODE_DPAD_RIGHT:
                    moveDock(1);
                    return true;
                case KeyEvent.KEYCODE_DPAD_UP:
                    if (!repeat) enterAllApps();
                    return true;
                case KeyEvent.KEYCODE_DPAD_DOWN:
                    return true;
                case KeyEvent.KEYCODE_DPAD_CENTER:
                case KeyEvent.KEYCODE_ENTER:
                case KeyEvent.KEYCODE_NUMPAD_ENTER:
                case KeyEvent.KEYCODE_BUTTON_A:
                    if (!repeat) launchEntry(currentHomeEntry());
                    return true;
                case KeyEvent.KEYCODE_BACK:
                case KeyEvent.KEYCODE_BUTTON_B:
                    return true;
                default:
                    return true;
            }
        } else {
            switch (kc) {
                case KeyEvent.KEYCODE_DPAD_LEFT:
                    moveGrid(-1, 0);
                    return true;
                case KeyEvent.KEYCODE_DPAD_RIGHT:
                    moveGrid(1, 0);
                    return true;
                case KeyEvent.KEYCODE_DPAD_UP:
                    moveGrid(0, -1);
                    return true;
                case KeyEvent.KEYCODE_DPAD_DOWN:
                    moveGrid(0, 1);
                    return true;
                case KeyEvent.KEYCODE_DPAD_CENTER:
                case KeyEvent.KEYCODE_ENTER:
                case KeyEvent.KEYCODE_NUMPAD_ENTER:
                case KeyEvent.KEYCODE_BUTTON_A:
                    if (!repeat && selectedGrid >= 0 && selectedGrid < allApps.size()) {
                        launchEntry(allApps.get(selectedGrid));
                    }
                    return true;
                case KeyEvent.KEYCODE_BACK:
                case KeyEvent.KEYCODE_BUTTON_B:
                    if (!repeat) {
                        sfx.playBack();
                        exitToHome(true);
                    }
                    return true;
                default:
                    return true;
            }
        }
    }

    @Override
    public void onBackPressed() {
        if (settingsVisible) {
            hideSettings();
            sfx.playBack();
        } else if (mode == MODE_GRID) {
            sfx.playBack();
            exitToHome(true);
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        if (settingsVisible) hideSettings();
        if (mode == MODE_GRID) {
            exitToHome(false);
        } else {
            applyHomeSelection(false);
        }
        handleCityExtra(intent);
        stopAutoRotateAndReschedule();
        if (intent.getBooleanExtra("boot_intro", false) || intent.getBooleanExtra("force_intro", false)) {
            boolean force = intent.getBooleanExtra("force_intro", false);
            intent.removeExtra("force_intro");
            intent.removeExtra("boot_intro");
            maybePlayBootIntro(force);
        }
    }

    /**
     * Cold-start detection that does not depend on a boot broadcast: compares the
     * system boot_count with the one stored when the intro last played, and only
     * plays during the first 3 minutes of uptime. Manual test: --ez force_intro true.
     */
    private void maybePlayBootIntro(boolean force) {
        if (!bootIntroEnabled) return;
        int bc = -1;
        try {
            bc = android.provider.Settings.Global.getInt(getContentResolver(), "boot_count", -1);
        } catch (Throwable ignored) { }
        int last = prefs.getInt("boot_intro_boot_count", Integer.MIN_VALUE);
        long up = android.os.SystemClock.elapsedRealtime();
        boolean newBoot = bc != -1 ? (bc != last) : (up < 180000L);
        if (!force && !(newBoot && up < 180000L)) return;
        if (bc != -1) prefs.edit().putInt("boot_intro_boot_count", bc).apply();
        rootView.post(new Runnable() {
            @Override
            public void run() {
                playBootIntro();
            }
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        aurora.resume();
        if (allAppsLoaded) {
            if (launching) {
                launching = false;
                if (mode == MODE_GRID) exitToHome(false);
            }
            updateClock();
            handler.removeCallbacks(clockTick);
            handler.postDelayed(clockTick, 10000L);
            handler.removeCallbacks(weatherTick);
            handler.postDelayed(weatherTick, WEATHER_INTERVAL_MS);
            refreshWeather(false);
            stopAutoRotateAndReschedule();
        }
    }

    @Override
    protected void onPause() {
        cancelBootIntro();
        handler.removeCallbacks(clockTick);
        handler.removeCallbacks(weatherTick);
        handler.removeCallbacks(autoRotateTick);
        autoRotateActive = false;
        if (settingsVisible) hideSettings();
        aurora.pause();
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        cancelBootIntro();
        handler.removeCallbacksAndMessages(null);
        weatherRepo.shutdown();
        if (sfx != null) sfx.release();
        super.onDestroy();
    }

    private void updateClock() {
        Calendar now = Calendar.getInstance();
        int hour = now.get(Calendar.HOUR_OF_DAY);
        String greet;
        if (hour >= 5 && hour < 12) greet = "早上好";
        else if (hour >= 12 && hour < 18) greet = "下午好";
        else greet = "晚上好";
        String[] weekdays = {"星期日", "星期一", "星期二", "星期三", "星期四", "星期五", "星期六"};
        String date = (now.get(Calendar.MONTH) + 1) + "月" + now.get(Calendar.DAY_OF_MONTH) + "日 "
                + weekdays[now.get(Calendar.DAY_OF_WEEK) - 1];
        greetingView.setText(greet + "  ·  " + date);
        timeView.setText(String.format(Locale.US, "%02d:%02d", hour, now.get(Calendar.MINUTE)));
    }
}
