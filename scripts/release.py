"""Prepare or validate the Bracket release relative to the PR base."""

import argparse
from pathlib import Path
import re
import subprocess


def git(*args):
    return subprocess.check_output(["git", *args], text=True).strip()


def parse(version):
    if not re.fullmatch(r"(?:0|[1-9][0-9]*)(?:\.(?:0|[1-9][0-9]*)){2}", version):
        raise SystemExit(f"Invalid release version: {version!r}. Expected major.minor.patch.")
    return tuple(map(int, version.split(".")))


parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument("--base", default="origin/master")
parser.add_argument("--check", action="store_true")
parser.add_argument("version", nargs="?")
args = parser.parse_args()

manifest = Path("VERSION")
if git("ls-tree", "--name-only", args.base, "VERSION"):
    previous = git("show", f"{args.base}:VERSION")
else:
    previous = "0.0.0"  # The first release introduces VERSION.
major, minor, patch = parse(previous)
default = f"{major}.{minor}.{patch + 1}" if previous != "0.0.0" else "0.1.0"
version = manifest.read_text().strip() if args.check else (args.version or default)
if parse(version) <= parse(previous):
    raise SystemExit(f"Version must exceed {previous}. Run make release-prepare for {default}.")
if git("tag", "--list", "v" + version):
    raise SystemExit(f"v{version} already exists.")


def sync(path, content):
    if path.exists() and path.read_text() == content:
        return
    if args.check:
        raise SystemExit(f"{path} is stale. Run make release-prepare VERSION={version}.")
    path.write_text(content)


sync(manifest, version + "\n")
for path in [Path("README.md"), *Path("docs/src/content/docs").rglob("*.md*")]:
    text = path.read_text()
    text = re.sub(r"(dev\.bracket:[\w-]+:)[\w.-]*\w", rf"\g<1>{version}", text)
    text = re.sub(r"(\*\*Exact Version\*\* `)[^`]+`", rf"\g<1>{version}`", text)
    sync(path, text)

plist = Path("ios/Info.plist")
sync(plist, re.sub(r"(<key>CFBundleShortVersionString</key><string>)[^<]+",
                   rf"\g<1>{version}", plist.read_text()))
print(f"Bracket {previous} -> {version}")
