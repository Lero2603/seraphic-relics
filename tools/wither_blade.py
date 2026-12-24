"""Builds the Wither Blade: wavy dark steel with glowing violet cracks and a horned wither skull.

Run from the project root: python tools/wither_blade.py (needs numpy and Pillow)
"""
import numpy as np

from sword3d import Palette, Relief, display, export, smooth

STEEL, DARK, BONE, GRIP = range(4)
PALETTE = Palette(
    materials=[((88, 86, 102), 95), ((38, 35, 48), 60), ((118, 111, 108), 45), ((58, 38, 70), 25)],
    glow=(176, 62, 246), core=(246, 205, 255), halo=(92, 22, 135))


def sculpt():
    r = Relief(DARK)
    u, y, h, mat, glow, add = r.u, r.y, r.h, r.mat, r.glow, r.add

    # Wavy blade with hooked barbs and a thin sharpened edge.
    t = np.clip((y + 0.5) / 29.3, 0, 1)
    mid = 1.0 * np.sin(t * 3.1 * np.pi) * (1 - t) ** 0.7
    width = 2.75 * (1 - t) ** 0.55 * (1 - 0.75 * smooth(0.82, 1, t)) * (1 + 0.12 * np.cos(t * 6.2 * np.pi))
    for side, base in ((1, 5.0), (-1, 7.5), (1, 11.5), (-1, 14.5)):
        k = (y - base) / 2.3
        width = width + np.where((np.sign(u - mid) == side) & (k > 0) & (k < 1), 1.5 * np.clip(1 - k, 0, 1) ** 1.6 * smooth(0, 0.12, k), 0)
    d = np.abs(u - mid) / np.maximum(width, 1e-3)
    inside = (d < 1) & (y > -0.5) & (y < 28.7)
    bevel = np.minimum((1 - d) * 2.2, 1) * 0.75 + (1 - d) * 0.35
    add(np.where(inside, 0.12 + bevel * (0.35 + 0.75 * (1 - t)), 0), np.where(d > 0.56, STEEL, DARK))
    # Glowing crack along the blade with short branches.
    zig = mid + 0.28 * (np.abs((y * 0.55) % 2 - 1) * 2 - 1)
    crack = 0.36 * (1 - smooth(0.55, 0.8, t))
    line = np.abs(u - zig) < crack
    for base, side in ((6, -1), (9.5, 1), (13, -1), (16.5, 1)):
        run = (u - zig) * side
        line |= (run > 0) & (run < 1.0) & (np.abs(y - base - run * 0.9) < 0.24 * (1.15 - run))
    line &= inside & (y > 1.5) & (t < 0.8)
    glow[line] = 1

    # Grip with a spiral wrap.
    radius = 0.95 + 0.13 * np.sin((y + u * 0.6) * 4.2)
    g = np.where((y > -10.5) & (y < -1), np.sqrt(np.clip(radius ** 2 - u ** 2, 0, None)), 0)
    add(g, np.where(np.sin((y + u * 0.6) * 4.2) > -0.35, GRIP, DARK))

    # Horns of the guard and claws of the pommel.
    for s in (-1, 1):
        add(r.tube((s * 1.0, -1.2), (s * 6.2, -3.0), (s * 6.6, 3.8), 1.35, 0.22), BONE)
        add(r.tube((s * 1.2, -1.8), (s * 3.6, -2.6), (s * 4.0, -5.4), 0.8, 0.2), BONE)
        add(r.tube((s * 0.4, -10.4), (s * 2.4, -11.0), (s * 1.0, -12.9), 0.7, 0.2), BONE)

    # Pommel gem.
    gem = 1.35 ** 2 - u ** 2 - (y + 10.9) ** 2
    add(np.where(gem > 0, np.sqrt(np.clip(gem, 0, None)), 0), DARK)
    glow[(u ** 2 + (y + 10.9) ** 2 < 0.62) & (mat == DARK)] = 1

    # Wither skull in the middle of the guard.
    cranium = 1 - (u / 2.35) ** 2 - ((y + 0.6) / 2.0) ** 2
    jaw = 1 - (np.abs(u) / 1.45) ** 4 - ((y + 2.5) / 1.15) ** 4
    add(np.maximum(2.4 * np.clip(cranium, 0, None) ** 0.35, 2.0 * np.clip(jaw, 0, None) ** 0.3), BONE)
    face = (cranium > 0) | (jaw > 0)
    eyes = ((np.abs(u) - 1.02) / 0.62) ** 2 + ((y + 0.85 - (np.abs(u) - 1) * 0.45) / 0.48) ** 2 < 1
    nose = (np.abs(u) < 0.32 * (-1.35 - y) / 0.6) & (y > -1.95) & (y < -1.35)
    teeth = face & (y < -2.45) & (y > -3.3) & (np.abs((np.abs(u) + 0.3) % 0.6 - 0.3) < 0.09)
    mouth = face & (np.abs(y + 2.4) < 0.1) & (np.abs(u) < 1.2)
    for hole, depth in ((eyes, 0.6), (nose, 0.5), (teeth | mouth, 0.3)):
        h[hole] -= depth
        mat[hole] = DARK
    glow[eyes] = 1
    return r


if __name__ == "__main__":
    export("wither_blade", sculpt(), PALETTE, display())
