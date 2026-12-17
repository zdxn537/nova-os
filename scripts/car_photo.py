#!/usr/bin/env python3
"""Stellt den SEAL U DM-i aus dem eigenen Seitenfoto frei: nova-app/src/main/res/drawable-nodpi/car_photo.webp.

Eingabe: assets-input/seal-u-seite.jpg (1320 x 857, lokal, nicht im Repository).
Ablauf: Umriss als Polygon plus Reifen-Ellipsen (von Hand vermessen, Pflaster und Reifen
sind farblich nicht trennbar), weiche Kante, Perspektive so ausgeglichen, dass beide Räder
gleich groß stehen, Front links weich ausgeblendet (auf dem Foto angeschnitten), Farbe auf
Grau gezogen außer den Rücklichtern. Ergebnis als WebP mit Alpha.

Aufruf: python scripts/car_photo.py
"""
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw, ImageFilter

ROOT = Path(__file__).resolve().parent.parent
SRC = ROOT / "assets-input/seal-u-seite.jpg"
OUT = ROOT / "nova-app/src/main/res/drawable-nodpi/car_photo.webp"
SS = 4  # Überabtastung der Maske für glatte Kanten

# Umriss im Foto (x, y), im Uhrzeigersinn ab Front oben links.
BODY = [
    (0, 382), (50, 358), (100, 348), (150, 343), (200, 340), (220, 336),
    (222, 322), (240, 306), (262, 298), (285, 297), (300, 288), (310, 276),
    (360, 246), (410, 220), (460, 203), (510, 193), (540, 186), (550, 180),
    (700, 178), (850, 177), (950, 179), (975, 178), (985, 170), (1000, 162),
    (1008, 165), (1012, 184), (1030, 190), (1090, 196), (1145, 201), (1157, 206),
    (1152, 213), (1140, 216), (1130, 224), (1165, 252), (1205, 286), (1255, 316),
    (1285, 332), (1300, 342), (1305, 362), (1305, 380), (1302, 425), (1302, 455),
    (1305, 500), (1306, 550), (1305, 600), (1298, 630), (1290, 650), (1270, 665),
    (1240, 680), (1180, 686), (1112, 686), (1090, 684), (960, 600), (822, 668),
    (780, 667), (650, 655), (500, 641), (300, 622), (210, 615), (197, 600),
    (111, 560), (25, 590), (0, 592),
]
# Reifen als Ellipsen: Mitte x, Mitte y, Radius x, Radius y.
TIRES = [(111, 575, 86, 102), (950, 655, 128, 135)]


def mask(size):
    w, h = size
    m = Image.new("L", (w * SS, h * SS), 0)
    d = ImageDraw.Draw(m)
    d.polygon([(x * SS, y * SS) for x, y in BODY], fill=255)
    for cx, cy, rx, ry in TIRES:
        d.ellipse([(cx - rx) * SS, (cy - ry) * SS, (cx + rx) * SS, (cy + ry) * SS], fill=255)
    m = m.resize((w, h), Image.LANCZOS)
    # Eine Spur nach innen und weich: kein heller Saum aus dem Hintergrund.
    return m.filter(ImageFilter.MinFilter(3)).filter(ImageFilter.GaussianBlur(0.8))


def perspective_coeffs(src_pts, dst_pts):
    """Koeffizienten für Image.transform(PERSPECTIVE): bilden Ziel- auf Quellpunkte ab."""
    a, b = [], []
    for (xs, ys), (xd, yd) in zip(src_pts, dst_pts):
        a.append([xd, yd, 1, 0, 0, 0, -xs * xd, -xs * yd])
        a.append([0, 0, 0, xd, yd, 1, -ys * xd, -ys * yd])
        b += [xs, ys]
    return np.linalg.solve(np.array(a, float), np.array(b, float)).tolist()


def grade(rgb):
    """Grau-metallic wie das Auto, Rücklichter behalten ihr Rot; etwas mehr Kontrast."""
    a = np.asarray(rgb).astype(np.float32) / 255
    r, g, bl = a[..., 0], a[..., 1], a[..., 2]
    luma = 0.2126 * r + 0.7152 * g + 0.0722 * bl
    redness = np.clip((r - np.maximum(g, bl) - 0.12) * 4, 0, 1)
    redness[:, :1000] = 0  # Rot nur an den Rücklichtern, nicht in Spiegelungen der Ziegelwand
    redness = redness[..., None]
    grey = np.repeat(luma[..., None], 3, axis=2) * np.array([0.98, 1.0, 1.03])
    out = grey * (1 - redness) + a * redness
    out = np.clip((out - 0.5) * 1.12 + 0.5, 0, 1) ** 1.05
    return Image.fromarray((out * 255).astype(np.uint8))


def main():
    photo = Image.open(SRC).convert("RGB")
    rgba = grade(photo)
    rgba.putalpha(mask(photo.size))

    # Perspektive: Vorder- und Hinterreifen auf gleiche Höhe und Größe bringen.
    src = [(111, 473), (111, 677), (950, 520), (950, 790)]
    dst = [(150, 520), (150, 790), (950, 520), (950, 790)]
    w, h = 1330, 880
    rgba = rgba.transform((w, h), Image.PERSPECTIVE, perspective_coeffs(src, dst), Image.BICUBIC)

    # Front ist im Foto angeschnitten: links weich ausblenden.
    alpha = np.asarray(rgba.getchannel("A")).astype(np.float32)
    cols = np.where(alpha.max(axis=0) > 8)[0]
    left = cols.min()
    ramp = np.clip((np.arange(w) - left) / 90.0, 0, 1) ** 1.6
    rgba.putalpha(Image.fromarray((alpha * ramp[None, :]).astype(np.uint8)))

    rgba = rgba.crop(rgba.getbbox())
    target_w = 1100
    rgba = rgba.resize((target_w, round(rgba.height * target_w / rgba.width)), Image.LANCZOS)
    OUT.parent.mkdir(parents=True, exist_ok=True)
    rgba.save(OUT, "WEBP", quality=88, method=6)
    print(f"geschrieben: {OUT} {rgba.size} {OUT.stat().st_size // 1024} KB")


if __name__ == "__main__":
    main()
