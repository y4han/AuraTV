package io.github.aura.tvlauncher;

import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.graphics.drawable.Drawable;
import android.util.Log;

final class AppEntry {
    private static final String TAG = "AuraTV";

    final String pkg;
    final String name;
    final String category;
    final String description;
    final Intent launchIntent;
    final Drawable iconDrawable;
    final Drawable banner;
    final Drawable brandHero;     // bundled 1280x720 official-style brand card (nullable)
    final float bannerAspect;
    final int mainColor;
    final int accentColor;
    final String colorSource;
    final int iconIntrinsicW;
    final int iconIntrinsicH;
    final boolean virtualAll;
    IconArt iconArt;

    private AppEntry(String pkg, String name, String category, String description,
                     Intent launchIntent, Drawable iconDrawable, Drawable banner, Drawable brandHero,
                     float bannerAspect, int mainColor, int accentColor, String colorSource,
                     int iconIntrinsicW, int iconIntrinsicH, boolean virtualAll) {
        this.pkg = pkg;
        this.name = name;
        this.category = category == null ? "" : category;
        this.description = description == null ? "" : description;
        this.launchIntent = launchIntent;
        this.iconDrawable = iconDrawable;
        this.banner = banner;
        this.brandHero = brandHero;
        this.bannerAspect = bannerAspect;
        this.mainColor = mainColor;
        this.accentColor = accentColor;
        this.colorSource = colorSource;
        this.iconIntrinsicW = iconIntrinsicW;
        this.iconIntrinsicH = iconIntrinsicH;
        this.virtualAll = virtualAll;
    }

    /** Same eligibility and labels for the Dock picker and the full entry. */
    static final class Launchable {
        final String name;
        final Intent launch;
        final ApplicationInfo info;
        final Drawable icon;

        Launchable(String name, Intent launch, ApplicationInfo info, Drawable icon) {
            this.name = name;
            this.launch = launch;
            this.info = info;
            this.icon = icon;
        }
    }

    static Launchable resolve(PackageManager pm, String pkg, String displayName) {
        Intent launch;
        ApplicationInfo ai;
        Drawable icon;
        try {
            launch = AppCatalog.launchIntent(pm, pkg);
            if (launch == null) return null;
            ai = pm.getApplicationInfo(pkg, 0);
            icon = ai.loadIcon(pm);
            if (icon == null) return null;
        } catch (Throwable t) {
            Log.w(TAG, "app unavailable: " + t.getClass().getSimpleName());
            return null;
        }

        if (displayName == null || displayName.trim().length() == 0) {
            CharSequence label = null;
            try {
                label = ai.loadLabel(pm);
            } catch (Throwable ignored) { }
            displayName = label == null ? pkg : label.toString().trim();
            if (displayName.length() == 0) displayName = pkg;
        }

        return new Launchable(displayName, launch, ai, icon);
    }

    /**
     * Loads any launchable package. When displayName is null or empty the app's own
     * label is used, which keeps the launcher generic for apps that have no curated
     * entry (Netflix, YouTube, Plex, a local IPTV client, ...).
     */
    static AppEntry load(Context ctx, PackageManager pm, String pkg, String displayName,
                         String category, String description, int presetMain, int presetAccent,
                         IconArt existingArt) {
        Launchable app = resolve(pm, pkg, displayName);
        if (app == null) return null;
        displayName = app.name;
        Intent launch = app.launch;
        ApplicationInfo ai = app.info;
        Drawable icon = app.icon;
        Drawable banner = null;
        float aspect = 0f;
        try {
            Drawable b = ai.loadBanner(pm);
            if (b != null) {
                int bw = b.getIntrinsicWidth();
                int bh = b.getIntrinsicHeight();
                if (bw >= 160 && bh >= 80) {
                    float ar = (float) bw / (float) bh;
                    if (ar >= 1.35f && ar <= 3.2f) {
                        banner = b;
                        aspect = ar;
                    }
                }
            }
        } catch (Throwable ignored) {
            banner = null;
        }

        int iw = icon.getIntrinsicWidth();
        int ih = icon.getIntrinsicHeight();
        BrandPalette.Resolved c = BrandPalette.resolve(presetMain, presetAccent, icon);
        Drawable hero = null;
        int brandRes = brandRes(pkg);
        if (brandRes != 0) {
            try {
                hero = ctx.getResources().getDrawable(brandRes, ctx.getTheme());
            } catch (Throwable ignored) {
                hero = null;
            }
        }
        // No bundled artwork and no leanback banner: synthesise a 16:9 card from the
        // app's own icon + extracted palette so every app gets the same hero treatment.
        if (hero == null && banner == null) {
            try {
                hero = IconArt.makeAutoHero(ctx, icon, c.main, c.accent);
            } catch (Throwable ignored) {
                hero = null;
            }
        }
        AppEntry e = new AppEntry(pkg, displayName, category, description, launch, icon, banner, hero,
                aspect, c.main, c.accent, c.source, iw, ih, false);
        try {
            e.iconArt = existingArt != null ? existingArt : IconArt.create(ctx, icon);
        } catch (Throwable t) {
            Log.w(TAG, "icon art failed: " + t.getClass().getSimpleName());
        }
        return e;
    }

    static AppEntry virtualAllApps(Context ctx, Drawable icon) {
        AppEntry e = new AppEntry("__all_apps__", "全部应用", "应用 · 全部",
                "浏览全部应用与最近使用记录。", null, icon, null, null, 0f,
                BrandPalette.FALLBACK_MAIN, BrandPalette.FALLBACK_ACCENT, "fallback",
                icon.getIntrinsicWidth(), icon.getIntrinsicHeight(), true);
        e.iconArt = IconArt.create(ctx, icon);
        return e;
    }

    private static int brandRes(String pkg) {
        if (pkg == null) return 0;
        switch (pkg) {
            case "com.hunantv.license": return R.drawable.brand_mango;
            case "com.hisensecpa.tv": return R.drawable.brand_iqiyi;
            case "com.cibn.tv": return R.drawable.brand_youku;
            case "com.ktcp.video": return R.drawable.brand_tencent;
            case "com.newtv.cboxtv": return R.drawable.brand_ysp;
            case "com.xiaodianshi.tv.yst": return R.drawable.brand_bilibili;
            case "com.huya.nftv": return R.drawable.brand_huya;
            case "rocks.aston.hongguotv": return R.drawable.brand_hongguo;
            default: return 0;
        }
    }
}
