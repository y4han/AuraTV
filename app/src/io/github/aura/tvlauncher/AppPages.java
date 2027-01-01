package io.github.aura.tvlauncher;

/** Grid indices are global. Only the view uses page-local coordinates. */
final class AppPages {
    static final int COLS = 4;
    static final int ROWS = 3;
    static final int SIZE = COLS * ROWS;

    private AppPages() {}

    static int start(int index) {
        return index / SIZE * SIZE;
    }

    static int move(int index, int count, int dx, int dy) {
        if (count == 0) return -1;
        int row = index / COLS + dy;
        if (row < 0 || row > (count - 1) / COLS) return index;
        int col = Math.max(0, Math.min(COLS - 1, index % COLS + dx));
        return Math.min(count - 1, row * COLS + col);
    }

    static int turn(int index, int count, int direction) {
        if (count == 0) return -1;
        int page = start(index) + direction * SIZE;
        if (page < 0 || page >= count) return index;
        return Math.min(count - 1, page + index % SIZE);
    }

    static int dockStart(int selected, int count, int slots) {
        return Math.max(0, Math.min(selected - slots / 2, count - slots));
    }
}
