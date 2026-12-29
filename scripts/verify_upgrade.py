#!/usr/bin/env python3
"""Signed APK smoke test for a fresh disposable Android emulator only."""
import argparse
import re
import subprocess
import time
import xml.etree.ElementTree as ET

PACKAGE = "app.daystride"


def adb(*args):
    return subprocess.run(["adb", *args], check=True, stdout=subprocess.PIPE,
                          stderr=subprocess.STDOUT, text=True, timeout=90).stdout.strip()


def ui(label, timeout=45):
    deadline = time.monotonic() + timeout
    while time.monotonic() < deadline:
        try:
            adb("shell", "uiautomator", "dump", "/sdcard/daystride-smoke.xml")
            root = ET.fromstring(adb("exec-out", "cat", "/sdcard/daystride-smoke.xml"))
            for node in root.iter("node"):
                if label in (node.get("text"), node.get("content-desc")):
                    return tuple(map(int, re.findall(r"\d+", node.get("bounds"))))
        except (ET.ParseError, subprocess.CalledProcessError):
            pass
        time.sleep(0.4)
    raise AssertionError(f"Timed out waiting for {label!r}")


def launch():
    adb("shell", "am", "start", "-W", "-n", PACKAGE + "/.MainActivity")
    ui("Calories left")


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("candidate")
    parser.add_argument("version")
    parser.add_argument("--previous")
    args = parser.parse_args()
    if adb("shell", "getprop", "ro.kernel.qemu") != "1" and adb("shell", "getprop", "ro.boot.qemu") != "1":
        raise SystemExit("Use a disposable emulator.")
    if "package:" + PACKAGE in adb("shell", "pm", "list", "packages", PACKAGE).splitlines():
        raise SystemExit("Expected a fresh emulator without Daystride installed.")
    adb("shell", "wm", "size", "1080x2400")
    adb("shell", "wm", "density", "420")
    adb("shell", "input", "keyevent", "KEYCODE_WAKEUP")
    adb("shell", "wm", "dismiss-keyguard")
    adb("install", "--no-incremental", args.previous or args.candidate)
    launch()
    ui("0 ml")
    x1, y1, x2, y2 = ui("Add 250 ml of water")
    adb("shell", "input", "tap", str((x1 + x2) // 2), str((y1 + y2) // 2))
    ui("250 ml")
    adb("shell", "am", "force-stop", PACKAGE)
    if args.previous:
        adb("install", "--no-incremental", "-r", args.candidate)
    launch()
    ui("250 ml")
    assert "versionName=" + args.version in adb("shell", "dumpsys", "package", PACKAGE).split(), "Wrong version"
    print("Verified signed upgrade and preserved hydration entry." if args.previous else
          "Verified first signed installation and persistence across process restart.")


if __name__ == "__main__":
    main()
