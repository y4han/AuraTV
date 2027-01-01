package io.github.aura.tvlauncher;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.view.View;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Keep the visible strip, current grid page and recents. Never prepare a preview here. */
final class TileLoader {
    private final Context context;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final View dock, grid;
    private List<AppTile> visible = new ArrayList<>();
    private volatile int generation;
    private boolean paused;

    TileLoader(Context context, View dock, View grid) {
        this.context = context.getApplicationContext();
        this.dock = dock;
        this.grid = grid;
    }

    void show(List<AppTile> tiles) {
        if (!paused && visible.equals(tiles)) return;
        paused = false;
        final int id = ++generation;
        for (AppTile tile : visible) {
            if (!tile.virtualAll && !tiles.contains(tile)) tile.iconArt = null;
        }
        visible = new ArrayList<>(tiles);
        final List<AppTile> missing = new ArrayList<>();
        for (AppTile tile : tiles) {
            if (!tile.virtualAll && tile.iconArt == null && !missing.contains(tile)) missing.add(tile);
        }
        if (missing.isEmpty()) return;
        worker.execute(new Runnable() {
            @Override
            public void run() {
                for (final AppTile tile : missing) {
                    if (id != generation) return;
                    AppEntry.Launchable app = AppEntry.resolve(
                            context.getPackageManager(), tile.pkg, tile.presetName);
                    if (id != generation) return;
                    if (app == null) continue;
                    final String name = app.name;
                    final IconArt art;
                    try {
                        art = IconArt.create(context, app.icon);
                    } catch (RuntimeException ignored) {
                        continue;
                    }
                    if (id != generation) return;
                    main.post(new Runnable() {
                        @Override
                        public void run() {
                            if (id != generation || tile.iconArt != null) return;
                            tile.iconArt = art;
                            tile.name = name;
                            dock.invalidate();
                            grid.invalidate();
                        }
                    });
                }
            }
        });
    }

    void pause() {
        paused = true;
        generation++;
        main.removeCallbacksAndMessages(null);
    }

    void trimHidden() {
        pause();
        for (AppTile tile : visible) {
            if (!tile.virtualAll) tile.iconArt = null;
        }
        visible.clear();
    }

    void shutdown() {
        trimHidden();
        worker.shutdownNow();
    }
}
