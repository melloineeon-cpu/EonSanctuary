"""Operate only the dedicated local test emulator."""

import re
import struct
import subprocess
import sys
import time
import xml.etree.ElementTree as ET
from pathlib import Path


ADB = Path(__file__).parent / ".tools/android-sdk/platform-tools/adb.exe"
TARGET = "emulator-5574"


def adb(*args, quiet=False):
    return subprocess.check_output([ADB, "-s", TARGET, *args], timeout=15, stderr=subprocess.DEVNULL if quiet else None)


def ui():
    last_error = None
    for _ in range(3):
        try:
            response = adb("shell", "uiautomator", "dump", "/sdcard/artist-ui.xml")
            if b"dumped to:" not in response:
                raise ET.ParseError("Android did not produce a fresh view hierarchy")
            return list(ET.fromstring(adb("shell", "cat", "/sdcard/artist-ui.xml")).iter("node"))
        except (ET.ParseError, subprocess.SubprocessError) as error:
            last_error = error
            time.sleep(0.5)
    raise RuntimeError("Unable to inspect the Android screen") from last_error


def tap(label, index=0):
    found = [n for n in ui() if label in (n.get("text"), n.get("content-desc"))]
    if len(found) <= index:
        raise ValueError(f"Could not see {label!r} at index {index}")
    left, top, right, bottom = map(int, re.findall(r"\d+", found[index].get("bounds", "")))
    adb("shell", "input", "tap", str((left + right) // 2), str((top + bottom) // 2))
    time.sleep(0.35)


def test_dense_strokes():
    def pixels():
        raw = adb("exec-out", "screencap")
        width, height, color = struct.unpack("<III", raw[:12])
        offset = len(raw) - width * height * 4
        if (width, height, color) != (1080, 2400, 1) or offset not in (12, 16):
            raise RuntimeError("Unexpected emulator display dimensions")
        return memoryview(raw)[offset:]

    before = pixels()
    for y in range(1080, 1290, 37):
        adb("shell", "input", "swipe", "300", str(y), "790", str(y + 40), "420")
    time.sleep(1)
    after = pixels()
    indices = ((y * 1080 + x) * 4 for y in range(1020, 1340) for x in range(290, 805))
    darkened = sum(sum(before[i:i+3]) > 710 and sum(after[i:i+3]) < 675 for i in indices)
    if darkened <= 100:
        raise RuntimeError(f"The imported brush did not leave a visible stroke ({darkened} pixels)")
    print(f"Six brush passes produced {darkened} visible darkened pixels.")


if __name__ == "__main__":
    if b"Artist_Lab_API36" not in adb("emu", "avd", "name"):
        raise RuntimeError("Unexpected ADB target")
    args = iter(sys.argv[1:])
    for action in args:
        if action == "show":
            for node in ui():
                if node.get("text") or node.get("content-desc"):
                    print(node.get("text"), node.get("content-desc"), node.get("bounds"), sep=" | ")
        elif action == "tap":
            tap(next(args))
        elif action == "tap-index":
            tap(next(args), int(next(args)))
        elif action == "wait":
            time.sleep(float(next(args)))
        elif action == "dense-strokes":
            test_dense_strokes()
        elif action == "adb":
            sys.stdout.buffer.write(adb(*args))
            break
        else:
            raise ValueError(f"Unknown action {action!r}")
