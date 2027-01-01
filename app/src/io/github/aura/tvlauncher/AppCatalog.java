package io.github.aura.tvlauncher;

import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;

import java.util.LinkedHashSet;
import java.util.Set;

/** Both surfaces use the same package list. A TV entry wins over a phone entry. */
final class AppCatalog {
    private AppCatalog() {}

    static Set<String> query(PackageManager pm, String self) {
        Set<String> packages = new LinkedHashSet<>();
        collect(pm, Intent.CATEGORY_LEANBACK_LAUNCHER, packages);
        collect(pm, Intent.CATEGORY_LAUNCHER, packages);
        packages.remove(self);
        packages.remove("com.android.settings");
        packages.remove("com.dangbei.tvlauncher");
        return packages;
    }

    private static void collect(PackageManager pm, String category, Set<String> packages) {
        Intent query = new Intent(Intent.ACTION_MAIN).addCategory(category);
        for (ResolveInfo item : pm.queryIntentActivities(query, 0)) {
            if (item == null || item.activityInfo == null || !item.activityInfo.exported) continue;
            String pkg = item.activityInfo.packageName;
            if (pkg != null && !pkg.isEmpty()) packages.add(pkg);
        }
    }

    static Intent launchIntent(PackageManager pm, String pkg) {
        Intent tv = pm.getLeanbackLaunchIntentForPackage(pkg);
        return tv != null ? tv : pm.getLaunchIntentForPackage(pkg);
    }
}
