// SPDX-FileCopyrightText: Copyright 2026 Diridium Technologies Inc.
// SPDX-License-Identifier: MPL-2.0

package com.diridium;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;

/** List helpers the Snapshots, Prune and Deleted Items sub-tabs share, apart from Swing so they can be tested. */
final class ItemLists {

    /** The text the "Last history row" column shows for an item without history. */
    static final String NO_HISTORY = "None";

    /**
     * Orders the "Last history row" column: an item without history is older than any date, so it comes first
     * ascending and last descending. The dates are text that sorts as time.
     */
    static final Comparator<Object> LAST_HISTORY_ROW_ORDER = (a, b) -> {
        boolean aNone = NO_HISTORY.equals(a);
        boolean bNone = NO_HISTORY.equals(b);
        if (aNone || bNone) {
            return aNone == bNone ? 0 : aNone ? -1 : 1;
        }
        return String.valueOf(a).compareTo(String.valueOf(b));
    };

    /** Orders a Name column by name ignoring case, as both Administrators sort names; a missing name is empty. */
    static final Comparator<Object> NAME_ORDER = (a, b) -> String.CASE_INSENSITIVE_ORDER
            .compare(a == null ? "" : a.toString(), b == null ? "" : b.toString());

    private ItemLists() {
    }

    /**
     * @param typeOf reads an item's type
     * @param nameOf reads an item's name, which may be null
     * @param type   DeletedItemInfo.TYPE_CHANNEL or TYPE_CODE_TEMPLATE, or null for both
     * @param search text the name must contain, ignoring case; blank matches every item
     */
    static <T> List<T> filter(List<T> items, Function<T, String> typeOf, Function<T, String> nameOf, String type,
            String search) {
        String text = search == null ? "" : search.trim().toLowerCase(Locale.ROOT);
        List<T> filtered = new ArrayList<>();
        for (T info : items) {
            if (type != null && !type.equals(typeOf.apply(info))) continue;
            String itemName = nameOf.apply(info);
            String name = itemName == null ? "" : itemName.toLowerCase(Locale.ROOT);
            if (!text.isEmpty() && !name.contains(text)) continue;
            filtered.add(info);
        }
        return filtered;
    }

    /** The IDs of the items of one type, in the given order. */
    static <T, I> List<I> idsOfType(List<T> items, Function<T, String> typeOf, Function<T, I> idOf, String type) {
        List<I> ids = new ArrayList<>();
        for (T item : items) {
            if (type.equals(typeOf.apply(item))) {
                ids.add(idOf.apply(item));
            }
        }
        return ids;
    }

    /** The item IDs of the items of one type, in the given order. */
    static List<String> idsOfType(List<HistoryItemInfo> items, String type) {
        return idsOfType(items, HistoryItemInfo::getType, HistoryItemInfo::getItemId, type);
    }

    /**
     * The names of the items of one type by their IDs, for naming the items a failure message mentions by ID. A
     * channel and a code template can share an ID, so a request's failures are named from its own type only.
     */
    static Map<String, String> namesById(List<HistoryItemInfo> items, String type) {
        Map<String, String> names = new HashMap<>();
        for (HistoryItemInfo info : items) {
            if (type.equals(info.getType())) {
                names.put(info.getItemId(), info.getName());
            }
        }
        return names;
    }

    /** The failures of a request for the items of one type, each naming its item when the server gave its ID. */
    static List<String> failuresNamed(List<String> failed, List<HistoryItemInfo> items, String type) {
        return UiText.failures(failed == null ? List.of() : failed, namesById(items, type));
    }

    /** The order the lists start in: by type, then by name ignoring case. A missing name counts as empty. */
    static int compareTypeThenName(String typeA, String nameA, String typeB, String nameB) {
        int byType = typeA.compareTo(typeB);
        return byType != 0 ? byType
                : String.CASE_INSENSITIVE_ORDER.compare(nameA == null ? "" : nameA, nameB == null ? "" : nameB);
    }
}
