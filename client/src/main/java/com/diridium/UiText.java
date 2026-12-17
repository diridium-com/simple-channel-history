// SPDX-FileCopyrightText: Copyright 2026 Diridium Technologies Inc.
// SPDX-License-Identifier: MPL-2.0

package com.diridium;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * The texts the Snapshots, Prune and Deleted Items sub-tabs, the single-row actions and the history dialogs show,
 * apart from Swing so they can be tested. The web administrator shows the same texts (webadmin/web/ui-text.js);
 * webadmin/test/ui-text.json holds them and both implementations are tested against it.
 */
final class UiText {

    static final String CANNOT_BE_UNDONE = "This cannot be undone.";

    /** The reason a refused request gives. */
    static final String NOT_AUTHORIZED = "you are not authorized.";

    static final String NO_LIST_PERMISSION = "You don't have permission to see channels or code templates.";

    static final String REFUSED_VIEW_SNAPSHOTS = "You don't have permission to view these snapshots.";
    static final String REFUSED_VIEW_SNAPSHOT = "You don't have permission to view this snapshot.";
    static final String REFUSED_DOWNLOAD_SNAPSHOT = "You don't have permission to download this snapshot.";
    static final String REFUSED_PURGE_SNAPSHOT = "You don't have permission to purge this snapshot.";
    static final String REFUSED_VIEW_CHANNEL_HISTORY = "You don't have permission to view this channel's history.";
    static final String REFUSED_VIEW_CODE_TEMPLATE_HISTORY =
            "You don't have permission to view this code template's history.";
    static final String REFUSED_REVERT_CHANNEL = "You don't have permission to revert this channel.";
    static final String REFUSED_REVERT_CODE_TEMPLATE = "You don't have permission to revert this code template.";
    static final String REFUSED_PRUNE_CHANNEL_HISTORY = "You don't have permission to prune this channel's history.";
    static final String REFUSED_PRUNE_CODE_TEMPLATE_HISTORY =
            "You don't have permission to prune this code template's history.";

    static final String DELETED_ITEMS_DESCRIPTION = "Final XML snapshots captured when a channel or code template "
            + "was deleted. Select one to view, download, or purge it; select two of the same type to compare "
            + "them; select several to purge them together.";

    static final String SNAPSHOTS_DESCRIPTION = "The list shows every channel and code template with the date of "
            + "its newest history row, how many history rows it has and how many revisions. Hover over a heading "
            + "to see what each count means. Select items and click Snapshot to write a history row for each as "
            + "it is now. An item whose history already has a row for its current revision is skipped unless "
            + "Include unchanged items is ticked.";

    static final String PRUNE_DESCRIPTION = "The list shows every channel and code template with the date of its "
            + "newest history row, how many history rows it has and how many revisions. Hover over a heading to "
            + "see what each count means. Select items, choose a rule and click Prune. The rows the rule deletes "
            + "are counted first, and deleted only after you confirm. The newest history row of an item is never "
            + "deleted.";

    private UiText() {
    }

    /** The progress line while a request runs: "Snapshotting 1 item...", "Pruning 12 items...". */
    static String progress(String verb, int items) {
        return verb + " " + items + (items == 1 ? " item..." : " items...");
    }

    /**
     * What is wrong with the text typed for "Keep the newest N revisions", or null when it is usable: after trimming,
     * only the digits 0 to 9 with a value from 1 to 2147483647.
     */
    static String keepProblem(String text) {
        BigInteger value = keepDigits(text);
        if (value == null || value.signum() < 1) {
            return PrunePlan.KEEP_AT_LEAST_ONE;
        }
        return value.compareTo(BigInteger.valueOf(Integer.MAX_VALUE)) > 0 ? PrunePlan.KEEP_AT_MOST : null;
    }

    /** The number of revisions to keep, from the text; throws with the {@link #keepProblem} when it isn't usable. */
    static int keepValue(String text) {
        String problem = keepProblem(text);
        if (problem != null) {
            throw new IllegalArgumentException(problem);
        }
        return keepDigits(text).intValueExact();
    }

    private static BigInteger keepDigits(String text) {
        String digits = text == null ? "" : text.trim();
        if (digits.isEmpty()) {
            return null;
        }
        for (int i = 0; i < digits.length(); i++) {
            if (digits.charAt(i) < '0' || digits.charAt(i) > '9') {
                return null;
            }
        }
        return new BigInteger(digits);
    }

    /** "2 of 5 selected": the selected rows that are listed, of the rows listed. */
    static String selectionCount(int selected, int shown) {
        return selected + " of " + shown + " selected";
    }

    /** A short reason for a failed request: a refused permission in words, anything else as its message. */
    static String describe(Throwable e) {
        if (RoleAccess.isRefusal(e)) {
            return NOT_AUTHORIZED;
        }
        return e.getMessage() != null && !e.getMessage().isBlank() ? e.getMessage() : e.getClass().getSimpleName();
    }

    /** "Channels could not be loaded: you are not authorized." */
    static String listLoadFailure(String what, String reason) {
        return what + " could not be loaded: " + reason;
    }

    /**
     * The one failure line for a request that failed as a whole: "Channels: You are not authorized." The reason
     * starts with a capital letter and ends as a sentence.
     */
    static String requestFailure(String what, String reason) {
        String capitalized = reason.isEmpty() ? reason : Character.toUpperCase(reason.charAt(0)) + reason.substring(1);
        return what + ": " + sentence(capitalized);
    }

    /** The text with a full stop at the end if it has no closing punctuation, so joined parts read as sentences. */
    static String sentence(String text) {
        return text.endsWith(".") || text.endsWith("!") || text.endsWith("?") ? text : text + ".";
    }

    /**
     * A line per failure. The server names an item that no longer exists by its ID, so a known ID is shown as the
     * item's name.
     */
    static List<String> failures(List<String> failed, Map<String, String> nameById) {
        List<String> lines = new ArrayList<>();
        for (String failure : failed) {
            lines.add(withName(failure, nameById));
        }
        return lines;
    }

    private static String withName(String failure, Map<String, String> nameById) {
        int colon = failure.indexOf(':');
        if (colon > 0) {
            String name = nameById.get(failure.substring(0, colon));
            if (name != null) {
                return name + failure.substring(colon);
            }
        }
        return failure;
    }

    /**
     * The question before the single-item prune. The count is history rows: the server deletes every row older
     * than the selected one, snapshot rows included.
     *
     * @param revision the selected row as the table shows it, such as "Rev 6" or "Rev 2 (snapshot)"
     */
    static String singlePruneConfirm(int rows, String revision) {
        return "Delete " + rows + (rows == 1 ? " history row" : " history rows") + " older than " + revision + "?\n"
                + CANNOT_BE_UNDONE;
    }

    /** What the single-item prune reports: "Deleted 4 older history rows." */
    static String singlePruneResult(int rows) {
        return "Deleted " + rows + (rows == 1 ? " older history row." : " older history rows.");
    }
}
