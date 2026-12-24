"""Builds the Lifestealer: a jagged black blade with a red lightning vein, a slit eye and horns with ivory tips.

Run from the project root: python tools/lifestealer.py (needs numpy and Pillow)
"""
import numpy as np

from sword3d import Palette, Relief, display, export, smooth

EDGE, DARK, HORN, IVORY, GRIP, WRAP, PUPIL = range(7)
PALETTE = Palette(
    materials=[((126, 116, 126), 95), ((40, 37, 43), 60), ((78, 68, 76), 45), ((205, 190, 164), 50),
               ((52, 16, 24), 25), ((112, 22, 36), 35), ((14, 4, 8), 0)],
    glow=(196, 10, 32), core=(255, 58, 68), halo=(105, 8, 18))


def sculpt():
    r = Relief(DARK)
    u, y, h, mat, glow, add = r.u, r.y, r.h, r.mat, r.glow, r.add

    # Broad blade, a little wider at the back, with long barbs swept towards the hilt.
    t = np.clip((y - 0.5) / 28.0, 0, 1)
    side = np.abs(u)
    width = np.where(u < 0, 3.0, 3.5) * (1 - t) ** 0.5 * (1 - 0.6 * smooth(0.85, 1, t))
    for sign, base, reach in ((-1, 5.6, 6.3), (-1, 12.6, 5.4), (1, 7.4, 6.0), (1, 14.6, 5.6)):
        # The lower side of a barb is hooked: its tip hangs lower than its root.
        k = (y - base - (reach - side) * 0.42) / 5.2
        barb = (np.sign(u) == sign) & (k > 0) & (k < 1)
        width = np.where(barb, np.maximum(width, width + (reach - width) * np.clip(1 - k, 0, 1) ** 1.5), width)
    d = side / np.maximum(width, 1e-3)
    inside = (d < 1) & (y > 0) & (y < 28.4)
    bevel = np.minimum((1 - d) * 2.4, 1) * 0.75 + (1 - d) * 0.35
    add(np.where(inside, 0.12 + bevel * (0.4 + 0.75 * (1 - t)), 0), np.where((d > 0.6) & ((u < 0) | (d > 0.8)), EDGE, DARK))

    # Lightning running from the eye almost to the tip.
    zig = -0.1 - 0.4 * t + 0.85 * (1 - 0.5 * t) * (np.abs((y * 0.36) % 2 - 1) * 2 - 1)
    glow[inside & (np.abs(u - zig) < 0.56 * (1 - smooth(0.7, 0.93, t))) & (t < 0.9)] = 1

    # Grip wrapped in red leather.
    wave = np.sin((y + u * 0.6) * 4.2)
    radius = 0.95 + 0.13 * wave
    add(np.where((y > -10.5) & (y < -1), np.sqrt(np.clip(radius ** 2 - u ** 2, 0, None)), 0), np.where(wave > 0.1, WRAP, GRIP))

    # Knuckle bone pommel.
    for x, py in ((-1.35, -9.9), (1.35, -9.9), (-1.35, -11.5), (1.35, -11.5)):
        add(r.ball(x, py, 1.35), HORN)
    add(r.ball(0, -10.7, 1.5), HORN)

    # Horns: dark at the root, ivory at the tip.
    for s in (-1, 1):
        tip = side + y * 0.75 + 0.35 * np.sin(side * 5) > 9.0
        add(r.tube((s * 1.6, -0.6), (s * 8.6, -3.4), (s * 9.6, 6.2), 1.65, 0.2), np.where(tip, IVORY, HORN))

    # The eye in the middle of the guard, set in a dark socket.
    add(np.clip(r.ball(0, 0, 3.1) * 0.72, 0, 1.95), HORN)
    dist = np.hypot(u, y)
    eye = dist < 2.35
    h[eye] = 1.5 + r.ball(0, 0, 2.4)[eye] * 0.36
    glow[eye] = 1
    slit = np.abs(u) < 0.52 * np.sqrt(np.clip(1 - (y / 2.0) ** 2, 0, None))
    h[slit] -= 0.35
    mat[slit] = PUPIL
    glow[slit] = 0
    return r


if __name__ == "__main__":
    export("lifestealer", sculpt(), PALETTE, display())
