// SPDX-FileCopyrightText: Copyright 2026 Diridium Technologies Inc.
// SPDX-License-Identifier: MPL-2.0

package com.diridium;

import java.util.Map;

/** What a channel revert records: the line it adds to the channel's description, and its event's revision. */
final class RevertNotes {

    private RevertNotes() {
    }

    /**
     * "(reverted to Rev 5 by admin at 2026-12-17 10:00:00)". The revision number is -1 when it can't be read, and the
     * line then leaves it out.
     */
    static String entry(int revisionNumber, String username, String when) {
        String reverted = revisionNumber >= 0 ? "reverted to Rev " + revisionNumber : "reverted";
        return "(" + reverted + " by " + username + " at " + when + ")";
    }

    /** Adds the revision to a revert's event, unless it can't be read (-1). */
    static void putRevision(Map<String, String> attributes, int revisionNumber) {
        if (revisionNumber >= 0) {
            attributes.put("Reverted to revision", String.valueOf(revisionNumber));
        }
    }
}
