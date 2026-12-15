#!/usr/bin/env python3
"""Extract only Discord's Android AAR from an authenticated ZIP download using HTTP Range.

Set DISCORD_SDK_DOWNLOAD_URL to the temporary direct download URL copied from
Discord Developer Portal. The URL is never printed. The server must support
HTTP byte-range requests; this script deliberately refuses a full-file fallback.
"""

from __future__ import annotations

import os
import re
import sys
import urllib.error
import urllib.request
import zipfile
from pathlib import Path

MEMBER = "discord_social_sdk/lib/release/discord_partner_sdk.aar"
BLOCK_SIZE = 1024 * 1024


class HttpRangeReader:
    def __init__(self, url: str) -> None:
        self.url = url
        self.position = 0
        self.cache_start = 0
        self.cache = b""
        request = urllib.request.Request(
            url,
            headers={
                "Range": "bytes=0-0",
                "Accept-Encoding": "identity",
                "User-Agent": "RVNX-RPC-SDK-Extractor/1.0",
            },
        )
        try:
            with urllib.request.urlopen(request, timeout=45) as response:
                if response.status != 206:
                    raise RuntimeError(
                        "Discord's download server did not accept HTTP Range requests. "
                        "No full archive was downloaded."
                    )
                content_range = response.headers.get("Content-Range", "")
                match = re.fullmatch(r"bytes 0-0/(\d+)", content_range.strip())
                if not match:
                    raise RuntimeError("The server returned an invalid Content-Range header.")
                self.size = int(match.group(1))
                if self.size < 100:
                    raise RuntimeError("The remote archive size is invalid.")
        except urllib.error.HTTPError as error:
            raise RuntimeError(
                f"Discord download URL returned HTTP {error.code}. Refresh the temporary portal link."
            ) from None

    def seekable(self) -> bool:
        return True

    def readable(self) -> bool:
        return True

    def tell(self) -> int:
        return self.position

    def seek(self, offset: int, whence: int = os.SEEK_SET) -> int:
        if whence == os.SEEK_SET:
            target = offset
        elif whence == os.SEEK_CUR:
            target = self.position + offset
        elif whence == os.SEEK_END:
            target = self.size + offset
        else:
            raise ValueError("Invalid seek mode")
        if target < 0:
            raise ValueError("Negative seek position")
        self.position = min(target, self.size)
        return self.position

    def read(self, size: int = -1) -> bytes:
        if self.position >= self.size:
            return b""
        if size is None or size < 0:
            size = min(BLOCK_SIZE, self.size - self.position)
        if size == 0:
            return b""

        cache_end = self.cache_start + len(self.cache)
        if not (self.cache_start <= self.position < cache_end):
            request_size = max(size, BLOCK_SIZE)
            end = min(self.size - 1, self.position + request_size - 1)
            request = urllib.request.Request(
                self.url,
                headers={
                    "Range": f"bytes={self.position}-{end}",
                    "Accept-Encoding": "identity",
                    "User-Agent": "RVNX-RPC-SDK-Extractor/1.0",
                },
            )
            try:
                with urllib.request.urlopen(request, timeout=90) as response:
                    if response.status != 206:
                        raise RuntimeError(
                            "The server stopped supporting HTTP Range requests. "
                            "The full archive was not downloaded."
                        )
                    expected = f"bytes {self.position}-{end}/"
                    if not response.headers.get("Content-Range", "").startswith(expected):
                        raise RuntimeError("The server returned an unexpected byte range.")
                    self.cache = response.read()
                    self.cache_start = self.position
            except urllib.error.HTTPError as error:
                raise RuntimeError(
                    f"Discord download request returned HTTP {error.code}. Refresh the temporary portal link."
                ) from None

        offset = self.position - self.cache_start
        count = min(size, len(self.cache) - offset)
        chunk = self.cache[offset : offset + count]
        self.position += len(chunk)
        return chunk

    def close(self) -> None:
        self.cache = b""


def main() -> int:
    url = os.environ.get("DISCORD_SDK_DOWNLOAD_URL", "").strip()
    if not url:
        print("Set DISCORD_SDK_DOWNLOAD_URL to the temporary direct Discord SDK download URL.")
        return 2

    root = Path(__file__).resolve().parents[1]
    output = root / "app" / "libs" / "discord_partner_sdk.aar"
    output.parent.mkdir(parents=True, exist_ok=True)

    print("Checking whether Discord's download server supports partial downloads…")
    try:
        remote = HttpRangeReader(url)
        print(f"Remote archive size: {remote.size / (1024 * 1024):.1f} MiB")
        print("Reading ZIP directory and extracting only the Android AAR…")
        with zipfile.ZipFile(remote) as archive:
            try:
                info = archive.getinfo(MEMBER)
            except KeyError:
                matches = [name for name in archive.namelist() if name.endswith("/discord_partner_sdk.aar")]
                raise RuntimeError(
                    "The expected Android AAR was not found. Matching archive entries: "
                    + (", ".join(matches) if matches else "none")
                ) from None

            with archive.open(info, "r") as source, output.open("wb") as destination:
                while True:
                    chunk = source.read(1024 * 1024)
                    if not chunk:
                        break
                    destination.write(chunk)

        with zipfile.ZipFile(output) as aar:
            names = aar.namelist()
            has_header = any(name.endswith("/discordpp.h") for name in names)
            has_android_lib = any(
                name.endswith("/libdiscord_partner_sdk.so") for name in names
            )
            if not (has_header and has_android_lib):
                output.unlink(missing_ok=True)
                raise RuntimeError("The extracted AAR is missing the expected Prefab header or Android native library.")

        print(f"Extracted AAR: {output}")
        print(f"AAR size: {output.stat().st_size / (1024 * 1024):.1f} MiB")
        print("The original SDK archive was not downloaded in full.")
        return 0
    except (RuntimeError, zipfile.BadZipFile, OSError) as error:
        output.unlink(missing_ok=True)
        print(f"Extraction failed: {error}")
        return 1


if __name__ == "__main__":
    sys.exit(main())
