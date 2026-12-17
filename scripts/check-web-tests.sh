#!/usr/bin/env bash
# SPDX-License-Identifier: MPL-2.0
# Copyright (c) 2026 Diridium Technologies Inc.
#
# Fails when the web administrator's JUnit report, written by `npm run test:ci`, shows no test that
# ran. Node's test runner passes when its file pattern matches nothing, so the build's exit code
# can't tell. Skipped and todo tests carry a <skipped> element and don't count. A missing or
# unreadable report counts as none.
#
# Usage: scripts/check-web-tests.sh <report xml>

set -uo pipefail

ran=$(python3 -c 'import sys, xml.etree.ElementTree as E; print(sum(1 for t in E.parse(sys.argv[1]).iter("testcase") if t.find("skipped") is None))' "$1" 2>/dev/null || true)
if [ "${ran:-0}" -eq 0 ]; then
  echo "::error::No web administrator tests ran ($1)."
  exit 1
fi
echo "web administrator tests run: $ran"
