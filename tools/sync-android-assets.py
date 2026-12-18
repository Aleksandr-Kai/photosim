#!/usr/bin/env python3
"""Copy the web app into the Android project's assets.

The Android build must not depend on the network, so the Google Fonts
<link> tags are swapped for the bundled fonts in assets/fonts/.

    python3 tools/sync-android-assets.py
"""
import re, shutil
from pathlib import Path

root = Path(__file__).resolve().parent.parent
assets = root / "app/src/main/assets"

html = (root / "index.html").read_text(encoding="utf-8")
html = re.sub(r'<link rel="preconnect" href="https://fonts\.googleapis\.com"[^>]*>\s*', "", html)
html = re.sub(
    r'<link\s+rel="stylesheet"\s+href="https://fonts\.googleapis\.com/[^"]*"\s*/>',
    '<link rel="stylesheet" href="fonts/fonts.css" />',
    html,
)
assert "googleapis" not in html, "external font link left in Android index.html"
# the "Camera view" experiment is web-only for now: no button in the app
# (script.js copes with the missing button)
html, n_view = re.subn(r'\s*<div class="view-wrap">.*?</div>', "", html, count=1, flags=re.S)
assert n_view == 1, "camera-view button block not found in index.html"
(assets / "index.html").write_text(html, encoding="utf-8")

# On the web the fullscreen HUD is limited to touch-first devices, detected
# through pointer media queries. Inside the app that guess is pointless (it
# is always a WebView on a phone) and wrong on devices whose touchscreen
# also reports a stylus, so there the HUD applies whenever it is landscape.
TOUCH_MQ = [
    ("(orientation:landscape) and (hover:none) and (pointer:coarse)", "(orientation:landscape)"),
    ("(orientation: landscape) and (hover: none) and (pointer: coarse)", "(orientation: landscape)"),
]
for name in ("styles.css", "script.js"):
    text = (root / name).read_text(encoding="utf-8")
    for old, new in TOUCH_MQ:
        text = text.replace(old, new)
    assert "pointer:coarse" not in text and "pointer: coarse" not in text, name
    (assets / name).write_text(text, encoding="utf-8")
for img in ("camera.png", "person.png", "tree.png", "rose.png", "dog.png"):
    shutil.copyfile(root / "img" / img, assets / "img" / img)
for img in ("bg-park.jpg", "bg-street.jpg"):
    shutil.copyfile(root / "img" / img, assets / "img" / img)
    (root / "docs" / "img").mkdir(exist_ok=True)
    shutil.copyfile(root / "img" / img, root / "docs" / "img" / img)
# the GitHub Pages copy of the calculator shares the same script and styles
for name in ("styles.css", "script.js"):
    shutil.copyfile(root / name, root / "docs" / name)
print("android assets + docs copies synced")
