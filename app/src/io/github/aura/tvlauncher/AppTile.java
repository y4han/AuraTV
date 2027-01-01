package io.github.aura.tvlauncher;

/** The full catalog only keeps identity and text. Off-screen icons can be discarded. */
final class AppTile {
    final String pkg, presetName;
    final boolean virtualAll;
    String name;
    IconArt iconArt;

    AppTile(String pkg, String name, boolean virtualAll) {
        this.pkg = pkg;
        this.presetName = name;
        this.name = name == null ? pkg : name;
        this.virtualAll = virtualAll;
    }
}
