// SPDX-FileCopyrightText: Copyright 2026 Diridium Technologies Inc.
// SPDX-License-Identifier: MPL-2.0

package com.diridium;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** The Snapshots panel's logic apart from Swing, so it can be tested: the filter and the result message. */
final class SnapshotPlan {

    private SnapshotPlan() {
    }

    /**
     * @param type   DeletedItemInfo.TYPE_CHANNEL or TYPE_CODE_TEMPLATE, or null for both
     * @param search text the name must contain, ignoring case; blank matches every item
     */
    static List<HistoryItemInfo> filter(List<HistoryItemInfo> items, String type, String search) {
        String text = search == null ? "" : search.trim().toLowerCase(Locale.ROOT);
        List<HistoryItemInfo> filtered = new ArrayList<>();
        for (HistoryItemInfo info : items) {
            if (type != null && !type.equals(info.getType())) continue;
            String name = info.getName() == null ? "" : info.getName().toLowerCase(Locale.ROOT);
            if (!text.isEmpty() && !name.contains(text)) continue;
            filtered.add(info);
        }
        return filtered;
    }

    /** The IDs of the items of one type, in the given order. */
    static List<String> idsOfType(List<HistoryItemInfo> items, String type) {
        List<String> ids = new ArrayList<>();
        for (HistoryItemInfo info : items) {
            if (type.equals(info.getType())) {
                ids.add(info.getItemId());
            }
        }
        return ids;
    }

    /** Each item's name by its ID, for naming the items a failure message mentions by ID. */
    static Map<String, String> namesById(List<HistoryItemInfo> items) {
        Map<String, String> names = new HashMap<>();
        for (HistoryItemInfo info : items) {
            names.put(info.getItemId(), info.getName());
        }
        return names;
    }

    /** The progress line while a request runs: "Snapshotting 1 item...", "Pruning 12 items...". */
    static String progress(String verb, int items) {
        return verb + " " + items + (items == 1 ? " item..." : " items...");
    }

    /** "12 snapshotted, 30 already up to date." The failures are listed apart, by {@link #failures}. */
    static String summary(SnapshotResult total, boolean includeUnchanged) {
        StringBuilder text = new StringBuilder();
        text.append(total.getSnapshotted()).append(" snapshotted");
        if (!includeUnchanged) {
            text.append(", ").append(total.getUnchanged()).append(" already up to date");
        }
        return text.append('.').toString();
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

    /**
     * The one failure line for a request that failed as a whole: "Channels: You are not authorized." The reason
     * starts with a capital letter.
     */
    static String requestFailure(String what, String reason) {
        return what + ": " + (reason.isEmpty() ? reason : Character.toUpperCase(reason.charAt(0)) + reason.substring(1));
    }

    static String withName(String failure, Map<String, String> nameById) {
        int colon = failure.indexOf(':');
        if (colon > 0) {
            String name = nameById.get(failure.substring(0, colon));
            if (name != null) {
                return name + failure.substring(colon);
            }
        }
        return failure;
    }
}
