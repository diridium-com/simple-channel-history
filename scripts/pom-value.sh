#!/usr/bin/env bash
# SPDX-License-Identifier: MPL-2.0
# Copyright (c) 2026 Diridium Technologies Inc.
#
# Prints one property of the root pom.xml as Maven resolves it, for the workflows and
# scripts/install-engine-jars.sh.
#
# Usage:
#   scripts/pom-value.sh <expression>        e.g. scripts/pom-value.sh mc.version
#
# A property the POM doesn't have comes back as Maven's "null object or invalid expression"
# text, with exit 0, so callers still check the value. When Maven itself fails (it couldn't
# fetch the help plugin, say), this prints Maven's output on stderr and exits 1. Called as
# VAR="$(scripts/pom-value.sh ...)" under `set -e`, a failure then shows why, where capturing
# Maven's output into the variable used to end the step with no message at all.

set -uo pipefail

expression="${1:?usage: pom-value.sh <expression>}"
cd "$(dirname "${BASH_SOURCE[0]}")/.."

if ! out="$(mvn -q -N org.apache.maven.plugins:maven-help-plugin:3.5.1:evaluate \
        -Dexpression="${expression}" -DforceStdout 2>&1)"; then
    echo "Maven could not read ${expression} from pom.xml. Its output:" >&2
    printf '%s\n' "${out}" >&2
    exit 1
fi
printf '%s' "${out}"
