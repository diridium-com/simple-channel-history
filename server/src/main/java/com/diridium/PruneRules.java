// SPDX-FileCopyrightText: Copyright 2026 Diridium Technologies Inc.
// SPDX-License-Identifier: MPL-2.0

package com.diridium;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Which history rows a prune rule deletes, worked out from the rows' keys, not by the database. The database version
 * looked up each row's item again for every row, which was far slower on Derby; this reads each row once (see
 * design-notes.md, "Prune by rule").
 *
 * <p>Neither rule touches an item's newest row (its highest id), so no item is left without history. An item's history
 * can hold rows of an earlier item with the same ID, whose revision numbers run higher; "keep the newest" ranks each
 * revision by its newest row's id, so those rows don't outrank the current item's.</p>
 */
final class PruneRules {

    private PruneRules() {
    }

    /** One history row as a prune reads it: its keys, without the XML. */
    record Row(long id, String item, int revision, Long dateCreated) {
    }

    /** The rows a rule deletes, and the IDs of the items they belong to, in the order the rows came. */
    record Selection(List<Long> ids, Set<String> itemIds) {

        /** How many items lose at least one row. */
        int items() {
            return itemIds.size();
        }
    }

    /**
     * "keepRevisions" deletes the rows whose revision isn't among the item's {@code keep} newest distinct ones, a
     * revision's place being its newest row's id, so repeated snapshot rows of one revision count once. "olderThan"
     * deletes the rows created before {@code before}; a row with no date is kept.
     */
    static Selection select(List<Row> rows, HistoryPruner.Rule rule) {
        Map<String, Long> newest = new HashMap<>();
        Map<String, Map<Integer, Long>> newestRowByRevision = new HashMap<>();
        for (Row row : rows) {
            newest.merge(row.item(), row.id(), Math::max);
            newestRowByRevision.computeIfAbsent(row.item(), item -> new HashMap<>())
                    .merge(row.revision(), row.id(), Math::max);
        }
        Map<String, Set<Integer>> kept = new HashMap<>();
        if (rule.keepsRevisions()) {
            newestRowByRevision.forEach((item, byRevision) -> kept.put(item, newestRevisions(byRevision, rule.keep())));
        }
        List<Long> ids = new ArrayList<>();
        Set<String> items = new LinkedHashSet<>();
        for (Row row : rows) {
            if (row.id() == newest.get(row.item())) {
                continue;
            }
            boolean delete = rule.keepsRevisions()
                    ? !kept.get(row.item()).contains(row.revision())
                    : row.dateCreated() != null && row.dateCreated() < rule.before();
            if (delete) {
                ids.add(row.id());
                items.add(row.item());
            }
        }
        return new Selection(ids, items);
    }

    /** The {@code keep} revisions whose newest rows have the highest ids; all of them when there are no more. */
    private static Set<Integer> newestRevisions(Map<Integer, Long> newestRowByRevision, int keep) {
        return newestRowByRevision.entrySet().stream()
                .sorted(Map.Entry.<Integer, Long>comparingByValue().reversed())
                .limit(keep)
                .map(Map.Entry::getKey)
                .collect(Collectors.toSet());
    }
}
