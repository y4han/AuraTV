"""Keep the lightweight picker out of the full preview path, even in shallow clones."""
from pathlib import Path

root = Path("app/src/io/github/aura/tvlauncher")
entry = (root / "AppEntry.java").read_text(encoding="utf-8")
main = (root / "MainActivity.java").read_text(encoding="utf-8")
picker = main[main.index("    private void showDockPicker()"):main.index("    private void weatherCallback")]
picker += (root/"DockPicker.java").read_text()
resolve = entry[entry.index("    static Launchable resolve"):entry.index("    static AppEntry load")]
for token in ("AppEntry.load(", "loadBanner(", "IconArt.", "BrandPalette.", "brandRes("):
    assert token not in picker + resolve, token
assert "AppCatalog.launchIntent(pm, pkg)" in resolve
assert "new LinkedHashMap<>()" in picker
assert "out.put(d.pkg, app.name)" in picker and "out.put(pkg, app.name)" in picker
print("PASS picker and resolver avoid loading full previews")
