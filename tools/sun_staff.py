"""Builds the Staff of the Sun: a dark shaft wound with gold, dragon-like horns and a blazing sun between them.

The staff is held with both hands, so its hand transforms are solved here from the place of the two fists. The numbers
that the client code needs for the arms (StaffPose, StaffArms) are printed at the end.
Run from the project root: python tools/sun_staff.py (needs numpy and Pillow)
"""
import numpy as np
from PIL import Image

from sword3d import ASSETS, Palette, Relief, display, export, smooth

GOLD, DARK, HORN, IVORY, GRIP = range(5)
PALETTE = Palette(
    materials=[((206, 146, 40), 110), ((44, 36, 40), 60), ((82, 66, 62), 45), ((222, 198, 150), 55), ((96, 34, 20), 30)],
    glow=(255, 150, 20), core=(255, 246, 190), halo=(130, 62, 6))

SUN = 20.6         # height of the sun's center
CENTER = 8.0       # center of the model in every axis


def sculpt():
    r = Relief(DARK)
    u, y, glow, add = r.u, r.y, r.glow, r.add
    side = np.abs(u)

    # Shaft with a golden vine around it, thicker towards the head.
    radius = 0.82 + 0.2 * smooth(2, 14, y)
    shaft = np.where((y > -11) & (y < 15.5), np.sqrt(np.clip(radius ** 2 - u ** 2, 0, None)), 0)
    add(shaft, DARK)
    vine = (shaft > 0) & (np.abs((y * 0.42 + u * 0.55) % 2 - 1) < 0.2) & (y > 4) & (y < 13)
    add(np.where(vine, shaft + 0.28, 0), GOLD)

    # Two leather grips, one for each hand, between golden rings.
    wave = np.sin((y + u * 0.6) * 4.2)
    wrap = np.sqrt(np.clip((1.0 + 0.1 * wave) ** 2 - u ** 2, 0, None))
    add(np.where(((y > -8.6) & (y < -4.2)) | ((y > -1.4) & (y < 3.0)), wrap, 0), GRIP)
    for ring in (-9.0, -3.8, -1.8, 3.4, 13.2):
        size = 1.35 if ring < 10 else 1.7
        add(np.where(np.abs(y - ring) < 0.5, np.sqrt(np.clip(size ** 2 - u ** 2, 0, None)), 0), GOLD)

    # Golden spike at the foot, with an ember above it.
    foot = np.clip((y + 12.9) / 3.2, 0, 1)
    add(np.where((y < -9.4) & (side < 1.25 * foot), 0.2 + 1.1 * foot * (1 - side / np.maximum(1.25 * foot, 1e-3)), 0), GOLD)

    # Rays, long and short by turns; the ones under the sun hide behind the horns.
    x, z = u, y - SUN
    dist = np.hypot(x, z)
    angle = np.arctan2(x, z)
    for i in range(16):
        off = (angle - i * np.pi / 8 + np.pi) % (2 * np.pi) - np.pi
        reach = (8.4 if i % 2 == 0 else 6.5) if abs(i - 8) > 2 else 5.4
        along = np.clip((reach - dist) / (reach - 3.6), 0, 1)
        half = 0.95 * along
        across = np.abs(dist * np.sin(off))
        ray = (np.cos(off) > 0) & (dist > 3) & (across < half)
        add(np.where(ray, 0.25 + 0.75 * along * (1 - across / np.maximum(half, 1e-3)), 0), GOLD)

    # Horns cradle the sun: dark at the root, ivory at the tip.
    for s in (-1, 1):
        tip = side + (y - 14) * 0.5 + 0.3 * np.sin(side * 5) > 8.6
        add(r.tube((s * 0.6, 14.0), (s * 9.2, 13.6), (s * 7.0, 23.6), 1.45, 0.2), np.where(tip, IVORY, HORN))
        add(r.tube((s * 0.8, 13.6), (s * 3.6, 13.0), (s * 4.2, 9.8), 0.8, 0.18), HORN)

    # The sun: a burning disc in a golden rim. Glowing parts are flat, because the game darkens the sides of every step.
    rim = np.where(np.abs(dist - 3.75) < 0.75, 1.0 + np.sqrt(np.clip(0.75 ** 2 - (dist - 3.75) ** 2, 0, None)), 0)
    add(rim, GOLD)
    ball = (dist < 3.15) & (rim < 1.35)
    add(np.where(ball, 1.35, 0), GOLD)
    # Fiery swirls: the weaker the glow, the closer it is to orange.
    swirl = np.sin(angle * 5 + dist * 2.6) * np.sin(angle * 3 - dist * 1.7)
    glow[ball] = np.clip(1.02 - 0.09 * dist + 0.13 * swirl, 0.55, 1)[ball]

    # Ember in the collar and in the foot.
    for ey, size, height in ((14.6, 0.95, 1.8), (-10.0, 0.6, 1.5)):
        gem = r.ball(0, ey, size)
        add(np.where(gem > 0, height, 0), GOLD)
        glow[(gem > 0) & (dist > 4.5)] = 1
    return r


def beam_texture():
    """Pale streaks of light that repeat seamlessly in both directions; the renderer gives them their color."""
    x, y = np.meshgrid(np.arange(16) * 2 * np.pi / 16, np.arange(64) * 2 * np.pi / 64)
    streaks = np.sin(x * 3 + np.sin(y) * 1.5) + np.sin(x * 5 - np.sin(y * 2) + 1) + 0.6 * np.sin(y * 3 + x)
    light = 226 + 29 * np.clip(streaks / 2, -1, 1)
    path = ASSETS / "textures/entity/sun_beam.png"
    path.parent.mkdir(exist_ok=True)
    Image.fromarray(np.dstack([light] * 3).astype(np.uint8)).save(path, optimize=True)


# --- Holding the staff with both hands -------------------------------------------------------------------------------

def rot(axis, a):
    c, s = np.cos(a), np.sin(a)
    m = {"x": [[1, 0, 0], [0, c, -s], [0, s, c]], "y": [[c, 0, s], [0, 1, 0], [-s, 0, c]], "z": [[c, -s, 0], [s, c, 0], [0, 0, 1]]}
    return np.array(m[axis])


def unit(v):
    return np.asarray(v, float) / np.linalg.norm(v)


def facing(axis, front):
    """Rotation that stands the staff along the axis and turns its flat side to the front."""
    up = unit(axis)
    z = unit(np.asarray(front, float) - np.dot(front, up) * up)
    return np.column_stack([np.cross(up, z), up, z])


def transform(space, origin, grip_at, axis, front, scale, grip):
    """Display transform that puts the staff's grip (height in the model) at the given place of the parent space.

    space, origin: rotation and place of the hand in the parent space; all lengths are in 1/16 of a block.
    """
    r = space.T @ facing(axis, front)
    t = space.T @ (np.asarray(grip_at, float) - origin) - r @ np.array([0, grip - CENTER, 0]) * scale
    # The game applies the angles as X * Y * Z.
    angles = [np.arctan2(-r[1, 2], r[2, 2]), np.arcsin(np.clip(r[0, 2], -1, 1)), np.arctan2(-r[0, 1], r[0, 0])]
    assert np.allclose(rot("x", angles[0]) @ rot("y", angles[1]) @ rot("z", angles[2]), r)
    assert np.abs(t).max() < 80, "the game clamps longer translations"
    return {"rotation": [round(float(v), 2) for v in np.degrees(angles)], "translation": [round(float(v), 3) for v in t],
            "scale": [scale] * 3}


FIST = 8.6         # distance from the shoulder down to the fist
UPPER, LOWER = 0.8, -6.4   # heights of the two grips on the staff
GAP = UPPER - LOWER

# Third person, in the space of the player model: x to its left, y down, z back; 1/16 of a block.
SCALE_3 = 0.74
SHOULDER = np.array([-5.0, 2.0, 0.0])
# The staff stands upright, only leaning a little forward to keep its head off the face.
AXIS_3 = unit((-0.04, -1.0, -0.16))
SIDE_3 = -1.9      # how far to the side of the main hand the staff stands


def fists():
    """Places of the lower (main) and the upper fist: on the staff, and each at arm's length from its shoulder."""
    reach = np.hypot(1.0, FIST) ** 2
    up = AXIS_3 * GAP * SCALE_3

    def miss(v):
        low = np.array([SIDE_3, *v])
        return np.array([np.sum((low - SHOULDER) ** 2) - reach, np.sum((low + up - SHOULDER * (-1, 1, 1)) ** 2) - reach])

    v = np.array([8.0, -5.0])
    for _ in range(30):
        slope = np.column_stack([(miss(v + d) - miss(v - d)) / 2e-4 for d in np.eye(2) * 1e-4])
        v = v - np.linalg.solve(slope, miss(v))
    assert np.abs(miss(v)).max() < 1e-6
    low = np.array([SIDE_3, *v])
    return low, low + up


def arm(way, inner):
    """Angles (x, y) of an arm whose fist lies in the given direction from the shoulder; inner: sideways offset of the fist."""
    target = unit(way) * np.hypot(inner, FIST)
    pitch = -np.arccos(target[1] / FIST)
    yaw = np.arctan2(target[0], target[2]) - np.arctan2(inner, FIST * np.sin(pitch))
    return pitch, (yaw + np.pi) % (2 * np.pi) - np.pi


def third_person():
    low, high = fists()
    main, other = arm(low - SHOULDER, -1.0), arm(high - SHOULDER * (-1, 1, 1), 1.0)
    space = rot("y", main[1]) @ rot("x", main[0])
    lower = SHOULDER + space @ (-1.0, FIST, 0)
    upper = SHOULDER * (-1, 1, 1) + rot("y", other[1]) @ rot("x", other[0]) @ (1.0, FIST, 0)
    # What ItemInHandLayer does before the display transform.
    hand = space @ rot("x", -np.pi / 2) @ rot("y", np.pi)
    origin = SHOULDER + hand @ (1.0, 2.0, -10.0)
    t = transform(hand, origin, lower, upper - lower, (0, 0, 1), SCALE_3, LOWER)
    return t, main, other, np.linalg.norm(upper - lower) / SCALE_3


# First person, in the space of the camera: x right, y up, z back; blocks.
SCALE_1 = 0.5
HAND_1 = np.array([0.56, -0.52, -0.72])
LOWER_1, AXIS_1 = np.array([0.47, -0.52, -0.92]), unit((0.03, 1.0, -0.10))
MAIN_FROM, OTHER_FROM = np.array([0.85, -1.20, -0.45]), np.array([0.05, -1.20, -0.50])


def first_person():
    upper = LOWER_1 + AXIS_1 * GAP * SCALE_1 / 16
    t = transform(np.eye(3), HAND_1 * 16, upper * 16, AXIS_1, (0, 0, 1), SCALE_1, UPPER)
    # Places relative to the hand, and where the arms point.
    return t, (upper - HAND_1, unit(upper - MAIN_FROM)), (LOWER_1 - HAND_1, unit(LOWER_1 - OTHER_FROM))


def transforms():
    shown = display()
    third, first = third_person()[0], first_person()[0]
    # Left hand transforms are left out: the game mirrors the right ones by itself.
    return {"thirdperson_righthand": third, "firstperson_righthand": first, **{k: shown[k] for k in ("gui", "ground", "fixed")}}


if __name__ == "__main__":
    export("sun_staff", sculpt(), PALETTE, transforms())
    beam_texture()
    _, main, other, gap = third_person()
    print("StaffPose: main arm x, y =", np.round(main, 3), "other arm x, y =", np.round(other, 3), "gap between hands", round(gap, 2))
    _, main, other = first_person()
    print("StaffArms: main hand", np.round(main[0], 3), "way", np.round(main[1], 3))
    print("StaffArms: other hand", np.round(other[0], 3), "way", np.round(other[1], 3))
