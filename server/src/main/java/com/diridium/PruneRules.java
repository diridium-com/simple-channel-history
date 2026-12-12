// SPDX-FileCopyrightText: Copyright 2026 Diridium Technologies Inc.
// SPDX-License-Identifier: MPL-2.0

package com.diridium;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * Which history rows a prune rule deletes, worked out from the rows' keys, not by the database. The database version
 * looked up each row's item again for every row, which took 717 seconds for one channel with 2,001 rows on Derby;
 * this reads each row once (see design-notes.md, "Prune by rule").
 *
 * <p>Neither rule touches an item's newest row (its highest id), so no item is left without history, even when its
 * history holds rows of an earlier item with the same ID whose revisions run higher.</p>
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
     * "keepRevisions" deletes the rows whose revision number isn't among the item's newest {@code keep} distinct
     * ones, so repeated snapshot rows of one revision count once. "olderThan" deletes the rows created before
     * {@code before}; a row with no date is kept.
     */
    static Selection select(List<Row> rows, HistoryPruner.Rule rule) {
        Map<String, Long> newest = new HashMap<>();
        Map<String, TreeSet<Integer>> revisions = new HashMap<>();
        for (Row row : rows) {
            newest.merge(row.item(), row.id(), Math::max);
            revisions.computeIfAbsent(row.item(), item -> new TreeSet<>()).add(row.revision());
        }
        Map<String, Integer> lowestKept = new HashMap<>();
        if (rule.keepsRevisions()) {
            revisions.forEach((item, all) -> lowestKept.put(item, nthHighest(all, rule.keep())));
        }
        List<Long> ids = new ArrayList<>();
        Set<String> items = new LinkedHashSet<>();
        for (Row row : rows) {
            if (row.id() == newest.get(row.item())) {
                continue;
            }
            boolean delete = rule.keepsRevisions()
                    ? row.revision() < lowestKept.get(row.item())
                    : row.dateCreated() != null && row.dateCreated() < rule.before();
            if (delete) {
                ids.add(row.id());
                items.add(row.item());
            }
        }
        return new Selection(ids, items);
    }

    /** The n-th highest of the revisions, or the lowest of them when there are no more than n. */
    private static int nthHighest(TreeSet<Integer> revisions, int n) {
        int seen = 0;
        int revision = revisions.last();
        for (int r : revisions.descendingSet()) {
            revision = r;
            if (++seen == n) {
                break;
            }
        }
        return revision;
    }
}
