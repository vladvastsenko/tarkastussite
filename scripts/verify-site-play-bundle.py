"""Verify the merged manifest and loadable ELF segments of the candidate bundle."""

import os
import re
import struct
import sys
import xml.etree.ElementTree as ET
import zipfile


def require(condition, message):
    if not condition:
        raise SystemExit(message)


def verify_elf(data, name):
    require(data[:6] == b"\x7fELF\x02\x01", f"{name}: expected little-endian ELF64")
    offset = struct.unpack_from("<Q", data, 32)[0]
    entry_size, count = struct.unpack_from("<HH", data, 54)
    require(entry_size >= 56 and offset + entry_size * count <= len(data),
            f"{name}: invalid program header table")
    loads = 0
    for i in range(count):
        kind, _, file_offset, address, _, _, _, alignment = struct.unpack_from(
            "<IIQQQQQQ", data, offset + i * entry_size
        )
        if kind == 1:  # PT_LOAD
            loads += 1
            require(alignment >= 16384 and alignment & (alignment - 1) == 0
                    and (file_offset - address) % 16384 == 0,
                    f"{name}: PT_LOAD does not support 16 KiB pages (p_align={alignment})")
    require(loads, f"{name}: no loadable segment")
    return loads


def main(bundle_path, manifest_path):
    android = "{http://schemas.android.com/apk/res/android}"
    manifest = ET.parse(manifest_path).getroot()
    require(manifest.get("package") == "fi.vladi.tarkastussite", "unexpected package")
    require(manifest.get(android + "versionCode") == os.environ["SITE_CODE"], "unexpected versionCode")
    require(manifest.get(android + "versionName") == os.environ["SITE_VERSION"], "unexpected versionName")
    sdk = manifest.find("uses-sdk")
    require(sdk is not None and sdk.get(android + "minSdkVersion") == "26"
            and sdk.get(android + "targetSdkVersion") == "36", "unexpected SDK levels")
    app = manifest.find("application")
    require(app is not None and app.get(android + "debuggable") != "true", "debuggable build")
    require(app.get(android + "allowBackup") == "false", "Android cloud backup must stay disabled")
    manifest_text = ET.tostring(manifest, encoding="unicode")
    require(not any(term in manifest_text.lower() for term in
                    ("3940256099942544", "firebaseinitprovider", "firebaseauth")),
            "QA Ads IDs or Firebase auth in release manifest")
    ad_ids = [item.get(android + "value") for item in app.findall("meta-data")
              if item.get(android + "name") == "com.google.android.gms.ads.APPLICATION_ID"]
    expected_ads = ([os.environ["SITE_ADMOB_APP_ID"]]
                    if os.environ.get("SITE_SIGN") == "true" else [])
    require(ad_ids == expected_ads, "unexpected manifest Ads app ID")
    permissions = {item.get(android + "name") for item in manifest.findall("uses-permission")}
    require("com.android.vending.BILLING" in permissions, "Play Billing permission missing")

    checked = 0
    paths_by_abi = {}
    with zipfile.ZipFile(bundle_path) as bundle:
        for member in bundle.namelist():
            match = re.fullmatch(r"([^/]+)/lib/([^/]+)/([^/]+\.so)", member)
            if not match:
                continue
            module, abi, lib = match.groups()
            paths_by_abi.setdefault(abi, set()).add((module, lib))
            if abi in {"arm64-v8a", "x86_64"}:
                checked += 1
                print(f"{member}: {verify_elf(bundle.read(member), member)} aligned PT_LOAD segments")
    require(checked and "arm64-v8a" in paths_by_abi, "ARM64 libraries missing")
    for low, high in (("armeabi-v7a", "arm64-v8a"), ("x86", "x86_64")):
        require(paths_by_abi.get(low, set()) <= paths_by_abi.get(high, set()),
                f"32-bit libraries without {high} equivalent")
    print(f"Manifest verified; {checked} 64-bit native libraries; ABIs: {', '.join(sorted(paths_by_abi))}.")


if __name__ == "__main__":
    main(*sys.argv[1:])
