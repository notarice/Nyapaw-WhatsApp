"""Prepare the Nyapaw WhatsApp launcher icon and About artwork.

The supplied Nyapaw icon is already a transparent-corner app icon with a pink
background and white handset. It is used without redrawing or cropping; this
script only resizes it for launcher densities, the adaptive foreground and the
About screen. The NotArice/Spica artwork is copied byte-for-byte.
"""

from __future__ import annotations

from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parents[1]
SOURCE_ICON = ROOT / "design" / "assets" / "source" / "nyapaw_icon.png"
SOURCE_ART = ROOT / "design" / "assets" / "source" / "notarice_spica.png"
RES = ROOT / "app" / "src" / "main" / "res"
DESIGN = ROOT / "design" / "assets"

# Median pink sampled from the supplied icon; the adaptive background is set
# to this color in res/values/colors.xml so the masked icon fills seamlessly.
LAUNCHER_BACKGROUND = (242, 44, 124)  # #F22C7C

# Adaptive icons show the central 72dp of a 108dp canvas. The handset reaches
# near the icon's edges, so drawing the supplied square at 2/3 of the canvas
# keeps the white artwork inside the 66dp safe zone.
ADAPTIVE_ICON_FRACTION = 2 / 3


def resize_square(image: Image.Image, size: int) -> Image.Image:
    canvas = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    scaled = image.copy()
    scaled.thumbnail((size, size), Image.Resampling.LANCZOS)
    canvas.alpha_composite(
        scaled, ((size - scaled.width) // 2, (size - scaled.height) // 2)
    )
    return canvas


def write_density_set(prefix: str, sizes: dict[str, int], source: Image.Image) -> None:
    for density, size in sizes.items():
        folder = RES / f"mipmap-{density}"
        folder.mkdir(parents=True, exist_ok=True)
        resize_square(source, size).save(folder / f"{prefix}.png", optimize=True)


def main() -> None:
    icon = Image.open(SOURCE_ICON).convert("RGBA")

    DESIGN.mkdir(parents=True, exist_ok=True)
    icon.save(DESIGN / "icon_transparent.png", optimize=True)

    about_icon = resize_square(icon, 512)
    drawable = RES / "drawable-nodpi"
    drawable.mkdir(parents=True, exist_ok=True)
    about_icon.save(drawable / "ic_whatsapp_cleaner.png", optimize=True)

    # Legacy launcher icons, used by launchers that do not support adaptive
    # icons. Every Android version this app supports does support them, but
    # supplying the legacy set keeps resource resolution predictable.
    legacy_sizes = {
        "mdpi": 48,
        "hdpi": 72,
        "xhdpi": 96,
        "xxhdpi": 144,
        "xxxhdpi": 192,
    }
    write_density_set("ic_launcher", legacy_sizes, icon)
    write_density_set("ic_launcher_round", legacy_sizes, icon)

    # Adaptive foreground: the supplied icon, scaled into the safe zone above
    # the matching pink background.
    foreground_sizes = {
        "mdpi": 108,
        "hdpi": 162,
        "xhdpi": 216,
        "xxhdpi": 324,
        "xxxhdpi": 432,
    }
    for density, canvas_size in foreground_sizes.items():
        folder = RES / f"mipmap-{density}"
        folder.mkdir(parents=True, exist_ok=True)
        art_size = round(canvas_size * ADAPTIVE_ICON_FRACTION)
        foreground = Image.new("RGBA", (canvas_size, canvas_size), (0, 0, 0, 0))
        art = resize_square(icon, art_size)
        foreground.alpha_composite(
            art,
            ((canvas_size - art_size) // 2, (canvas_size - art_size) // 2),
        )
        foreground.save(folder / "ic_launcher_foreground.png", optimize=True)

    # Adaptive icon XML, identical for standard and round masks.
    adaptive = """<?xml version="1.0" encoding="utf-8"?>
<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">
    <background android:drawable="@color/ic_launcher_background" />
    <foreground android:drawable="@mipmap/ic_launcher_foreground" />
</adaptive-icon>
"""
    anydpi = RES / "mipmap-anydpi-v26"
    anydpi.mkdir(parents=True, exist_ok=True)
    (anydpi / "ic_launcher.xml").write_text(adaptive, encoding="utf-8")
    (anydpi / "ic_launcher_round.xml").write_text(adaptive, encoding="utf-8")

    # The character artwork is deliberately copied without any image editing.
    drawable.mkdir(parents=True, exist_ok=True)
    (drawable / "notarice_spica.png").write_bytes(SOURCE_ART.read_bytes())

    print(
        f"Prepared Nyapaw icons from {icon.size[0]}x{icon.size[1]} "
        f"(background #{LAUNCHER_BACKGROUND[0]:02X}{LAUNCHER_BACKGROUND[1]:02X}"
        f"{LAUNCHER_BACKGROUND[2]:02X}); artwork unchanged"
    )


if __name__ == "__main__":
    main()
