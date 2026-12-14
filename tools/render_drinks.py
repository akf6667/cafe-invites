"""
Rendu procédural « photo » des boissons de la Compactccino.
Sortie : drink_<id>.webp 512 px, fond transparent.
"""
import math, sys, os
import numpy as np
import cv2
from PIL import Image

S = 1024            # taille de travail (réduite ensuite à 512)
OUT = 512
CX = S / 2
YY, XX = np.mgrid[0:S, 0:S].astype(np.float32)
RNG = np.random.default_rng(7)


# ------------------------------------------------------------------ outils
def smooth(e0, e1, x):
    t = np.clip((x - e0) / (e1 - e0), 0, 1)
    return t * t * (3 - 2 * t)


def noise(scale, seed, octaves=4):
    rng = np.random.default_rng(seed)
    out = np.zeros((S, S), np.float32)
    amp, tot = 1.0, 0.0
    for o in range(octaves):
        n = max(2, int(S / scale * (2 ** o)))
        g = rng.random((n, n)).astype(np.float32)
        out += cv2.resize(g, (S, S), interpolation=cv2.INTER_CUBIC) * amp
        tot += amp
        amp *= 0.5
    out /= tot
    return (out - out.mean()) / (out.std() + 1e-6)


class Canvas:
    def __init__(self):
        self.rgb = np.zeros((S, S, 3), np.float32)
        self.a = np.zeros((S, S), np.float32)

    def over(self, color, alpha):
        alpha = np.clip(alpha, 0, 1)[..., None] if np.ndim(alpha) == 2 else alpha
        if np.ndim(color) == 1:
            color = np.asarray(color, np.float32)[None, None, :]
        a = alpha[..., 0] if alpha.ndim == 3 else alpha
        self.rgb = color * alpha + self.rgb * (1 - alpha)
        self.a = a + self.a * (1 - a)

    def save(self, path):
        # rgb est déjà « couleur à alpha inclus » sur fond transparent : on dé-prémultiplie
        a = np.clip(self.a, 1e-4, 1)[..., None]
        rgb = np.clip(self.rgb / a, 0, 1)
        img = np.dstack([rgb, self.a]) * 255
        im = Image.fromarray(img.astype(np.uint8), "RGBA").resize((OUT, OUT), Image.LANCZOS)
        im.save(path, "WEBP", quality=88, method=6)
        return im


def col(*c):
    return np.array(c, np.float32) / 255.0


def blur(m, k):
    k = int(k) | 1
    return cv2.GaussianBlur(m, (k, k), 0)


def ellipse_mask(cx, cy, rx, ry, soft=1.5):
    d = np.sqrt(((XX - cx) / rx) ** 2 + ((YY - cy) / ry) ** 2)
    return 1 - smooth(1 - soft / min(rx, ry), 1 + soft / min(rx, ry), d)


def stroke_mask(points, width, blur_k=0):
    m = np.zeros((S, S), np.uint8)
    pts = np.array(points, np.int32).reshape(-1, 1, 2)
    cv2.polylines(m, [pts], False, 255, int(width), cv2.LINE_AA)
    m = m.astype(np.float32) / 255
    return blur(m, blur_k) if blur_k else m


def bezier(p0, p1, p2, p3, n=60):
    t = np.linspace(0, 1, n)[:, None]
    p0, p1, p2, p3 = map(np.array, (p0, p1, p2, p3))
    return ((1 - t) ** 3) * p0 + 3 * ((1 - t) ** 2) * t * p1 + 3 * (1 - t) * t * t * p2 + t ** 3 * p3


def sphere(c, cx, cy, r, base, light=(-0.5, -0.7, 0.55), spec=0.6, gloss=30, alpha=1.0):
    d2 = ((XX - cx) ** 2 + (YY - cy) ** 2) / (r * r)
    m = 1 - smooth(1 - 2.0 / r, 1 + 2.0 / r, np.sqrt(d2))
    nz = np.sqrt(np.clip(1 - d2, 0, 1))
    nx, ny = (XX - cx) / r, (YY - cy) / r
    L = np.array(light) / np.linalg.norm(light)
    lam = np.clip(nx * L[0] + ny * L[1] + nz * L[2], 0, 1)
    shade = 0.45 + 0.65 * lam
    hx, hy, hz = L[0], L[1], L[2] + 1
    hn = math.sqrt(hx * hx + hy * hy + hz * hz)
    sp = np.clip((nx * hx + ny * hy + nz * hz) / hn, 0, 1) ** gloss * spec
    rgb = np.clip(base[None, None, :] * shade[..., None] + sp[..., None], 0, 1)
    c.over(rgb, m * alpha)
    return m


# ------------------------------------------------------------------ couleurs
P = dict(
    espresso=col(42, 22, 12), coffee=col(74, 40, 20), americano=col(64, 34, 17),
    crema=col(190, 125, 64), milk=col(246, 241, 233), latte=col(206, 166, 124),
    aulait=col(160, 112, 72), foam=col(253, 250, 245), choco=col(76, 38, 22),
    milkchoco=col(122, 74, 46), whitechoco=col(240, 228, 206), cherry=col(132, 16, 32),
    banana=col(238, 206, 112), condensed=col(236, 216, 176), frappe=col(184, 142, 106),
    water=col(232, 243, 248),
)
TEXTURE = dict(espresso=.05, coffee=.05, americano=.04, crema=.10, latte=.04, aulait=.05,
               choco=.04, milkchoco=.05, frappe=.06, cherry=.04)
TRANSLUCENT = dict(water=.28, americano=.92, coffee=.96)


# ------------------------------------------------------------------ récipients
VESSELS = dict(
    #         rimY botY rimHW botHW corner handle saucer bowl
    DEMI=dict(rim=470, bot=785, rhw=172, bhw=122, r=58, handle=True, saucer=True, bowl=0.0),
    CUP=dict(rim=420, bot=790, rhw=262, bhw=138, r=100, handle=True, saucer=True, bowl=1.0),
    MUG=dict(rim=330, bot=850, rhw=198, bhw=186, r=56, handle=True, saucer=False, bowl=0.0),
    TUMBLER=dict(rim=300, bot=880, rhw=212, bhw=172, r=42, handle=False, saucer=False, bowl=0.0),
    TALL=dict(rim=290, bot=940, rhw=138, bhw=118, r=34, handle=False, saucer=False, bowl=0.0),
)
WALL, BASE = 15, 42
PERSP = 0.24


def half_width(v, y, inner=False):
    rim, bot, rhw, bhw, r = v["rim"], v["bot"], v["rhw"], v["bhw"], v["r"]
    if inner:
        rhw, bhw, bot, r = rhw - WALL, bhw - WALL, bot - BASE, max(10, r - WALL)
    t = np.clip((y - rim) / (bot - rim), 0, 1)
    if v["bowl"]:
        hw = bhw + (rhw - bhw) * (1 - t ** 1.9)
    else:
        hw = rhw + (bhw - rhw) * t
    dy = np.clip(y - (bot - r), 0, None)
    hw = hw - r + np.sqrt(np.clip(r * r - dy * dy, 0, None))
    hw = np.where((y < rim) | (y > bot), -1, hw)
    return hw


def region(v, inner=False, soft=1.5):
    hw = half_width(v, YY, inner)
    m = 1 - smooth(hw - soft, hw + soft, np.abs(XX - CX))
    return np.where(hw > 0, m, 0).astype(np.float32)


# ------------------------------------------------------------------ éléments
def shadow(c, v):
    bot = v["bot"] + (40 if v["saucer"] else 6)
    w = (v["rhw"] + 150) if v["saucer"] else v["bhw"] * 1.25
    m = ellipse_mask(CX + 18, bot, w, w * 0.16)
    c.over(col(60, 40, 30), blur(m, 61) * 0.38)


def saucer(c, v):
    y = v["bot"] + 18
    rx, ry = v["rhw"] + 140, (v["rhw"] + 140) * 0.2
    m = ellipse_mask(CX, y + 14, rx, ry)
    c.over(col(214, 206, 198), m)                      # tranche
    m2 = ellipse_mask(CX, y, rx, ry)
    d = np.sqrt(((XX - CX) / rx) ** 2 + ((YY - y) / ry) ** 2)
    shade = 0.93 + 0.07 * (1 - d) - 0.05 * (YY - y) / ry
    porcelain = np.clip(col(250, 248, 245)[None, None, :] * shade[..., None], 0, 1)
    c.over(porcelain, m2)
    well = ellipse_mask(CX, y - 2, v["bhw"] + 62, (v["bhw"] + 62) * 0.24)
    c.over(col(236, 231, 225), well * 0.8)
    rim = np.clip(m2 - ellipse_mask(CX, y - 3, rx - 10, ry - 3), 0, 1)
    c.over(col(255, 255, 255), rim * 0.8)
    # ombre du verre sur la soucoupe
    c.over(col(90, 70, 55), blur(ellipse_mask(CX + 10, v["bot"] + 6, v["bhw"] + 20, 26), 31) * 0.35 * m2)


def coffee_bean(c, x, y, ang, size=34):
    rx, ry = size, size * 0.68
    ca, sa = math.cos(ang), math.sin(ang)
    lx = ((XX - x) * ca + (YY - y) * sa) / rx
    ly = (-(XX - x) * sa + (YY - y) * ca) / ry
    d = np.sqrt(lx ** 2 + ly ** 2)
    m = 1 - smooth(0.94, 1.04, d)
    nz = np.sqrt(np.clip(1 - d ** 2, 0, 1))
    shade = 0.35 + 0.75 * np.clip(-0.5 * lx - 0.6 * ly + 0.6 * nz, 0, 1)
    base = col(92, 52, 28)
    rgb = base[None, None, :] * shade[..., None]
    sp = np.clip(-0.45 * lx - 0.55 * ly + 0.7 * nz, 0, 1) ** 18 * 0.5
    c.over(np.clip(rgb + sp[..., None], 0, 1), m)
    crease = (1 - smooth(0.03, 0.10, np.abs(ly + 0.18 * np.sin(lx * 3)))) * (np.abs(lx) < 0.82)
    c.over(col(35, 18, 10), crease * m * 0.9)
    c.over(col(40, 25, 15), blur(ellipse_mask(x + 6, y + ry * 0.9, rx * 0.9, ry * 0.3), 15) * 0.25 * (1 - m))


def handle(c, v):
    rim, bot = v["rim"], v["bot"]
    top = rim + (bot - rim) * 0.18
    b = rim + (bot - rim) * 0.68
    hx = CX + half_width(v, np.float32(top)) - 6
    hb = CX + half_width(v, np.float32(b)) - 6
    ext = 150 if v["rhw"] > 200 else 120
    pts = bezier((hx, top), (hx + ext, top - 30), (hb + ext, b + 30), (hb, b))
    thick = 34 if v["rhw"] > 200 else 28
    c.over(col(200, 212, 220), stroke_mask(pts, thick) * 0.55)
    c.over(col(255, 255, 255), stroke_mask(pts - np.array([4, 3]), thick * 0.28, 5) * 0.8)
    c.over(col(120, 135, 145), stroke_mask(pts + np.array([3, 4]), thick * 0.18, 5) * 0.35)


def steam(c, v, seed=1):
    rng = np.random.default_rng(seed)
    m = np.zeros((S, S), np.float32)
    top = v["rim"] - 40
    for i, dx in enumerate((-60, 0, 60)):
        x = CX + dx + rng.uniform(-10, 10)
        h = rng.uniform(220, 300)
        pts = bezier((x, top), (x + 50, top - h * .35), (x - 55, top - h * .65), (x + 15, top - h))
        m = np.maximum(m, stroke_mask(pts, 26, 0) * (0.9 if i == 1 else 0.7))
    m = blur(m, 45)
    fade = smooth(top - 320, top - 120, YY) * (1 - smooth(top - 10, top + 30, YY))
    c.over(col(206, 196, 188), m * fade * 0.55)


def latte_art(u, w, kind="heart"):
    """u,w : coordonnées normalisées sur la surface (-1..1). Retourne un masque."""
    if kind == "heart":
        x, y = u * 1.4, -w * 1.25 + 0.18
        f = (x * x + y * y - 0.45) ** 3 - x * x * y ** 3
        return 1 - smooth(-0.004, 0.006, f)
    if kind == "rosetta":
        m = np.zeros_like(u)
        for k in range(6):
            yy = 0.55 - k * 0.2
            r = 0.42 - k * 0.055
            m = np.maximum(m, 1 - smooth(r - 0.03, r + 0.01, np.sqrt((u * 1.1) ** 2 + ((w - yy) * 2.2) ** 2)) - (1 - smooth(r - 0.14, r - 0.1, np.sqrt((u * 1.1) ** 2 + ((w - yy + 0.04) * 2.2) ** 2))))
        stem = (1 - smooth(0.02, 0.05, np.abs(u))) * (w > -0.65) * (w < 0.7)
        return np.clip(np.maximum(m, stem), 0, 1)
    return np.zeros_like(u)


# ------------------------------------------------------------------ boisson
def render(spec, path, seed=0):
    v = VESSELS[spec["vessel"]]
    c = Canvas()
    shadow(c, v)
    if v["saucer"]:
        saucer(c, v)
        for bx, by, ang in spec.get("beans", []):
            coffee_bean(c, bx, by, ang)
    if v["handle"]:
        handle(c, v)

    outer = region(v)
    inner = region(v, inner=True)
    hw_in = half_width(v, YY, inner=True)
    u = np.clip((XX - CX) / np.maximum(hw_in, 1), -1, 1)

    # paroi arrière du verre (légère teinte)
    c.over(col(225, 233, 238), outer * 0.16)
    c.over(col(255, 255, 255), inner * 0.18)

    rim, inner_bot = v["rim"], v["bot"] - BASE
    H = inner_bot - rim
    layers = spec["layers"]
    total = sum(f for f, _ in layers)
    y_s = inner_bot - total * H                      # niveau de la surface
    rx_s = float(half_width(v, np.float32(y_s), inner=True))
    ry_s = rx_s * PERSP

    # corps du liquide, couche par couche (frontières en arcs elliptiques)
    y0 = inner_bot
    tex = noise(90, seed + 3, 4)
    cum = 0.0
    prev = None
    body = np.zeros((S, S), np.float32)
    for i, (f, name) in enumerate(layers):
        cum += f
        yb_top = inner_bot - cum * H
        rx_b = float(half_width(v, np.float32(yb_top), inner=True))
        arc_top = yb_top + rx_b * PERSP * np.sqrt(np.clip(1 - u ** 2, 0, 1))
        soft = 16 if name in ("latte", "milk", "foam", "aulait", "whitechoco", "condensed", "banana", "cherry") else 6
        below_top = smooth(arc_top - soft, arc_top + soft, YY) if i < len(layers) - 1 else smooth(y_s - 1, y_s + 1, YY)
        base = P[name]
        shade = 1 - 0.42 * np.abs(u) ** 2.6 + 0.05 * (1 - np.abs(u))
        vert = 1 - 0.10 * (YY - yb_top) / max(H, 1)
        t = TEXTURE.get(name, 0.02)
        rgb = base[None, None, :] * (shade * vert * (1 + t * tex))[..., None]
        if name in ("coffee", "americano", "espresso"):
            # lumière qui traverse le café sur les bords : reflet ambré
            edge = smooth(0.72, 1.0, np.abs(u))
            rgb = rgb * (1 - 0.35 * edge[..., None]) + col(140, 72, 30)[None, None, :] * 0.35 * edge[..., None]
        m = inner * below_top * (YY <= inner_bot + 2)
        if prev is not None:
            m = m * (1 - prev)
        alpha = TRANSLUCENT.get(name, 1.0)
        c.over(np.clip(rgb, 0, 1), m * alpha)
        prev = np.clip((prev if prev is not None else 0) + m, 0, 1)
        body = np.maximum(body, m)
        # petite démarcation douce entre couches
        if i < len(layers) - 1:
            line = (1 - smooth(0, 6, np.abs(YY - arc_top))) * inner
            c.over(lighten(base, 0.15), line * 0.25)

    # surface du liquide (ellipse vue de dessus)
    surf = ellipse_mask(CX, y_s, rx_s, ry_s)
    su = (XX - CX) / rx_s
    sw = (YY - y_s) / ry_s
    top_name = spec.get("surface", layers[-1][1])
    rgb, extra = surface(top_name, su, sw, seed, spec)
    c.over(rgb, surf * TRANSLUCENT.get(top_name, 1.0) if top_name == "water" else surf)
    if extra is not None:
        c.over(extra[0], extra[1] * surf)
    # ménisque clair sur le bord de la surface
    ring = np.clip(surf - ellipse_mask(CX, y_s + 1, rx_s - 7, ry_s - 3), 0, 1)
    c.over(col(255, 255, 255), ring * 0.25)

    # glaçons
    if spec.get("ice"):
        ice(c, v, y_s, rx_s, seed)

    # garnitures sous les reflets
    for g in spec.get("garnish", []):
        garnish(c, v, g, y_s, rx_s, seed)

    # paroi avant : épaisseur du verre, base double paroi, reflets
    wall = np.clip(outer - inner, 0, 1)
    uo = (XX - CX) / np.maximum(half_width(v, YY), 1)
    c.over(col(210, 222, 230), wall * (0.32 + 0.25 * np.abs(uo)))
    basem = outer * (YY > inner_bot) * smooth(inner_bot, inner_bot + 6, YY)
    c.over(col(228, 236, 241), basem * 0.55)
    c.over(col(255, 255, 255), basem * (1 - smooth(0, 10, np.abs(YY - (inner_bot + 8)))) * 0.6)
    spec_main = smooth(-0.86, -0.80, uo) * (1 - smooth(-0.70, -0.62, uo))
    vfade = smooth(rim + 20, rim + 80, YY) * (1 - smooth(v["bot"] - 90, v["bot"] - 30, YY))
    c.over(col(255, 255, 255), blur(spec_main * vfade * outer, 9) * 0.62)
    spec2 = smooth(0.55, 0.60, uo) * (1 - smooth(0.64, 0.70, uo))
    c.over(col(255, 255, 255), blur(spec2 * vfade * outer, 9) * 0.28)
    # bord supérieur
    rx_r = v["rhw"]
    ry_r = rx_r * PERSP
    rimring = np.clip(ellipse_mask(CX, rim, rx_r, ry_r) - ellipse_mask(CX, rim, rx_r - WALL, ry_r - WALL * PERSP * 1.2), 0, 1)
    c.over(col(214, 226, 234), rimring * 0.75)
    c.over(col(255, 255, 255), rimring * smooth(rim - 2, rim - ry_r, YY) * 0.7)

    # garnitures au-dessus du verre
    for g in spec.get("top", []):
        garnish(c, v, g, y_s, rx_s, seed)

    if spec.get("hot", True) and not spec.get("no_steam"):
        steam(c, v, seed)
    return c.save(path)


def lighten(c, f):
    return c + (1 - c) * f


def surface(name, su, sw, seed, spec):
    d = np.sqrt(su ** 2 + sw ** 2)
    n1 = noise(26, seed + 11, 3)
    n2 = noise(70, seed + 12, 3)
    if name in ("crema",):
        base = P["crema"]
        tiger = 0.08 * n1 + 0.06 * n2
        ringdark = smooth(0.55, 1.0, d) * 0.25
        rgb = base[None, None, :] * (1.0 + tiger - ringdark)[..., None]
        light = np.clip(1 - np.sqrt((su + 0.35) ** 2 + (sw + 0.4) ** 2) / 0.6, 0, 1) * 0.12
        return np.clip(rgb + light[..., None], 0, 1), None
    if name in ("foam", "milk", "whitechoco", "condensed"):
        base = P[name]
        bubbles = blur(np.clip(noise(7, seed + 13, 2), -3, 3), 3)
        shade = 1 - 0.07 * smooth(0.5, 1.0, d) + 0.006 * bubbles + 0.02 * n2
        rgb = base[None, None, :] * shade[..., None]
        art = spec.get("art")
        if art:
            # crème brune autour, dessin blanc au centre
            ring = smooth(0.45, 0.85, d)
            brown = P["latte"] * 0.92
            mix = np.clip(1 - latte_art(su, sw, art), 0, 1) * (1 - 0.0 * ring)
            rgb = rgb * (1 - mix[..., None] * 0.85) + brown[None, None, :] * mix[..., None] * 0.85
            rgb = rgb * (1 + 0.025 * blur(n1, 5))[..., None]
        if spec.get("dust"):
            dots = (noise(6, seed + 21, 1) > 2.1).astype(np.float32)
            dots = blur(dots, 3) * (d < 0.8)
            rgb = rgb * (1 - dots[..., None] * 0.7) + P["choco"][None, None, :] * dots[..., None] * 0.7
        return np.clip(rgb, 0, 1), None
    if name == "water":
        rgb = np.ones(su.shape + (3,), np.float32) * col(236, 246, 250)
        return rgb, None
    # surfaces brillantes (café, chocolat, frappé…)
    base = P[name]
    shade = 1 - 0.18 * smooth(0.4, 1.0, d) + 0.03 * n2
    rgb = base[None, None, :] * shade[..., None]
    refl = np.clip(1 - np.sqrt(((su + 0.3) / 0.55) ** 2 + ((sw + 0.35) / 0.35) ** 2), 0, 1) ** 1.5 * 0.35
    return np.clip(rgb + refl[..., None], 0, 1), None


def ice(c, v, y_s, rx_s, seed):
    rng = np.random.default_rng(seed + 5)
    size = rx_s * 0.5
    spots = [(-0.36, -0.05, 0.25, 0.55), (0.32, 0.10, -0.3, 0.55), (-0.02, 1.25, 0.15, 0.32),
             (0.30, 2.3, 0.5, 0.25), (-0.30, 3.2, -0.2, 0.2)]
    for dx, dy, ang, op in spots:
        x, y = CX + dx * rx_s, y_s + dy * size
        if y > v["bot"] - BASE - size * 0.6:
            continue
        ca, sa = math.cos(ang), math.sin(ang)
        lx = ((XX - x) * ca + (YY - y) * sa) / size
        ly = (-(XX - x) * sa + (YY - y) * ca) / size
        q = np.maximum(np.abs(lx), np.abs(ly))
        rr = np.sqrt(np.clip(np.abs(lx) - 0.78, 0, None) ** 2 + np.clip(np.abs(ly) - 0.78, 0, None) ** 2)
        m = (1 - smooth(0.97, 1.03, np.where((np.abs(lx) > 0.78) & (np.abs(ly) > 0.78), 0.78 + rr, q)))
        inside = region(v, inner=True)
        c.over(col(245, 250, 252), m * op * inside)
        edge = m * smooth(0.72, 0.95, q) * inside
        c.over(col(255, 255, 255), edge * (op + 0.2))
        hl = m * (1 - smooth(0.0, 0.22, np.abs(lx + ly + 0.7))) * inside
        c.over(col(255, 255, 255), hl * (op + 0.1))


def garnish(c, v, g, y_s, rx_s, seed):
    rim = v["rim"]
    if g == "cream":
        rng = np.random.default_rng(seed + 9)
        base = col(252, 249, 242)
        blobs = [(-0.55, 0.0, 0.36), (0.55, 0.0, 0.36), (0.0, -0.05, 0.42), (-0.28, -0.35, 0.32),
                 (0.28, -0.35, 0.32), (0.0, -0.62, 0.26), (0.0, -0.86, 0.14)]
        rr = min(v["rhw"], 175)
        for dx, dy, r in blobs:
            sphere(c, CX + dx * rr * 0.9, rim - 10 + dy * rr, r * rr, base, spec=0.15, gloss=12)
    elif g == "dust_top":
        dots = (noise(6, seed + 31, 1) > 2.0).astype(np.float32)
        top = ellipse_mask(CX, rim - v["rhw"] * 0.35, v["rhw"] * 0.75, v["rhw"] * 0.5)
        c.over(P["choco"], blur(dots, 3) * top * 0.8)
    elif g in ("drizzle", "white_drizzle"):
        colr = col(70, 34, 18) if g == "drizzle" else col(244, 232, 210)
        rr = v["rhw"]
        xs = np.linspace(CX - rr * 0.75, CX + rr * 0.75, 9)
        pts = []
        for i, x in enumerate(xs):
            pts.append((x, rim - rr * (0.55 if i % 2 else 0.25)))
        p = np.array(pts)
        curve = np.vstack([bezier(p[i], p[i] + (20, -30), p[i + 1] + (-20, 30), p[i + 1], 20) for i in range(len(p) - 1)])
        c.over(colr * 0.8, stroke_mask(curve, 16))
        c.over(lighten(colr, 0.45), stroke_mask(curve - (2, 3), 5, 3) * 0.8)
    elif g == "white_drizzle_surface":
        colr = col(118, 70, 40)
        xs = np.linspace(CX - rx_s * 0.6, CX + rx_s * 0.6, 7)
        ry = rx_s * PERSP
        pts = [(x, y_s + (0.45 if i % 2 else -0.45) * ry) for i, x in enumerate(xs)]
        p = np.array(pts)
        curve = np.vstack([bezier(p[i], p[i] + (12, 0), p[i + 1] - (12, 0), p[i + 1], 16) for i in range(len(p) - 1)])
        c.over(colr, stroke_mask(curve, 9) * 0.9)
        c.over(lighten(colr, 0.35), stroke_mask(curve - (1, 2), 3, 3) * 0.6)
    elif g == "cherry":
        x, y = CX + 20, rim - 70
        stem = bezier((x + 5, y - 45), (x + 15, y - 90), (x + 45, y - 120), (x + 75, y - 140))
        c.over(col(70, 100, 40), stroke_mask(stem, 9))
        sphere(c, x, y, 52, col(150, 14, 30), spec=0.8, gloss=40)
    elif g == "banana":
        for dx in (-70, 60):
            x, y = CX + dx, rim - 45
            m = ellipse_mask(x, y, 58, 30)
            c.over(col(232, 196, 96), m)
            c.over(col(250, 236, 180), ellipse_mask(x, y - 4, 44, 20) * 0.9)
            for k in range(5):
                a = k / 5 * 2 * math.pi
                c.over(col(150, 110, 50), ellipse_mask(x + 14 * math.cos(a), y - 4 + 7 * math.sin(a), 3.5, 2.5) * 0.8)
    elif g == "scoop":
        x, y = CX, y_s - 30
        sphere(c, x, y, rx_s * 0.55, col(250, 240, 214), spec=0.2, gloss=10)
        vn = (noise(10, seed + 41, 1) > 2.3).astype(np.float32)
        c.over(col(70, 45, 30), blur(vn, 3) * ellipse_mask(x, y, rx_s * 0.7, rx_s * 0.7) * 0.6)
        drip = ellipse_mask(x - 20, y + rx_s * 0.55, rx_s * 0.55, rx_s * 0.18)
        c.over(col(80, 45, 22), drip * 0.85)
    elif g == "beans_top":
        for dx, ang in ((-50, 0.4), (10, -0.3), (60, 0.9)):
            coffee_bean(c, CX + dx, y_s - 6, ang, 26)
    elif g == "vanilla":
        y = v["bot"] + 30
        pts = bezier((CX - 260, y + 10), (CX - 120, y - 30), (CX + 60, y + 30), (CX + 250, y + 5))
        c.over(col(48, 30, 20), stroke_mask(pts, 22))
        c.over(col(120, 90, 60), stroke_mask(pts - (0, 5), 5, 3) * 0.6)
    elif g == "straw":
        x0, y0, x1, y1 = CX + 40, v["bot"] - 200, CX + v["rhw"] * 0.75, rim - 210
        c.over(col(30, 28, 27), stroke_mask([(x0, y0), (x1, y1)], 26) * 0.9)
        c.over(col(140, 140, 140), stroke_mask([(x0 - 6, y0), (x1 - 6, y1)], 5, 3) * 0.7)
    elif g == "star_anise":
        pass


# ------------------------------------------------------------------ catalogue
B = lambda *xs: [(CX + x, y, a) for x, y, a in xs]
DEMI_BEANS = B((-250, 838, 0.5), (-205, 866, -0.6), (230, 850, 2.2))
CUP_BEANS = B((-330, 845, 0.4), (-285, 872, -0.7), (320, 860, 2.0))

SPECS = {
    103: dict(vessel="DEMI", layers=[(.42, "espresso"), (.16, "crema")], beans=DEMI_BEANS),
    108: dict(vessel="DEMI", layers=[(.26, "espresso"), (.14, "crema")], beans=DEMI_BEANS),
    109: dict(vessel="CUP", layers=[(.52, "coffee"), (.10, "crema")], beans=CUP_BEANS),
    102: dict(vessel="MUG", layers=[(.78, "americano"), (.05, "crema")]),
    112: dict(vessel="MUG", layers=[(.82, "coffee"), (.06, "crema")]),
    115: dict(vessel="CUP", layers=[(.42, "espresso"), (.22, "crema")], beans=CUP_BEANS),

    104: dict(vessel="CUP", layers=[(.28, "coffee"), (.20, "latte"), (.30, "foam")], surface="foam", art="heart", dust=False),
    105: dict(vessel="TUMBLER", layers=[(.22, "coffee"), (.52, "latte"), (.10, "foam")], surface="foam", art="rosetta"),
    111: dict(vessel="TALL", layers=[(.42, "milk"), (.20, "latte"), (.22, "foam")], surface="foam"),
    113: dict(vessel="CUP", layers=[(.36, "coffee"), (.40, "latte"), (.04, "foam")], surface="foam", art="rosetta"),
    110: dict(vessel="MUG", layers=[(.80, "aulait"), (.05, "foam")], surface="foam", art="heart"),

    114: dict(vessel="TALL", layers=[(.56, "espresso"), (.22, "foam")], surface="foam", garnish=["beans_top"], no_steam=True),
    116: dict(vessel="CUP", layers=[(.46, "espresso")], garnish=["scoop"], hot=False, beans=CUP_BEANS),
    117: dict(vessel="CUP", layers=[(.66, "coffee")], top=["cream", "dust_top"], no_steam=True),
    119: dict(vessel="TALL", layers=[(.20, "choco"), (.34, "coffee"), (.20, "latte")], top=["cream", "drizzle"], no_steam=True),
    120: dict(vessel="TALL", layers=[(.14, "cherry"), (.42, "coffee"), (.24, "foam")], surface="foam", top=["cherry"], no_steam=True),
    121: dict(vessel="TALL", layers=[(.22, "whitechoco"), (.40, "coffee"), (.20, "foam")], surface="foam", garnish=["white_drizzle_surface"], no_steam=True),
    122: dict(vessel="DEMI", layers=[(.42, "espresso"), (.16, "crema")], garnish=["vanilla"]),
    123: dict(vessel="TALL", layers=[(.18, "banana"), (.40, "coffee"), (.16, "foam")], top=["cream", "banana"], no_steam=True),
    124: dict(vessel="TALL", layers=[(.38, "coffee"), (.26, "milk"), (.18, "foam")], surface="foam", garnish=["white_drizzle_surface"], no_steam=True),
    125: dict(vessel="DEMI", layers=[(.26, "condensed"), (.36, "espresso")], surface="crema", beans=DEMI_BEANS),

    126: dict(vessel="TUMBLER", layers=[(.40, "espresso"), (.06, "crema")], ice=True, hot=False),
    127: dict(vessel="TUMBLER", layers=[(.70, "americano")], ice=True, hot=False),
    128: dict(vessel="TUMBLER", layers=[(.28, "coffee"), (.26, "latte"), (.18, "foam")], surface="foam", ice=True, hot=False),
    129: dict(vessel="TALL", layers=[(.50, "milk"), (.28, "latte")], ice=True, hot=False, top=["straw"]),
    130: dict(vessel="TUMBLER", layers=[(.30, "milk"), (.30, "coffee"), (.08, "foam")], surface="foam", ice=True, hot=False),
    131: dict(vessel="TALL", layers=[(.72, "frappe")], ice=True, hot=False, top=["cream", "drizzle", "straw"]),

    118: dict(vessel="MUG", layers=[(.80, "milkchoco"), (.04, "foam")], surface="milkchoco"),
    106: dict(vessel="MUG", layers=[(.80, "milk")], surface="milk"),
    107: dict(vessel="TUMBLER", layers=[(.78, "water")], surface="water"),
}

if __name__ == "__main__":
    out = sys.argv[1] if len(sys.argv) > 1 else "out"
    os.makedirs(out, exist_ok=True)
    ids = [int(a) for a in sys.argv[2:]] or list(SPECS)
    for i in ids:
        render(SPECS[i], f"{out}/drink_{i}.webp", seed=i)
        print("ok", i, flush=True)
