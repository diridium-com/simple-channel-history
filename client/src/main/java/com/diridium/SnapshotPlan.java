// SPDX-FileCopyrightText: Copyright 2026 Diridium Technologies Inc.
// SPDX-License-Identifier: MPL-2.0

package com.diridium;

/** The Snapshots panel's result message, apart from Swing so it can be tested. */
final class SnapshotPlan {

    private SnapshotPlan() {
    }

    /** "12 snapshotted, 30 already up to date." The failures are listed apart, by {@link UiText#failures}. */
    static String summary(SnapshotResult total, boolean includeUnchanged) {
        StringBuilder text = new StringBuilder();
        text.append(total.getSnapshotted()).append(" snapshotted");
        if (!includeUnchanged) {
            text.append(", ").append(total.getUnchanged()).append(" already up to date");
        }
        return text.append('.').toString();
    }
}
