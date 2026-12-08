# SPDX-FileCopyrightText: Copyright 2026 Diridium Technologies Inc.
# SPDX-License-Identifier: MPL-2.0

"""The files the e2e scenarios download: older engines (engines.txt), earlier releases (upgrade-sources.txt) and
rbac (rbac-source.txt). Each is checked against the SHA-256 pinned beside it.

Cache folders are looked in first, by the file's name, so a file is fetched once rather than on every run. CI keeps
one between runs (build.yml), since every download from a GitHub release page counts toward that release's
download count.
"""

import hashlib
import os
import urllib.parse
import urllib.request

HERE = os.path.dirname(os.path.abspath(__file__))


def sources(name):
    """The lines of a sources file in this folder: (version, SHA-256, URL) each."""
    found = []
    with open(os.path.join(HERE, name), encoding="utf-8") as f:
        for line in f:
            line = line.split("#", 1)[0].strip()
            if line:
                version, digest, url = line.split()
                found.append((version, digest, url))
    return found


def cache_folders(value):
    """A list of folders from a --download-cache value: separated by os.pathsep, empty parts ignored."""
    return [folder for folder in (value or "").split(os.pathsep) if folder]


def _sha256(path):
    h = hashlib.sha256()
    with open(path, "rb") as f:
        for block in iter(lambda: f.read(1 << 20), b""):
            h.update(block)
    return h.hexdigest()


def _write(path, data):
    # Written beside the target, then renamed, so a parallel run never reads half a file.
    part = f"{path}.part-{os.getpid()}"
    with open(part, "wb") as f:
        f.write(data)
    os.replace(part, path)


def fetch(url, digest, dest, caches=()):
    """A path to the file at url with the pinned SHA-256.

    Looks in each cache folder for a file of the URL's name. A cached file that doesn't match the pin fails the
    run: it is never used, and never replaced, since it may be someone else's file of the same name. On a miss the
    file is downloaded and checked, then stored in the first cache folder, read-only with a .sha256 sidecar, or at
    dest when there is no cache folder.
    """
    name = os.path.basename(urllib.parse.urlparse(url).path)
    for folder in caches:
        path = os.path.join(folder, name)
        if os.path.isfile(path):
            got = _sha256(path)
            if got != digest:
                raise RuntimeError(f"{path}: SHA-256 {got} does not match the pinned {digest}; "
                                   "remove the file or correct the pin")
            print(f"cached {path}", flush=True)
            return path
    with urllib.request.urlopen(url, timeout=300) as resp:
        data = resp.read()
    got = hashlib.sha256(data).hexdigest()
    if got != digest:
        raise RuntimeError(f"{url}: SHA-256 {got} does not match the pinned {digest}")
    print(f"downloaded {url}", flush=True)
    if not caches:
        _write(dest, data)
        return dest
    os.makedirs(caches[0], exist_ok=True)
    path = os.path.join(caches[0], name)
    _write(path, data)
    os.chmod(path, 0o444)
    _write(path + ".sha256", f"{digest}  {name}\n".encode("utf-8"))
    os.chmod(path + ".sha256", 0o444)
    return path
