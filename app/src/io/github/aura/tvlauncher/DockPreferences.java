package io.github.aura.tvlauncher;

import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Keep legacy membership readable by older builds, and store order separately. */
final class DockPreferences {
    private static final String MEMBERS = "dock_pkgs";
    private static final String ORDER = "dock_order_v1";

    private DockPreferences() {}

    static List<String> read(SharedPreferences prefs, List<String> defaults) {
        Set<String> members = prefs.getStringSet(MEMBERS, null);
        if (members == null) return defaults;
        String stored = prefs.getString(ORDER, null);
        List<String> ordered = new ArrayList<>();
        Set<String> remaining = new HashSet<>(members);
        if (stored != null && !stored.isEmpty()) {
            for (String pkg : stored.split(",")) {
                if (remaining.remove(pkg)) ordered.add(pkg);
            }
        }
        // Old versions only saved a set. Freeze its current iteration order once.
        for (String pkg : members) {
            if (remaining.contains(pkg) && pkg != null && !pkg.isEmpty()) ordered.add(pkg);
        }
        String encoded = String.join(",", ordered);
        if (!encoded.equals(stored)) prefs.edit().putString(ORDER, encoded).apply();
        return ordered;
    }

    static void save(SharedPreferences prefs, Iterable<String> rows, Set<String> checked) {
        List<String> ordered = new ArrayList<>();
        for (String pkg : rows) {
            if (checked.contains(pkg)) ordered.add(pkg);
        }
        prefs.edit().putStringSet(MEMBERS, new HashSet<>(ordered))
                .putString(ORDER, String.join(",", ordered)).apply();
    }

    static void reset(SharedPreferences prefs) {
        prefs.edit().remove(MEMBERS).remove(ORDER).apply();
    }
}
