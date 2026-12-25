"""Fill in catalog.json from a release APK.

    python update_catalog.py path/to/app.apk [--url https://link/to/app.apk]

Reads the package name and versionCode from the APK, finds that app in catalog.json, and sets its
versionCode, size and sha256. --url also changes the link; it is required for an app not listed yet.
"""
import argparse
import hashlib
import json
import os
import re
import subprocess
import sys
from pathlib import Path

CATALOG = Path(__file__).with_name("catalog.json")


def badging(apk):
    sdk = Path(os.environ.get("ANDROID_HOME") or Path(os.environ.get("LOCALAPPDATA", "")) / "Android/Sdk")
    tools = sorted(sdk.glob("build-tools/*/aapt2*"))
    if not tools:
        sys.exit(f"aapt2 not found under {sdk}. Set ANDROID_HOME to your Android SDK folder.")
    run = subprocess.run([str(tools[-1]), "dump", "badging", str(apk)], capture_output=True, encoding="utf-8")
    if run.returncode:
        sys.exit(f"Can't read {apk}: {run.stderr.strip()}")
    return run.stdout


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("apk", type=Path)
    parser.add_argument("--url")
    args = parser.parse_args()
    if args.url and not args.url.startswith("https://"):
        sys.exit("--url must start with https://")
    if not args.apk.is_file():
        sys.exit(f"No such file: {args.apk}")

    info = badging(args.apk)
    package, version = re.search(r"^package: name='([^']+)' versionCode='(\d+)'", info, re.M).groups()
    catalog = json.loads(CATALOG.read_text(encoding="utf-8"))
    app = next((a for a in catalog["apps"] if a["packageName"] == package), None)
    if app is None:
        if not args.url:
            sys.exit(f"{package} is not in catalog.json yet. Add --url with its APK link.")
        label = re.search(r"^application-label:'(.*)'", info, re.M)
        app = {"name": label.group(1) if label else package, "packageName": package, "versionCode": 0,
               "description": "", "category": "", "size": 0, "apkUrl": "", "sha256": ""}
        catalog["apps"].append(app)
        print("Added a new app. Write its description and category in catalog.json.")

    data = args.apk.read_bytes()
    sha256 = hashlib.sha256(data).hexdigest()
    if app["sha256"] not in ("", sha256) and int(version) <= app["versionCode"]:
        print(f"WARNING: the APK changed but versionCode is still {version}. "
              "Phones that have the app will not be offered this update.")
    app.update(versionCode=int(version), size=len(data), sha256=sha256)
    if args.url:
        app["apkUrl"] = args.url
    CATALOG.write_text(json.dumps(catalog, indent=2, ensure_ascii=False) + "\n", encoding="utf-8", newline="\n")
    print(f"{app['name']}: versionCode {version}, {len(data)} bytes, sha256 {sha256}\nLink: {app['apkUrl']}")


if __name__ == "__main__":
    main()
