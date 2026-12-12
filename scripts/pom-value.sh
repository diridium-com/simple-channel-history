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
# Exits 1 with a message on stderr when Maven itself fails (it couldn't fetch the help
# plugin, say), printing Maven's output, and when the POM has no such property, which Maven
# reports as "null object or invalid expression" with exit 0. Called as
# VAR="$(scripts/pom-value.sh ...)" under `set -e`, either case stops the step with the
# reason, where capturing Maven's output into the variable used to end it with no message.
# Only Maven's standard output is captured: Maven prints its [ERROR] lines there, and
# anything on standard error, such as the JVM's "Picked up JAVA_TOOL_OPTIONS" line, goes
# to the log instead of into the value.

set -uo pipefail

expression="${1:?usage: pom-value.sh <expression>}"
cd "$(dirname "${BASH_SOURCE[0]}")/.." || exit 1

if ! out="$(mvn -q -N org.apache.maven.plugins:maven-help-plugin:3.5.1:evaluate \
        -Dexpression="${expression}" -DforceStdout)"; then
    echo "Maven could not read ${expression} from pom.xml. Its output:" >&2
    printf '%s\n' "${out}" >&2
    exit 1
fi
if [[ "${out}" == *"null object or invalid expression"* ]]; then
    echo "pom.xml has no ${expression}: Maven says '${out}'" >&2
    exit 1
fi
printf '%s' "${out}"
