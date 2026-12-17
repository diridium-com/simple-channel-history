// SPDX-FileCopyrightText: Copyright 2026 Diridium Technologies Inc.
// SPDX-License-Identifier: MPL-2.0

package com.diridium;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Splits long ID lists for the bulk statements, and names the cause of a chunk that failed. */
final class Chunks {

    /** IDs per statement: Oracle allows at most 1,000 values in an IN list, and SQL Server 2,100 parameters. */
    static final int SIZE = 1000;

    private Chunks() {
    }

    /** The given IDs in order, without repeats, in chunks of at most SIZE. */
    static <T> List<List<T>> of(Collection<T> ids) {
        return of(ids, SIZE);
    }

    /** The given IDs in order, without repeats, in chunks of at most {@code size}, which must be at least 1. */
    static <T> List<List<T>> of(Collection<T> ids, int size) {
        if (size < 1) {
            throw new IllegalArgumentException("Chunk size must be at least 1, not " + size);
        }
        List<T> unique = new ArrayList<>(new LinkedHashSet<>(ids));
        List<List<T>> chunks = new ArrayList<>();
        for (int from = 0; from < unique.size(); from += size) {
            chunks.add(new ArrayList<>(unique.subList(from, Math.min(unique.size(), from + size))));
        }
        return chunks;
    }

    /**
     * The reason a failed chunk gives each of its items: the root cause's class and message. MyBatis's own message
     * holds the whole statement, with a placeholder per ID, which the server log already has once. A chain of causes
     * that loops back on itself stops at the last new one.
     */
    static String reason(Throwable e) {
        Set<Throwable> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        seen.add(e);
        Throwable root = e;
        while (root.getCause() != null && seen.add(root.getCause())) {
            root = root.getCause();
        }
        String message = root.getMessage();
        return root.getClass().getSimpleName() + (message != null && !message.isBlank() ? ": " + message.trim() : "");
    }

    /** Adds a line per item of a chunk that failed: "id: reason", as the bulk results report failures. */
    static void addFailures(List<String> failed, List<String> chunk, Throwable e) {
        String reason = reason(e);
        for (String id : chunk) {
            failed.add(id + ": " + reason);
        }
    }
}
