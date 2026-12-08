"""Build an original, reproducible ProCraft stroke and stamp test set."""

import io
import math
import plistlib
import random
import sys
import uuid
from pathlib import Path
from zipfile import ZipFile

from PIL import Image, ImageChops, ImageDraw, ImageFilter


SIDE = 1024
SET_NAME = "Artist Lab - Stamps and Textures"


def blank():
    return Image.new("L", (SIDE, SIDE))


def moon():
    rnd = random.Random(105)
    outline = blank()
    ImageDraw.Draw(outline).ellipse((85, 85, 939, 939), fill=255)
    surface = Image.new("L", outline.size, 240)
    draw = ImageDraw.Draw(surface)
    for _ in range(230):
        x, y = rnd.randrange(90, 935), rnd.randrange(90, 935)
        s = rnd.choice((9, 15, 23, 31, 53, 70))
        draw.ellipse((x - s, y - s, x + s, y + s), fill=rnd.randrange(100, 211))
        draw.arc((x - s, y - s, x + s, y + s), 30, 175, fill=255, width=max(s // 7, 1))
    return ImageChops.multiply(outline.filter(ImageFilter.GaussianBlur(1.4)), surface.filter(ImageFilter.GaussianBlur(2.5)))


def pine():
    rnd = random.Random(161)
    img = blank()
    draw = ImageDraw.Draw(img)
    draw.polygon([(502, 80), (520, 80), (540, 943), (477, 943)], fill=240)
    for y in range(152, 825, 24):
        spread = 24 + (y - 145) * 0.49
        for side in (-1, 1):
            tip = (512 + side * spread * rnd.uniform(0.7, 1.05), y + rnd.randint(0, 54))
            draw.line([(512, y - 65), tip], fill=244, width=rnd.randint(13, 23))
            for index in range(1, 20):
                f = index / 20
                x = 512 + (tip[0] - 512) * f
                py = (y - 65) + (tip[1] - (y - 65)) * f
                draw.line([(x, py), (x + side * spread * 0.13, py + rnd.randrange(9, 38))], fill=rnd.randrange(168, 256), width=rnd.randrange(5, 14))
    return img.filter(ImageFilter.GaussianBlur(1.2))


def curve(a, b, c, steps=20):
    points = []
    for k in range(steps + 1):
        t = k / steps
        u = 1 - t
        points.append(tuple(u * u * a[i] + 2 * u * t * b[i] + t * t * c[i] for i in (0, 1)))
    return points


def foliage():
    rnd = random.Random(241)
    img = blank()
    draw = ImageDraw.Draw(img)
    for _ in range(96):
        angle = rnd.random() * math.tau
        distance = 400 * rnd.random() ** 0.5
        x, y = 512 + distance * math.cos(angle), 512 + distance * math.sin(angle)
        length = rnd.uniform(23, 105)
        vx, vy = math.cos(angle) * length, math.sin(angle) * length
        a, c = (x - vx / 2, y - vy / 2), (x + vx / 2, y + vy / 2)
        left = curve(a, (x - vy * 0.55, y + vx * 0.55), c, 10)
        right = curve(c, (x + vy * 0.55, y - vx * 0.55), a, 10)
        draw.polygon(left + right, fill=rnd.randrange(106, 248))
        draw.line([a, c], fill=75, width=2)
    return img.filter(ImageFilter.GaussianBlur(0.8))


def hair():
    rnd = random.Random(313)
    img = blank()
    draw = ImageDraw.Draw(img)
    for _ in range(70):
        x = rnd.randint(214, 805)
        points = curve((x, rnd.randint(119, 284)), (x + rnd.randint(-150, 150), 505), (x + rnd.randint(-88, 88), rnd.randint(740, 911)), 28)
        for index, (a, b) in enumerate(zip(points, points[1:])):
            taper = math.sin(math.pi * (index + 1) / len(points)) ** 0.7
            draw.line([a, b], fill=round((100 + x % 152) * taper), width=max(1, round((3 + x % 5) * taper)))
    return img.filter(ImageFilter.GaussianBlur(0.8))


def skin():
    rnd = random.Random(439)
    ink = blank()
    draw = ImageDraw.Draw(ink)
    for radius in range(444, 8, -8):
        shade = round(160 * (1 - (radius / 448) ** 2) ** 2)
        draw.ellipse((512 - radius, 512 - radius, 512 + radius, 512 + radius), fill=shade)
    pores = Image.new("L", ink.size, 225)
    draw = ImageDraw.Draw(pores)
    for _ in range(4300):
        x, y, radius = rnd.randrange(SIDE), rnd.randrange(SIDE), rnd.randint(1, 6)
        draw.ellipse((x - radius, y - radius, x + radius, y + radius), fill=rnd.randrange(68, 187))
    return ImageChops.multiply(ink.filter(ImageFilter.GaussianBlur(6)), pores.filter(ImageFilter.GaussianBlur(0.8)))


def png(im):
    out = io.BytesIO()
    im.save(out, format="PNG", optimize=True)
    return out.getvalue()


def archive(name, spacing, size, opacity, count, rotation=0.0, jitter=0.0):
    uid = plistlib.UID
    klass = {"$classname": "SilicaBrush", "$classes": ["SilicaBrush", "ValkyrieBrush", "NSObject"]}
    fields = {
        "$class": uid(2), "name": uid(3), "authorName": uid(4), "version": 4,
        "maxSize": 4.0, "minSize": 0.08, "paintSize": size, "paintOpacity": opacity,
        "plotSpacing": spacing, "plotSpacingVersion": 1,
        "plotJitter": jitter, "plotJitterLongitudinal": jitter / 2,
        "shapeCount": count / 16, "shapeRotation": rotation, "shapeFilter": True, "shapeFilterMode": 1,
        "shapeInverted": False, "dynamicsPressureSize": 0.22 if spacing < 0.6 else 0.0,
        "dynamicsPressureOpacity": 0.23 if spacing < 0.6 else 0.0,
        "renderingRecursiveMixing": True, "renderingMaxTransfer": False, "renderingModulatedTransfer": False,
    }
    return plistlib.dumps({"$archiver": "NSKeyedArchiver", "$version": 100000, "$top": {"root": uid(1)},
                           "$objects": ["$null", fields, klass, name, "Artist Lab"]}, fmt=plistlib.FMT_BINARY)


def main(target):
    forest = foliage()
    brushes = [
        (moon(), ("Moon - Stamp", 1.0, 0.49, 1.0, 1)),
        (pine(), ("Pine - Stamp", 1.0, 0.49, 1.0, 1)),
        (forest, ("Foliage - Sweep", 0.31, 0.40, 0.78, 1, 0.18, 0.07)),
        (forest, ("Foliage - Dense", 0.055, 0.56, 0.47, 5, 0.32, 0.12)),
        (hair(), ("Hair - Strands", 0.14, 0.30, 0.53, 1, 1.0)),
        (skin(), ("Skin - Pore Texture", 0.075, 0.45, 0.38, 3, 0.30, 0.09)),
    ]
    ids = [str(uuid.uuid5(uuid.NAMESPACE_URL, f"artist-lab/brush/{args[0]}")).upper() for _, args in brushes]
    with ZipFile(target, "w") as zip_file:
        zip_file.writestr("brushset.plist", plistlib.dumps({"name": SET_NAME, "brushes": ids}, fmt=plistlib.FMT_BINARY))
        for ident, (image, args) in zip(ids, brushes):
            zip_file.writestr(f"{ident}/Brush.archive", archive(*args))
            zip_file.writestr(f"{ident}/Shape.png", png(image))
    with ZipFile(target) as zip_file:
        if zip_file.testzip() is not None:
            raise ValueError("Brush set archive is corrupt")
        print(f"{target}: {len(brushes)} original brushes, {target.stat().st_size} bytes")


if __name__ == "__main__":
    main(Path(sys.argv[1]))
