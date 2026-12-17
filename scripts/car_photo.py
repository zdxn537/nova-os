#!/usr/bin/env python3
"""Stellt den SEAL U DM-i aus dem eigenen Seitenfoto frei: nova-app/src/main/res/drawable-nodpi/car_photo.webp.

Eingabe: assets-input/seal-u-seite.jpg (1320 x 857, lokal, nicht im Repository).
Ablauf: Umriss als Polygon plus Reifen-Ellipsen (von Hand vermessen, Pflaster und Reifen
sind farblich nicht trennbar), weiche Kante, Perspektive so ausgeglichen, dass beide Räder
gleich groß stehen, Front links weich ausgeblendet (auf dem Foto angeschnitten), Farbe auf
Grau gezogen außer den Rücklichtern, Scheiben getönt. Dazu eine Bühne wie im Showroom:
Lichtkegel, beleuchteter Boden, Kontaktschatten, Spiegelung. Ergebnis als WebP mit Alpha.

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
# Fensterband (alle drei Seitenscheiben samt schwarzer Rahmen).
GLASS = [
    (298, 332), (315, 300), (360, 262), (410, 236), (460, 218), (510, 208), (560, 203),
    (700, 203), (850, 208), (940, 222), (1010, 250), (1035, 277), (1025, 285), (900, 311),
    (820, 322), (700, 330), (560, 337), (420, 342), (300, 348),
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


def tint_glass(img, size):
    """Getönte Scheiben wie im Showroom: dunkler Verlauf, Spiegelungen nur noch angedeutet,
    dazu ein weicher diagonaler Lichtstreif."""
    w, h = size
    m = Image.new("L", (w * SS, h * SS), 0)
    ImageDraw.Draw(m).polygon([(x * SS, y * SS) for x, y in GLASS], fill=255)
    m = np.asarray(m.resize((w, h), Image.LANCZOS).filter(ImageFilter.GaussianBlur(1.2))).astype(np.float32)[..., None] / 255
    a = np.asarray(img).astype(np.float32) / 255
    yy, xx = np.mgrid[0:h, 0:w].astype(np.float32)
    top, bottom = 200.0, 350.0
    t = np.clip((yy - top) / (bottom - top), 0, 1)[..., None]
    dark = np.array([0.17, 0.18, 0.20]) * (1 - t) + np.array([0.035, 0.04, 0.045]) * t
    streak = np.exp(-(((xx - 0.55 * yy) - 380) / 70.0) ** 2)[..., None] * 0.07
    glass = np.clip(dark + streak + a * 0.22, 0, 1)
    out = a * (1 - m) + glass * m
    return Image.fromarray((out * 255).astype(np.uint8))


def showroom(car, ground):
    """Bühne: Lichtkegel hinter dem Auto, beleuchteter Boden, Kontaktschatten und eine
    Spiegelung auf glänzendem Boden. Liefert ein neues RGBA-Bild."""
    w, h = car.size
    a = np.asarray(car).astype(np.float32) / 255
    bbox = car.getbbox()
    left, top, right = bbox[0], bbox[1], bbox[2]
    car_h = ground - top
    refl_h = int(car_h * 0.30)
    pad_top = int(car_h * 0.06)
    H = pad_top + car_h + refl_h
    W = right - left
    canvas = np.zeros((H, W, 4), np.float32)
    yy, xx = np.mgrid[0:H, 0:W].astype(np.float32)
    gy = pad_top + car_h  # Bodenlinie im neuen Bild
    cx = W * 0.52

    def put(rgb, alpha):
        """Über das Bisherige legen (Farbe vormultipliziert)."""
        nonlocal canvas
        alpha = alpha[..., None]
        canvas[..., :3] = canvas[..., :3] * (1 - alpha) + np.array(rgb) * alpha
        canvas[..., 3:] = canvas[..., 3:] * (1 - alpha) + alpha

    # Zu allen Rändern weich auf null, damit auf Schwarz keine Kante entsteht
    def ramp(v, size, margin):
        return np.clip(np.minimum(v, size - 1 - v) / margin, 0, 1) ** 2
    edge = ramp(xx, W, W * 0.16) * ramp(yy, H, H * 0.14)

    # Lichtkegel hinter dem Auto und beleuchteter Boden
    halo = edge * np.exp(-(((xx - cx) / (W * 0.48)) ** 2 + ((yy - gy * 0.62) / (car_h * 0.62)) ** 2))
    put((0.16, 0.165, 0.18), halo * 0.55)
    floor = edge * np.exp(-(((xx - cx) / (W * 0.55)) ** 2 + ((yy - gy) / (car_h * 0.16)) ** 2))
    put((0.20, 0.205, 0.22), floor * 0.6)
    # Kontaktschatten unter Rädern und Schweller
    shadow = np.exp(-(((xx - cx) / (W * 0.45)) ** 2 + ((yy - gy) / (car_h * 0.035)) ** 2))
    put((0.0, 0.0, 0.0), np.clip(shadow * 0.95, 0, 1))

    # Spiegelung: Auto an der Bodenlinie gespiegelt, nach unten ausgeblendet
    crop = a[top:ground, left:right]
    mirror = crop[::-1][:refl_h]
    fade = np.clip(1 - np.arange(refl_h, dtype=np.float32) / refl_h, 0, 1) ** 2 * 0.22
    ma = mirror[..., 3] * fade[:, None]
    region = canvas[gy:gy + refl_h]
    ma3 = ma[..., None]
    region[..., :3] = region[..., :3] * (1 - ma3) + mirror[..., :3] * ma3
    region[..., 3:] = region[..., 3:] * (1 - ma3) + ma3

    # Auto selbst
    body = a[top:ground, left:right]
    ba = body[..., 3:]
    seg = canvas[pad_top:gy]
    seg[..., :3] = seg[..., :3] * (1 - ba) + body[..., :3] * ba
    seg[..., 3:] = seg[..., 3:] * (1 - ba) + ba

    rgb = np.where(canvas[..., 3:] > 1e-4, canvas[..., :3] / np.maximum(canvas[..., 3:], 1e-4), 0)
    out = np.concatenate([np.clip(rgb, 0, 1), canvas[..., 3:]], axis=2)
    return Image.fromarray((out * 255).astype(np.uint8), "RGBA")


def main():
    photo = Image.open(SRC).convert("RGB")
    rgba = tint_glass(grade(photo), photo.size)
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

    # Bodenlinie: Unterkante der Reifen nach dem Perspektivausgleich
    rgba = showroom(rgba, ground=dst[1][1] + 1)
    target_w = 1100
    rgba = rgba.resize((target_w, round(rgba.height * target_w / rgba.width)), Image.LANCZOS)
    OUT.parent.mkdir(parents=True, exist_ok=True)
    rgba.save(OUT, "WEBP", quality=88, method=6)
    print(f"geschrieben: {OUT} {rgba.size} {OUT.stat().st_size // 1024} KB")


if __name__ == "__main__":
    main()
