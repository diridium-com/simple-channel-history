# SPDX-FileCopyrightText: Copyright 2026 Diridium Technologies Inc.
# SPDX-License-Identifier: MPL-2.0

"""Puts every file the e2e scenarios download into a cache folder, each checked against its pinned SHA-256:
the older engines in engines.txt, the releases in upgrade-sources.txt and rbac-source.txt. A file already
there is checked, not downloaded again. CI runs this once per workflow run and keeps the folder between runs.

    python3 e2e/prefetch.py <cache folder>[<os.pathsep><more folders>...]

Every folder is looked in; a download is stored in the first, as run.py's --download-cache does.
"""

import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))

from downloads import cache_folders, fetch, sources  # noqa: E402


def main():
    caches = cache_folders(sys.argv[1]) if len(sys.argv) == 2 else []
    if not caches:
        sys.exit(__doc__)
    for name in ("engines.txt", "upgrade-sources.txt", "rbac-source.txt"):
        for _version, digest, url in sources(name):
            fetch(url, digest, None, caches)


if __name__ == "__main__":
    main()
