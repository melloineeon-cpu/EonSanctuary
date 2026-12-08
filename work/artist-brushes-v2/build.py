"""Turn an original opacity atlas into a ProCraft brushset and a tip contact sheet."""

import plistlib
import random
import runpy
import uuid
from pathlib import Path
from zipfile import ZipFile

from PIL import Image, ImageChops, ImageDraw, ImageFilter, ImageFont, ImageOps


HERE = Path(__file__).resolve().parent
BRUSH_UTILS = runpy.run_path(str(HERE.parent / "make-artist-brushes.py"))
SIDE = 768
SET_NAME = "Artist Lab - Natural Forms"


def fit(mask, scale=0.87):
    edge = round(SIDE * scale)
    picture = ImageOps.contain(mask, (edge, edge), Image.Resampling.LANCZOS)
    result = Image.new("L", (SIDE, SIDE))
    result.paste(picture, ((SIDE - picture.width) // 2, (SIDE - picture.height) // 2))
    return result


def mask_from_cell(atlas, index, gamma, level):
    width, height = atlas.size
    x, y = index % 3, index // 3
    cell = atlas.crop((x * width // 3, y * height // 2, (x + 1) * width // 3, (y + 1) * height // 2))
    mask = cell.point(lambda value: round(255 * min(1.0, max(0.0, (value - 7) / (level - 7))) ** gamma))
    bbox = mask.point(lambda p: 255 if p > 14 else 0).getbbox()
    if bbox is None:
        raise ValueError(f"Atlas cell {index} has no visible shape")
    left, top, right, bottom = bbox
    return mask.crop((max(0, left - 5), max(0, top - 5), min(mask.width, right + 5), min(mask.height, bottom + 5)))


def fine_hair():
    """A comb-shaped tip linked along the direction of the stroke."""
    tip = Image.new("L", (SIDE, SIDE))
    rnd = random.Random(976)
    draw = ImageDraw.Draw(tip)
    for x in sorted(rnd.sample(range(103, 666), 55)):
        half = rnd.randint(38, 102)
        level = rnd.randint(123, 245)
        width = rnd.randint(1, 5)
        bend = rnd.uniform(-4.8, 4.8)
        for y in range(-half, half + 1, 2):
            t = y / half
            opacity = round(level * (1 - t * t) ** 0.75)
            center = x + bend * t * t
            draw.line((center - width / 2, SIDE / 2 + y, center + width / 2, SIDE / 2 + y), fill=opacity, width=2)
    return tip.filter(ImageFilter.GaussianBlur(0.38))


def fine_pores(atlas):
    width, height = atlas.size
    source = atlas.crop((width * 2 // 3, height // 2, width, height))
    # Keep fine local variation and remove the broad lighting baked into the atlas.
    soft = source.filter(ImageFilter.GaussianBlur(4.3))
    dark = ImageChops.subtract(soft, source, scale=0.55)
    bright = ImageChops.subtract(source, soft, scale=1.55)
    detail = ImageChops.add(dark, bright).point(lambda value: min(218, max(0, (value - 2) * 7)))
    feather = ImageOps.invert(Image.radial_gradient("L")).resize(detail.size, Image.Resampling.LANCZOS)
    feather = feather.point(lambda value: round(255 * min(1, max(0, (value - 40) / 125)) ** 1.65))
    return fit(ImageChops.multiply(detail, feather), 0.92)


def make_brush(title, mask, purpose, spacing, size, opacity, count, **fields):
    settings = plistlib.loads(BRUSH_UTILS["archive"](title, spacing, size, opacity, count))
    settings["$objects"][1].update({"maxSize": 4.7}, **fields)
    return title, mask, purpose, plistlib.dumps(settings, fmt=plistlib.FMT_BINARY)


def guide_image(brushes):
    """Display the actual tip masks as colored deposits, without a simulated stroke."""
    ink, page = "#234735", "#F2EEE4"
    canvas = Image.new("RGB", (1480, 1160), page)
    draw = ImageDraw.Draw(canvas)
    fonts = Path("C:/Windows/Fonts")
    heading = ImageFont.truetype(str(fonts / "georgia.ttf"), 66)
    body = ImageFont.truetype(str(fonts / "segoeui.ttf"), 28)
    label = ImageFont.truetype(str(fonts / "segoeuib.ttf"), 28)
    draw.text((61, 49), "Natural Forms", font=heading, fill="#1F2720")
    draw.text((64, 129), "ProCraft Lab  /  8 форм кистей", font=body, fill="#53584E")
    draw.line((64, 184, 1416, 184), fill="#CAC3AE", width=2)
    colors = (ink, "#31483D", "#436346", "#4F6345", "#E3E9EF", "#613E3D", "#613E3D", "#984F3F")
    for i, (title, mask, purpose, _) in enumerate(brushes):
        x, y = 63 + (i % 4) * 345, 220 + (i // 4) * 450
        background = "#202735" if i == 4 else "#FAF7EF"
        draw.rounded_rectangle((x, y, x + 320, y + 328), radius=12, fill=background, outline="#E1D9C8", width=2)
        thumbnail = mask.resize((282, 282), Image.Resampling.LANCZOS)
        canvas.paste(Image.new("RGB", thumbnail.size, colors[i]), (x + 19, y + 22), thumbnail)
        draw.text((x, y + 347), title, font=label, fill="#28342A")
        draw.text((x, y + 386), purpose, font=body, fill="#54574D")
    canvas.save(HERE / "Natural-Forms-Preview.png", optimize=True)


def main():
    with Image.open(HERE / "source-atlas.png") as source:
        atlas = ImageOps.grayscale(source)
    oak, spruce, leaves, moon, lock = [
        fit(mask_from_cell(atlas, index, gamma, level))
        for index, gamma, level in [(0, 0.80, 196), (1, 0.70, 182), (2, 0.86, 202), (3, 0.93, 232), (4, 0.84, 192)]
    ]
    canopy = Image.new("L", (SIDE, SIDE))
    for degrees, scale, xy in [(24, 0.53, (53, 39)), (-46, 0.54, (303, 89)), (87, 0.57, (147, 310))]:
        mosaic = Image.new("L", (SIDE, SIDE))
        side = round(SIDE * scale)
        part = leaves.rotate(degrees, resample=Image.Resampling.BICUBIC).resize((side, side), Image.Resampling.LANCZOS)
        mosaic.paste(part, xy)
        canopy = ImageChops.lighter(canopy, mosaic)
    brushes = [
        make_brush("Oak - Crown Stamp", oak, "Широкая крона", 1.35, 0.46, 1.00, 1),
        make_brush("Spruce - Tree Stamp", spruce, "Хвоя и тонкие ветки", 1.35, 0.46, 1.00, 1),
        make_brush("Leaves - Scatter", leaves, "Редкая листва", 0.38, 0.34, 0.82, 1, shapeScatter=0.65, dynamicsJitterSize=0.27, dynamicsJitterOpacity=0.19),
        make_brush("Canopy - Layered", canopy, "Плотная листва", 0.16, 0.38, 0.68, 2, shapeScatter=0.72, dynamicsJitterSize=0.18, dynamicsJitterOpacity=0.23),
        make_brush("Moon - Crater Stamp", moon, "Кратеры и полутон", 1.35, 0.48, 1.00, 1),
        make_brush("Hair - Lock Stamp", lock, "Отдельный локон", 1.24, 0.42, 0.95, 1),
        make_brush("Hair - Fine Flow", fine_hair(), "Пряди вдоль мазка", 0.044, 0.20, 0.70, 1, shapeRotation=1.0,
                   dynamicsPressureSize=0.71, dynamicsPressureOpacity=0.39, pencilTaperStartLength=0.2,
                   pencilTaperEndLength=0.27, pencilTaperSize=0.6, pencilTaperOpacity=0.62),
        make_brush("Skin - Fine Pores", fine_pores(atlas), "Мягкая микрофактура", 0.16, 0.37, 0.38, 1,
                   shapeScatter=1.0, dynamicsJitterSize=0.21, dynamicsJitterOpacity=0.35, dynamicsPressureOpacity=0.55),
    ]
    ids = [str(uuid.uuid5(uuid.NAMESPACE_URL, f"artist-lab/natural-forms/{row[0]}")).upper() for row in brushes]
    path = HERE / "Artist-Lab-Natural-Forms.brushset"
    with ZipFile(path, "w") as archive:
        archive.writestr("brushset.plist", plistlib.dumps({"name": SET_NAME, "brushes": ids}, fmt=plistlib.FMT_BINARY))
        for ident, (_, mask, _, data) in zip(ids, brushes, strict=True):
            if mask.getextrema()[1] < 32 or mask.getbbox() is None:
                raise ValueError(f"Empty brush mask for {ident}")
            archive.writestr(f"{ident}/Brush.archive", data)
            archive.writestr(f"{ident}/Shape.png", BRUSH_UTILS["png"](mask))
    with ZipFile(path) as archive:
        if archive.testzip() is not None or len(archive.namelist()) != 17:
            raise ValueError("The eight-brush archive is not intact")
    guide_image(brushes)
    print(f"Exported 8 brushes as {path.name} ({path.stat().st_size} bytes)")


if __name__ == "__main__":
    main()
