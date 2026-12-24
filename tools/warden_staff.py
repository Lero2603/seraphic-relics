"""Builds the Staff of the Warden: a sculk shaft, a ribcage of bone around a glowing heart and two warden tendrils.

The grips are at the same heights as on the Staff of the Sun, so both staffs share the hand transforms and the poses
of the client code (StaffPose, StaffArms). Run from the project root: python tools/warden_staff.py
"""
import numpy as np

from sun_staff import transforms
from sword3d import Palette, Relief, blur, export, smooth

SCULK, FLESH, BONE, GRIP, TENDRIL = range(5)
PALETTE = Palette(
    materials=[((17, 32, 42), 45), ((6, 74, 90), 40), ((206, 210, 166), 40), ((20, 58, 70), 25), ((10, 122, 136), 50)],
    glow=(14, 150, 162), core=(168, 255, 246), halo=(4, 74, 84))

HEART = 19.4       # height of the heart's center


def sculpt():
    r = Relief(SCULK)
    u, y, glow, add = r.u, r.y, r.glow, r.add
    side = np.abs(u)
    noise = blur(np.random.default_rng(11).normal(size=u.shape), 3)
    noise /= noise.std()

    def rod(radius):
        return np.sqrt(np.clip(radius ** 2 - u ** 2, 0, None))

    # Knotted shaft overgrown with sculk, thicker towards the head.
    radius = 0.84 + 0.25 * smooth(3, 14, y) + 0.07 * np.sin(y * 2.3)
    shaft = np.where((y > -11) & (y < 14.5), rod(radius), 0)
    add(shaft, np.where(noise > 0.5, FLESH, SCULK))
    # A glowing vein climbs from the upper grip to the heart.
    vein = (np.abs(u - 0.5 * np.sin(y * 1.25)) < 0.24) & (y > 4.4) & (y < 12.4)
    add(np.where(vein, 1.2, 0), TENDRIL)
    glow[vein] = 0.8

    # Two grips, one for each hand, between rings of bone.
    wrap = rod(1.0 + 0.1 * np.sin((y - u * 0.6) * 4.2))
    add(np.where(((y > -8.6) & (y < -4.2)) | ((y > -1.4) & (y < 3.0)), wrap, 0), GRIP)
    for ring in (-9.0, -3.8, -1.8, 3.4):
        add(np.where(np.abs(y - ring) < 0.42, rod(1.35), 0), BONE)

    # The foot is an echo shard: a dark crystal with a bright edge.
    foot = np.clip((y + 12.9) / 3.2, 0, 1)
    add(np.where((y < -9.4) & (side < 1.3 * foot), 0.3 + 1.1 * foot * (1 - side / np.maximum(1.3 * foot, 1e-3)), 0), FLESH)
    shard = (y < -9.8) & (y > -12.2) & (np.abs(u) < 0.42 * foot)
    add(np.where(shard, 1.5, 0), TENDRIL)
    glow[shard] = 0.9

    # Collar of teeth, like the rim of a sculk catalyst.
    add(np.where(np.abs(y - 13.2) < 1.0, rod(2.1), 0), SCULK)
    for x in (-1.7, 0.0, 1.7):
        width = 0.75 * np.clip((15.4 - y) / 2.6, 0, 1)
        tooth = (np.abs(u - x) < width) & (y > 12.6)
        add(np.where(tooth, 2.1 - 0.25 * abs(x), 0), BONE)

    # Dark flesh behind the ribs, and the arms that close around it.
    chest = np.clip(1 - (u / 4.6) ** 2 - ((y - HEART) / 5.4) ** 2, 0, 1)
    add(np.where(chest > 0, 0.35 + 0.35 * chest, 0), np.where(noise > 0.7, FLESH, SCULK))
    for s in (-1, 1):
        add(r.tube((s * 1.0, 13.4), (s * 7.6, 14.6), (s * 5.0, 21.0), 1.4, 1.15), SCULK)
        add(r.tube((s * 5.0, 21.0), (s * 4.0, 25.0), (s * 1.0, 25.4), 1.2, 0.9), SCULK)
        # Tendrils: a thick stem that bends up, with prongs on its outer side.
        add(r.tube((s * 4.2, 22.8), (s * 9.4, 22.4), (s * 9.2, 28.4), 1.15, 0.45), TENDRIL)
        add(r.tube((s * 7.4, 23.4), (s * 9.6, 22.6), (s * 11.4, 23.6), 0.7, 0.35), TENDRIL)
        add(r.tube((s * 8.6, 25.2), (s * 10.6, 25.0), (s * 11.8, 26.4), 0.65, 0.35), TENDRIL)
        add(r.tube((s * 8.6, 25.6), (s * 7.4, 26.4), (s * 7.0, 28.0), 0.6, 0.35), TENDRIL)
        for x, tip in ((9.2, 28.2), (11.3, 23.5), (11.7, 26.2), (7.0, 27.8)):
            spot = np.maximum(np.abs(u - s * x), np.abs(y - tip)) < 0.55
            add(np.where(spot, 0.85, 0), TENDRIL)
            glow[spot] = 0.95

    # The heart: a flat glow, because the game darkens the sides of every step.
    dist = np.hypot(u / 2.5, (y - HEART) / 3.5)
    heart = dist < 1
    add(np.where(heart, 1.05, 0), TENDRIL)
    glow[heart] = np.clip(1.08 - 0.42 * dist + 0.05 * noise, 0.5, 1)[heart]

    # Ribs reach over the heart and leave a gap in the middle.
    for s in (-1, 1):
        for height, reach in ((22.3, 1.3), (19.7, 0.85), (17.1, 1.3)):
            add(1.15 * np.sign(r.tube((s * 5.4, height + 0.5), (s * 3.4, height + 1.0), (s * reach, height - 0.7), 0.78, 0.4))
                + r.tube((s * 5.4, height + 0.5), (s * 3.4, height + 1.0), (s * reach, height - 0.7), 0.78, 0.4), BONE)
    return r


def shown():
    # The tendrils are wide: in a slot the staff is smaller and moved off the corner, or the game cuts them.
    t = transforms()
    return {**t, "gui": {**t["gui"], "translation": [-1.4, -1.4, 0], "scale": [0.43] * 3}}


if __name__ == "__main__":
    export("warden_staff", sculpt(), PALETTE, shown())
