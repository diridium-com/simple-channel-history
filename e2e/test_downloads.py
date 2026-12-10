# SPDX-FileCopyrightText: Copyright 2026 Diridium Technologies Inc.
# SPDX-License-Identifier: MPL-2.0

"""Unit tests for downloads.fetch, the e2e download cache. The cache must never let a file skip its pin: a cached
file that doesn't match fails the run and stays where it is, and a download that doesn't match is never written.
Run by build.yml:  python3 -B -m unittest discover -s e2e -p 'test_*.py'
"""

import hashlib
import os
import pathlib
import stat
import tempfile
import unittest

import downloads


class FetchTest(unittest.TestCase):

    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.root = self.tmp.name
        self.source = os.path.join(self.root, "source")
        os.makedirs(self.source)
        self.data = b"release bytes"
        self.digest = hashlib.sha256(self.data).hexdigest()
        with open(os.path.join(self.source, "plugin-1.0.zip"), "wb") as f:
            f.write(self.data)
        self.url = pathlib.Path(self.source, "plugin-1.0.zip").as_uri()
        self.cache = os.path.join(self.root, "cache")

    def tearDown(self):
        self.tmp.cleanup()

    def test_a_miss_is_downloaded_and_stored_read_only_with_a_sidecar(self):
        path = downloads.fetch(self.url, self.digest, os.path.join(self.root, "unused"), [self.cache])
        self.assertEqual(os.path.join(self.cache, "plugin-1.0.zip"), path)
        with open(path, "rb") as f:
            self.assertEqual(self.data, f.read())
        self.assertFalse(os.stat(path).st_mode & stat.S_IWUSR, "stored read-only")
        with open(path + ".sha256", encoding="utf-8") as f:
            self.assertEqual(f"{self.digest}  plugin-1.0.zip\n", f.read())

    def test_a_cached_file_that_matches_is_used_without_downloading(self):
        os.makedirs(self.cache)
        with open(os.path.join(self.cache, "plugin-1.0.zip"), "wb") as f:
            f.write(self.data)
        missing = pathlib.Path(self.root, "nowhere", "plugin-1.0.zip").as_uri()
        self.assertEqual(os.path.join(self.cache, "plugin-1.0.zip"),
                         downloads.fetch(missing, self.digest, "unused", [self.cache]))

    def test_a_cached_file_that_does_not_match_fails_and_is_left_in_place(self):
        os.makedirs(self.cache)
        cached = os.path.join(self.cache, "plugin-1.0.zip")
        with open(cached, "wb") as f:
            f.write(b"someone else's file")
        with self.assertRaisesRegex(RuntimeError, "does not match the pinned"):
            downloads.fetch(self.url, self.digest, "unused", [self.cache])
        with open(cached, "rb") as f:
            self.assertEqual(b"someone else's file", f.read(), "never replaced")

    def test_a_download_that_does_not_match_the_pin_writes_nothing(self):
        wrong = "0" * 64
        dest = os.path.join(self.root, "dest.zip")
        with self.assertRaisesRegex(RuntimeError, "does not match the pinned"):
            downloads.fetch(self.url, wrong, dest, [self.cache])
        self.assertFalse(os.path.exists(os.path.join(self.cache, "plugin-1.0.zip")))
        with self.assertRaisesRegex(RuntimeError, "does not match the pinned"):
            downloads.fetch(self.url, wrong, dest, [])
        self.assertFalse(os.path.exists(dest))

    def test_without_a_cache_the_file_goes_to_dest(self):
        dest = os.path.join(self.root, "dest.zip")
        self.assertEqual(dest, downloads.fetch(self.url, self.digest, dest, []))
        with open(dest, "rb") as f:
            self.assertEqual(self.data, f.read())

    def test_cache_folders_splits_on_the_path_separator_and_skips_empty_parts(self):
        value = os.pathsep.join(["/a", "", "/b"])
        self.assertEqual(["/a", "/b"], downloads.cache_folders(value))
        self.assertEqual([], downloads.cache_folders(None))


if __name__ == "__main__":
    unittest.main()
