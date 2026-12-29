#!/usr/bin/env python3
"""Resolve a main version bump, an explicit tag, or a manual retry at main HEAD."""
import argparse
from dataclasses import dataclass
from pathlib import Path
import os
import re
import subprocess
import sys

APP = "app/build.gradle.kts"
N = r"(0|[1-9][0-9]{0,8})"
VERSION = re.compile(rf"{N}\.{N}\.{N}(?:-(alpha|beta|rc)\.{N})?")


def order(name):
    match = VERSION.fullmatch(name)
    if not match:
        raise ValueError(f"Invalid Daystride version {name!r}")
    major, minor, patch, stage, revision = match.groups()
    return int(major), int(minor), int(patch), ["alpha", "beta", "rc", None].index(stage), int(revision or 0)


@dataclass(frozen=True)
class Build:
    name: str
    code: int

    @classmethod
    def parse(cls, source):
        names = re.findall(r'(?m)^\s*versionName\s*=\s*"([^"]+)"\s*$', source)
        codes = re.findall(r"(?m)^\s*versionCode\s*=\s*(\d+)\s*$", source)
        if len(names) != 1 or len(codes) != 1:
            raise ValueError("Expected exactly one versionCode and one versionName")
        order(names[0])
        if not 0 < int(codes[0]) <= 2100000000:
            raise ValueError("Invalid Android versionCode")
        return cls(names[0], int(codes[0]))


def changelog(text, name):
    parts = re.split(r"(?m)^## ", text)
    pattern = rf"\[{re.escape(name)}\](?: - \d{{4}}-\d{{2}}-\d{{2}})?"
    sections = [p.partition("\n")[2].strip() for p in parts[1:] if re.fullmatch(pattern, p.partition("\n")[0].strip())]
    if len(sections) != 1 or not sections[0]:
        raise ValueError(f"Add one nonempty ## [{name}] section to CHANGELOG.md")
    return sections[0]


def resolve(current, before, ref, manual=False):
    if ref.startswith("refs/tags/"):
        if ref != f"refs/tags/v{current.name}":
            raise ValueError("The tag must match versionName")
        return True
    if ref != "refs/heads/main":
        raise ValueError("Only main can publish")
    if manual:
        return True
    if before is None:
        return False
    if current == before:
        return False
    if order(current.name) <= order(before.name) or current.code <= before.code:
        raise ValueError("Increase both versionName and versionCode together")
    return True


def git(*args):
    return subprocess.check_output(["git", *args], text=True).strip()


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--notes-only", action="store_true")
    options = parser.parse_args()
    current = Build.parse(Path(APP).read_text())
    if options.notes_only:
        print(changelog(Path("CHANGELOG.md").read_text(), current.name))
        return
    ref = os.environ["GITHUB_REF"]
    sha = os.environ.get("BEFORE_SHA", "")
    previous = None
    if ref == "refs/heads/main" and sha.strip("0") and os.environ["GITHUB_EVENT_NAME"] == "push":
        if not re.fullmatch("[a-f0-9]{40}", sha):
            raise ValueError("Unexpected previous commit")
        previous = Build.parse(git("show", f"{sha}:{APP}"))
    publish = resolve(current, previous, ref, os.environ["GITHUB_EVENT_NAME"] == "workflow_dispatch")
    tag = "v" + current.name
    if publish:
        if git("rev-parse", "HEAD") != git("rev-parse", "origin/main"):
            raise ValueError("Publish the current main HEAD only")
        changelog(Path("CHANGELOG.md").read_text(), current.name)
        for previous_tag in git("tag", "--list", "v*").splitlines():
            if not VERSION.fullmatch(previous_tag[1:]):
                continue
            if previous_tag == tag:
                if git("rev-list", "-n", "1", tag) != git("rev-parse", "HEAD"):
                    raise ValueError(f"Existing {tag} points at another commit")
                continue
            if order(previous_tag[1:]) >= order(current.name):
                raise ValueError(f"Won't publish a downgrade from {previous_tag}")
            if Build.parse(git("show", f"{previous_tag}:{APP}")).code >= current.code:
                raise ValueError(f"versionCode must increase from {previous_tag}")
    fields = {
        "publish": str(publish).lower(), "tag": tag, "name": current.name, "code": str(current.code),
        "preview": str("-" in current.name).lower(),
    }
    with open(os.environ["GITHUB_OUTPUT"], "a") as output:
        for key, value in fields.items():
            print(f"{key}={value}", file=output)
    print("Publish" if publish else "Checks only", tag)


if __name__ == "__main__":
    try:
        main()
    except ValueError as error:
        sys.exit(str(error))
