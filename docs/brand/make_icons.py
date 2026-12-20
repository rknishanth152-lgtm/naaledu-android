"""Builds the README icon set in docs/brand/icons/ from the app's own duotone drawables.

Section tiles: 48x48 rounded tile in a semantic surface colour with the icon in its ink colour.
State glyphs:  24x24 icon only, used inline in tables.
Run from the repo root:  python docs/brand/make_icons.py
"""
import os
import re
import xml.etree.ElementTree as ET

A = "{http://schemas.android.com/apk/res/android}"
DRAWABLE = "app/src/main/res/drawable"
OUT = "docs/brand/icons"

# Semantic palette (mirrors NaaleduColors)
PAPER = ("#57534E", "#EFECE6")
GREEN = ("#166534", "#E3F5E9")
AMBER = ("#8F4700", "#FEF0C7")
RED = ("#B42318", "#FEECEB")
BLUE = ("#1849A9", "#E8F0FE")
ORANGE = ("#B53B08", "#FFF0E5")
TEAL = ("#0E7490", "#E0F2F5")
VIOLET = ("#6D28D9", "#F1EBFD")
SLATE = ("#1E293B", "#E8EAEE")
UMBER = ("#7C2D12", "#FBEDE7")

S = 'stroke="{ink}" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round" fill="none"'
F = 'fill="{ink}" fill-opacity="0.16"'

# Hand-drawn extras on the same 24dp grid, 1.9dp rounded strokes, 16% duotone fill.
CUSTOM = {
    "palette": [
        f'<path {F} d="M12 3.6a8.4 8.4 0 0 0 0 16.8c1.3 0 1.9-.8 1.9-1.7 0-1.1-.9-1.5-.9-2.5 0-1 .8-1.6 1.8-1.6h1.9a3.9 3.9 0 0 0 3.7-3.9C20.4 6.9 16.6 3.6 12 3.6Z"/>',
        f'<path {S} d="M12 3.6a8.4 8.4 0 0 0 0 16.8c1.3 0 1.9-.8 1.9-1.7 0-1.1-.9-1.5-.9-2.5 0-1 .8-1.6 1.8-1.6h1.9a3.9 3.9 0 0 0 3.7-3.9C20.4 6.9 16.6 3.6 12 3.6Z"/>',
        '<circle cx="7.9" cy="11.2" r="1.3" fill="{ink}"/><circle cx="10.4" cy="7.4" r="1.3" fill="{ink}"/><circle cx="14.8" cy="7.6" r="1.3" fill="{ink}"/>',
    ],
    "layers": [
        f'<path {F} d="M12 3.8 20.4 8.2 12 12.6 3.6 8.2Z"/>',
        f'<path {S} d="M12 3.8 20.4 8.2 12 12.6 3.6 8.2Z"/>',
        f'<path {S} d="M3.6 12.2 12 16.6l8.4-4.4"/>',
        f'<path {S} d="M3.6 16 12 20.4l8.4-4.4"/>',
    ],
    "install": [
        f'<rect {F} x="6.2" y="2.8" width="11.6" height="18.4" rx="2.6"/>',
        f'<rect {S} x="6.2" y="2.8" width="11.6" height="18.4" rx="2.6"/>',
        f'<path {S} d="M12 7.4v6.4M9.4 11.4 12 14l2.6-2.6M10.4 18.1h3.2"/>',
    ],
    "shield": [
        f'<path {F} d="M12 3.2 19 6v5.4c0 4.4-3 7.8-7 9.4-4-1.6-7-5-7-9.4V6Z"/>',
        f'<path {S} d="M12 3.2 19 6v5.4c0 4.4-3 7.8-7 9.4-4-1.6-7-5-7-9.4V6Z"/>',
        f'<path {S} d="m8.9 12 2.2 2.2 4-4.1"/>',
    ],
    "target": [
        f'<circle {F} cx="12" cy="12" r="8.4"/>',
        f'<circle {S} cx="12" cy="12" r="8.4"/>',
        f'<circle {S} cx="12" cy="12" r="4.4"/>',
        '<circle cx="12" cy="12" r="1.5" fill="{ink}"/>',
    ],
    "leaf": [
        f'<path {F} d="M5.2 18.8C4.4 11 9 5.2 19.2 4.8c.4 9.8-5.2 14.6-14 14Z"/>',
        f'<path {S} d="M5.2 18.8C4.4 11 9 5.2 19.2 4.8c.4 9.8-5.2 14.6-14 14Z"/>',
        f'<path {S} d="M5.2 18.8C8.6 14.4 11.6 11.6 15.4 8.8"/>',
    ],
}

SECTION_TILES = {
    "why": ("ic_farm_badge", GREEN),
    "screenshots": ("ic_photo_library", BLUE),
    "rhythm": ("ic_calendar", AMBER),
    "features": ("ic_present_check", GREEN),
    "attendance": ("ic_attendance_stamp", GREEN),
    "money": ("ic_money_rupee", AMBER),
    "weekly-pay": ("ic_weekly_pay", BLUE),
    "register": ("ic_notebook_register", PAPER),
    "workers": ("ic_workers_group", TEAL),
    "offline": ("ic_sync_ok", GREEN),
    "design": ("palette", VIOLET),
    "money-rules": ("ic_advance_cash", BLUE),
    "architecture": ("layers", SLATE),
    "stack": ("ic_settings", PAPER),
    "build": ("install", GREEN),
    "quality": ("shield", GREEN),
    "scope": ("target", UMBER),
    "credits": ("leaf", GREEN),
}

STATES = {
    "present": ("ic_present_check", GREEN),
    "half": ("ic_half_day_pie", AMBER),
    "cut": ("ic_cut_minus", RED),
    "advance": ("ic_advance_cash", BLUE),
    "conflict": ("ic_conflict_alert", ORANGE),
    "absent": ("ic_absent_circle", PAPER),
}


def drawable_body(name: str) -> str:
    root = ET.parse(os.path.join(DRAWABLE, name + ".xml")).getroot()
    parts = []
    for p in root.iter("path"):
        g = lambda k, d=None: p.get(A + k, d)
        attrs = [f'd="{g("pathData")}"']
        fill = g("fillColor", "#00000000")
        attrs.append('fill="none"' if fill in ("#00000000", "@android:color/transparent") else 'fill="{ink}"')
        if g("fillAlpha"):
            attrs.append(f'fill-opacity="{g("fillAlpha")}"')
        if g("fillType") == "evenOdd":
            attrs.append('fill-rule="evenodd"')
        if g("strokeColor"):
            attrs.append('stroke="{ink}"')
            attrs.append(f'stroke-width="{g("strokeWidth", "1")}"')
            if g("strokeAlpha"):
                attrs.append(f'stroke-opacity="{g("strokeAlpha")}"')
            if g("strokeLineCap"):
                attrs.append(f'stroke-linecap="{g("strokeLineCap")}"')
            if g("strokeLineJoin"):
                attrs.append(f'stroke-linejoin="{g("strokeLineJoin")}"')
        parts.append("<path " + " ".join(attrs) + "/>")
    vw = root.get(A + "viewportWidth")
    scale = 24 / float(vw)
    body = "".join(parts)
    return body if scale == 1 else f'<g transform="scale({scale:g})">{body}</g>'


def body_for(src: str) -> str:
    return "".join(CUSTOM[src]) if src in CUSTOM else drawable_body(src)


def main() -> None:
    os.makedirs(OUT, exist_ok=True)
    for name, (src, (ink, surface)) in SECTION_TILES.items():
        body = body_for(src).replace("{ink}", ink)
        svg = (
            '<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 48 48" width="48" height="48">'
            f'<rect x="1" y="1" width="46" height="46" rx="13" fill="{surface}" stroke="{ink}" stroke-opacity="0.18"/>'
            f'<g transform="translate(9 9) scale(1.25)">{body}</g></svg>\n'
        )
        open(os.path.join(OUT, f"{name}.svg"), "w", encoding="utf-8").write(svg)
    for name, (src, (ink, _)) in STATES.items():
        body = body_for(src).replace("{ink}", ink)
        svg = f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 24 24" width="24" height="24">{body}</svg>\n'
        open(os.path.join(OUT, f"state-{name}.svg"), "w", encoding="utf-8").write(svg)
    print("icons:", len(os.listdir(OUT)))


if __name__ == "__main__":
    main()
