"""Create two matched brushes for comparing line stabilization on a tablet."""

import plistlib
import runpy
import sys
import uuid
from pathlib import Path
from zipfile import ZIP_DEFLATED, ZipFile

from PIL import Image, ImageDraw


def make_set(target):
    helpers = runpy.run_path(str(Path(__file__).with_name("make-artist-brushes.py")))
    tip = Image.new("L", (384, 384))
    ImageDraw.Draw(tip).ellipse((24, 24, 359, 359), fill=255)
    shape = helpers["png"](tip)
    presets = {
        "Contour A - Light": (0.12, 0.0),
        "Contour B - Steady": (0.35, 0.22),
    }
    ids = {
        title: str(uuid.uuid5(uuid.NAMESPACE_URL, f"artist-lab/contour/{title}")).upper()
        for title in presets
    }
    with ZipFile(target, "x", compression=ZIP_DEFLATED) as output:
        output.writestr("brushset.plist", plistlib.dumps({
            "name": "Artist Lab - Line Study",
            "brushes": list(ids.values()),
        }, fmt=plistlib.FMT_BINARY))
        for title, (streamline, stabilization) in presets.items():
            archive = plistlib.loads(helpers["archive"](title, 0.03, 0.09, 1.0, 1))
            archive["$objects"][1].update({
                "plotSmoothing": streamline,
                "plotMovingAverageStabilization": stabilization,
                "plotFFTSmoothingAmount": 0.0,
                "dynamicsPressureSize": 0.65,
                "dynamicsPressureOpacity": 0.0,
            })
            output.writestr(f"{ids[title]}/Brush.archive", plistlib.dumps(archive, fmt=plistlib.FMT_BINARY))
            output.writestr(f"{ids[title]}/Shape.png", shape)


if __name__ == "__main__":
    make_set(Path(sys.argv[1]))
