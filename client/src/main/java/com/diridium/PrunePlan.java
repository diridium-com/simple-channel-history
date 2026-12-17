// SPDX-FileCopyrightText: Copyright 2026 Diridium Technologies Inc.
// SPDX-License-Identifier: MPL-2.0

package com.diridium;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

/**
 * The Prune panel's logic apart from Swing, so it can be tested: the rule as the request's parameters, the
 * confirmation text and the result message.
 */
final class PrunePlan {

    /** The days before today that the "older than" date starts at. */
    static final int DEFAULT_DAYS = 90;
    /** The number of revisions "Keep the newest" starts at. */
    static final int DEFAULT_KEEP = 10;

    static final String NOTHING_TO_PRUNE = "Nothing to prune: the selected items have no rows the rule removes.";
    static final String KEEP_AT_LEAST_ONE = "Keep at least 1 revision.";
    static final String KEEP_AT_MOST = "Keep at most 2147483647 revisions.";
    static final String PICK_DATE = "Pick a date.";
    static final String PICK_DATE_AFTER_1970 = "Pick a date after January 1, 1970.";

    private PrunePlan() {
    }

    /** The rule as the prune endpoints take it: "keepRevisions" with keep, or "olderThan" with before. */
    record Rule(String rule, int keep, long before) {
    }

    /** "Keep the newest N revisions"; N below 1 is refused as the server refuses it. */
    static Rule keepRevisions(int keep) {
        if (keep < 1) {
            throw new IllegalArgumentException(KEEP_AT_LEAST_ONE);
        }
        return new Rule("keepRevisions", keep, 0);
    }

    /** "Delete revisions older than the date": rows created before the start of that day, in the given zone. */
    static Rule olderThan(LocalDate date, ZoneId zone) {
        if (date == null) {
            throw new IllegalArgumentException(PICK_DATE);
        }
        long before = date.atStartOfDay(zone).toInstant().toEpochMilli();
        if (before <= 0) {
            throw new IllegalArgumentException(PICK_DATE_AFTER_1970);
        }
        return new Rule("olderThan", 0, before);
    }

    /** The "older than" date the panel starts at: DEFAULT_DAYS before today. */
    static LocalDate defaultDate(LocalDate today) {
        return today.minusDays(DEFAULT_DAYS);
    }

    /**
     * "Delete 12 history rows from 3 channels and 1 code template?", then "This cannot be undone." on its own line.
     * A type whose preview counted no rows is left out, as it is from the prune itself ({@link #idsToPrune}).
     */
    static String confirmation(PruneResult channels, PruneResult codeTemplates) {
        int rows = channels.getRows() + codeTemplates.getRows();
        StringBuilder from = new StringBuilder();
        if (channels.getRows() > 0) {
            from.append(count(channels.getItems(), "channel", "channels"));
        }
        if (codeTemplates.getRows() > 0) {
            if (from.length() > 0) {
                from.append(" and ");
            }
            from.append(count(codeTemplates.getItems(), "code template", "code templates"));
        }
        return "Delete " + count(rows, "history row", "history rows") + (from.length() > 0 ? " from " + from : "")
                + "?\n" + UiText.CANNOT_BE_UNDONE;
    }

    /**
     * The IDs of one type to send to the prune after the user confirmed: none when that type's preview counted no
     * rows, so the prune never touches a type the confirmation didn't name.
     */
    static List<String> idsToPrune(List<String> ids, PruneResult preview) {
        return preview.getRows() > 0 ? ids : List.of();
    }

    /** "12 history rows deleted." The failures are listed apart, by {@link UiText#failures}. */
    static String result(PruneResult total) {
        return count(total.getRows(), "history row", "history rows") + " deleted.";
    }

    /** What a failed preview says: nothing was deleted. The reasons are listed apart. */
    static final String PREVIEW_FAILED = "The prune could not be previewed. Nothing was deleted.";

    private static String count(int n, String singular, String plural) {
        return n + " " + (n == 1 ? singular : plural);
    }
}
