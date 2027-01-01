"""Zeichnet die Bilder der Handschriften-Ansicht (Pergament, gefalteter Brief, Initiale; das Siegel rechnet Wax.java) und die Schrift-Dateien.
Aufruf im Ordner schreibstube: python tools/bilder.py   (braucht Pillow und numpy)"""
import json, os, sys
import numpy as np
from PIL import Image, ImageDraw, ImageFilter, ImageFont

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "src/main/resources/assets/schreibstube")
GUI = os.path.join(ROOT, "textures/gui")


def noise(rng, w, h, cell):
    small = rng.random((h // cell + 3, w // cell + 3)).astype(np.float32)
    im = Image.fromarray((small * 255).astype(np.uint8)).resize(((w // cell + 3) * cell, (h // cell + 3) * cell), Image.BICUBIC)
    return np.asarray(im, np.float32)[:h, :w] / 255 - .5


def fractal(rng, w, h, cells):
    return sum(noise(rng, w, h, c) * a for c, a in cells)


def save(a, name, colors=96):
    a = np.clip(a, 0, 255).astype(np.uint8)
    im = Image.fromarray(a, "RGBA")
    if colors:  # weniger Farben = kleinere Datei, feines Streuen verhindert sichtbare Stufen
        rgb = im.convert("RGB").quantize(colors, method=Image.Quantize.MEDIANCUT, dither=Image.Dither.FLOYDSTEINBERG).convert("RGB")
        rgb.putalpha(im.getchannel("A"))
        im = rgb
    im.save(os.path.join(GUI, name + ".png"), optimize=True)
    with open(os.path.join(GUI, name + ".png.mcmeta"), "w") as f:
        f.write('{"texture":{"blur":true,"clamp":true}}\n')


def paper(rng, w, h, rough=5.0):
    """Farbe und Form eines Pergaments."""
    yy, xx = np.mgrid[0:h, 0:w].astype(np.float32)
    edge = np.minimum(np.minimum(xx, w - 1 - xx), np.minimum(yy, h - 1 - yy))
    wob = 3 + rough * (fractal(rng, w, h, [(48, 1.0), (14, .7), (5, .35)]) + .35)
    d = edge - wob
    alpha = np.clip(d + .5, 0, 1)
    tone = fractal(rng, w, h, [(120, 16), (40, 9), (9, 5), (2, 4)])
    fibre = np.repeat(noise(rng, w // 6 + 1, h, 2), 6, axis=1)[:, :w] * 4
    base = np.array([238, 222, 184], np.float32)
    rgb = base + (tone + fibre)[..., None] * np.array([1, 1.05, 1.25])
    dark = np.exp(-np.clip(d, 0, None) / 13) * 46 + np.exp(-np.clip(d, 0, None) / 2.2) * 50
    rgb -= dark[..., None] * np.array([.75, 1, 1.25])
    return rgb, alpha


def stain(rng, rgb, cx, cy, r, strength, ring):
    h, w, _ = rgb.shape
    yy, xx = np.mgrid[0:h, 0:w].astype(np.float32)
    d = np.hypot(xx - cx, yy - cy) + fractal(rng, w, h, [(24, 9), (8, 4)])
    a = np.clip((r - d) / 5, 0, 1) * strength + np.exp(-((d - r) / 2.2) ** 2) * ring
    rgb -= a[..., None] * np.array([26, 36, 46])


def crease(rgb, pos, horizontal):
    h, w, _ = rgb.shape
    n = np.arange(h if horizontal else w, dtype=np.float32) - pos
    prof = -np.exp(-(n / 1.1) ** 2) * 20 + np.exp(-((n - 2.6) / 1.8) ** 2) * 11 - np.exp(-np.abs(n) / 14) * 5
    rgb += prof[:, None, None] if horizontal else prof[None, :, None]


def sheets():
    w, h = 384, 496
    for i in range(3):
        rng = np.random.default_rng(1300 + i)
        rgb, al = paper(rng, w, h)
        crease(rgb, h / 3 + i, True)
        crease(rgb, 2 * h / 3 - i, True)
        if i != 1:
            crease(rgb, w / 2 + 3 * i, False)
        spots = [[(300, 420, 30, .25, .5)], [(70, 455, 22, .2, .45), (340, 60, 14, .3, .2)], [(50, 250, 18, .18, .35)]][i]
        for s in spots:
            stain(rng, rgb, *s)
        for _ in range(7):  # Tintenspritzer am Rand
            x, y = rng.integers(14, w - 14), rng.choice([rng.integers(10, 26), rng.integers(h - 30, h - 12)])
            rr = rng.uniform(.6, 1.9)
            yy, xx = np.mgrid[0:h, 0:w]
            m = np.clip(rr + .6 - np.hypot(xx - x, yy - y), 0, 1)[..., None] * .75
            rgb[:] = rgb * (1 - m) + np.array([58, 38, 24]) * m
        save(np.dstack([rgb, al * 255]), f"pergament_{i}", 128)


def fold(*layers):
    """Oberkante ist ein Falz: gerade statt ausgefranst."""
    for a in layers:
        a[:14] = a[14:28][::-1]


def envelope():
    w, h = 480, 312
    rng = np.random.default_rng(77)
    rgb, al = paper(rng, w, h, 3)
    yy, xx = np.mgrid[0:h, 0:w].astype(np.float32)
    warm = np.array([.8, 1, 1.15])
    side = 1 - np.abs(xx - w / 2) / (w / 2)
    d = h * .60 * side ** .9 - yy  # Klappe: läuft zur Mitte spitz zu, liegt auf einem eigenen Bild
    front, frontal = paper(np.random.default_rng(78), w, h, 3)
    fold(rgb, al, front, frontal)
    frontal[:14] = al[:14]
    front += 4 - (np.exp(-(d / 1.6) ** 2) * 26 - np.exp(-((d - 4) / 2.2) ** 2) * 9)[..., None] * warm
    cover = np.clip(d + .5, 0, 1) * frontal
    shade = np.where(d < .5, np.exp(np.minimum(d, 0) / 7) * .42, 1) * al
    total = np.maximum(cover, shade)
    mixed = front * cover[..., None] + np.array([58, 36, 16]) * (1 - cover[..., None])
    save(np.dstack([mixed, total * 255])[:200], "klappe", 160)
    inside, _ = paper(np.random.default_rng(79), w, h, 3)
    fold(inside)
    inside -= (14 + np.exp(-(d / 2) ** 2) * 30 + np.exp(-yy / 10) * 26)[..., None] * warm
    save(np.dstack([inside, cover * 255])[:200][::-1], "klappe_innen", 128)  # steht aufgeklappt nach oben
    # Umschlag ohne Klappe: vorn die Tasche, dahinter das Innere mit dem gefalteten Brief
    low = h - h * .55 * side
    rgb -= (np.exp(-((yy - low) / 1.3) ** 2) * 24)[..., None]
    p = h * .50 * side ** .95 - yy  # über 0 = offen
    hole = np.array([120, 88, 52]) + (rgb - 215) * .35
    letter, _ = paper(np.random.default_rng(80), w, h, 2)
    sheet = (np.clip(yy - 26, 0, 1) * np.clip(xx - 34, 0, 1) * np.clip(w - 34 - xx, 0, 1))[..., None]
    hole = hole * (1 - sheet) + (letter - 12 - (np.exp(-np.clip(p, 0, None) / 12) * 62)[..., None] * warm) * sheet
    o = np.clip(p + .5, 0, 1)[..., None]
    rgb = rgb - (np.exp(-(p / 1.5) ** 2) * 30)[..., None] * warm
    save(np.dstack([rgb * (1 - o) + hole * o, al * 255]), "umschlag", 160)


def initials():
    """Farbfeld mit Rankenwerk hinter dem ersten Buchstaben."""
    for name, field, vine in [("initiale_rot", (134, 32, 28), (190, 92, 62)), ("initiale_blau", (36, 58, 112), (92, 124, 176)), ("initiale_gruen", (40, 84, 52), (104, 146, 92))]:
        k, s = 4, 96
        im = Image.new("RGBA", (s * k, s * k), (0, 0, 0, 0))
        d = ImageDraw.Draw(im)
        q = lambda *v: [a * k for a in v]
        d.rectangle(q(3, 3, 93, 93), fill=(88, 60, 22, 255))
        d.rectangle(q(4, 4, 92, 92), fill=(206, 162, 74, 255))
        d.rectangle(q(6, 6, 90, 90), fill=(236, 204, 122, 255))
        d.rectangle(q(8, 8, 88, 88), fill=(88, 60, 22, 255))
        d.rectangle(q(9, 9, 87, 87), fill=field + (255,))
        for sx, sy in [(0, 0), (1, 0), (0, 1), (1, 1)]:  # Spiralranke in jeder Ecke
            pts = []
            for t in np.linspace(0, 1, 90):
                a = t * 4.4 * np.pi
                rr = 17 * (1 - t) + 1.5
                px, py = 27 + np.cos(a + 3.6) * rr, 27 + np.sin(a + 3.6) * rr
                pts.append(((96 - px if sx else px) * k, (96 - py if sy else py) * k))
            d.line(pts, fill=vine + (255,), width=int(1.7 * k), joint="curve")
            for t in (12, 26, 40):
                px, py = pts[t]
                d.ellipse([px - 2.6 * k, py - 2.6 * k, px + 2.6 * k, py + 2.6 * k], fill=vine + (255,))
            cx, cy = (96 - 27 if sx else 27) * k, (96 - 27 if sy else 27) * k
            d.ellipse([cx - 2.2 * k, cy - 2.2 * k, cx + 2.2 * k, cy + 2.2 * k], fill=(236, 204, 122, 255))
        for px, py in [(8, 8), (88, 8), (8, 88), (88, 88)]:
            d.ellipse(q(px - 5, py - 5, px + 5, py + 5), fill=(88, 60, 22, 255))
            d.ellipse(q(px - 3.8, py - 3.8, px + 3.8, py + 3.8), fill=(236, 204, 122, 255))
        save(np.asarray(im.resize((s, s), Image.LANCZOS), np.float32), name, 0)


SIZES = [2, 3, 4, 5, 6, 7, 8, 10, 12, 14, 17, 20]  # Pixel je Einheit: für jede Bildschirmgröße eine scharfe Fassung


def fonts():
    """Eine Fassung je Größe. In ManufacturingConsent fehlen „ und –, die kommen aus UnifrakturMaguntia."""
    hand = "manufacturingconsent"
    out = os.path.join(ROOT, "font", hand)
    with open(os.path.join(out, "2.json")) as j:
        size = json.load(j)["providers"][0]["size"]  # einmal nach Augenmaß bestimmt
    for o in SIZES:
        with open(os.path.join(out, f"{o}.json"), "w") as j:
            json.dump({"providers": [
                *({"type": "ttf", "file": f"schreibstube:hand/{t}.ttf", "size": size, "oversample": o, "shift": [0, 0]} for t in (hand, "unifrakturmaguntia")),
                {"type": "reference", "id": "minecraft:include/default"},
                {"type": "reference", "id": "minecraft:include/unifont"}]}, j)


def letters(font):
    """A bis Z als Prägung für Siegel ohne bekanntes Wappen, 64 Pixel je Buchstabe (Alpha = erhaben).
    Gezeichnet mit Uncial Antiqua (Google Fonts, OFL), die Datei liegt nicht bei."""
    im = Image.new("RGBA", (64 * 26, 64), (255, 255, 255, 0))
    f = ImageFont.truetype(font, 66)
    for i in range(26):
        cell = Image.new("L", (64, 64), 0)
        ImageDraw.Draw(cell).text((32, 32), chr(65 + i), font=f, fill=255, anchor="mm")
        x0, y0, x1, y1 = cell.getbbox()
        white = Image.new("RGBA", (x1 - x0, y1 - y0), (255, 255, 255, 255))
        white.putalpha(cell.crop((x0, y0, x1, y1)))
        im.paste(white, (i * 64 + (64 - x1 + x0) // 2, (64 - y1 + y0) // 2))
    im.save(os.path.join(GUI, "praegung.png"), optimize=True)


os.makedirs(GUI, exist_ok=True)
sheets(); envelope(); initials(); fonts()
if len(sys.argv) > 1:
    letters(sys.argv[1])
