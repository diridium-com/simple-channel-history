// SPDX-FileCopyrightText: Copyright 2026 Diridium Technologies Inc.
// SPDX-License-Identifier: MPL-2.0

package com.diridium;

import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

import org.apache.ibatis.session.SqlSession;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.mirth.connect.model.codetemplates.CodeTemplate;
import com.mirth.connect.model.codetemplates.CodeTemplateLibrary;
import com.mirth.connect.server.controllers.ChannelController;
import com.mirth.connect.server.controllers.CodeTemplateController;
import com.mirth.connect.server.util.SqlConfig;

/**
 * The Snapshots tab's server side: the lists of current items with the date of each one's newest history row, and
 * snapshots, which copy items' XML from the engine's own CHANNEL and CODE_TEMPLATE tables into the history tables, in
 * the database (sqlmap.xml, "Snapshots").
 *
 * <p>An item is up to date when its history already has a row with its current revision. Every save raises the
 * revision and writes a row, so this agrees with the engine's own test for an unchanged item, the one it uses to skip
 * saving one; measured on OIE 4.7.0 and all six databases (2026-12-09) for saves, updates, reverts, identical
 * re-saves, settings-only changes, imports, saves made while the plugin was switched off, and an engine upgraded
 * from 4.6.0.</p>
 *
 * <p>The test reads the item's revision from the engine's table and the revisions in its history from the plugin's,
 * and matches them in Java ({@link #alreadyInHistory}). One statement comparing the two tables failed for every item when
 * their collations differed: MySQL with the engine's tables in utf8mb4_general_ci and the plugin's in
 * utf8mb4_0900_ai_ci, and SQL Server after the database's collation changed (measured 2026-12-12).</p>
 */
class HistorySnapshots {

    private static final Logger log = LoggerFactory.getLogger(HistorySnapshots.class);

    private static final String NAMESPACE = "ChannelHistory";

    /** IDs per statement: Oracle allows at most 1,000 values in an IN list, and SQL Server 2,100 parameters. */
    static final int CHUNK_SIZE = 1000;

    private final ChannelController channelController;
    private final CodeTemplateController codeTemplateController;

    HistorySnapshots(ChannelController channelController, CodeTemplateController codeTemplateController) {
        this.channelController = channelController;
        this.codeTemplateController = codeTemplateController;
    }

    private static String stmt(String id) {
        return NAMESPACE + "." + id;
    }

    private static String trimmed(Object id) {
        return ((String) id).trim();
    }

    /**
     * Marks each row that has the same revision as the row before it (the next older one). A save always raises
     * the revision, and so does a revert, so only a snapshot of an unchanged item repeats one.
     *
     * @param newestFirst an item's history rows, newest first, as the history lists return them
     */
    static void markSnapshots(List<RevisionInfo> newestFirst) {
        for (int i = 0; i < newestFirst.size(); i++) {
            boolean repeat = i + 1 < newestFirst.size()
                    && newestFirst.get(i).getRevision() == newestFirst.get(i + 1).getRevision();
            newestFirst.get(i).setSnapshot(repeat);
        }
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

    /** The given IDs in order, without repeats, in chunks of at most CHUNK_SIZE. */
    static <T> List<List<T>> chunks(Collection<T> ids) {
        return chunks(ids, CHUNK_SIZE);
    }

    /** The given IDs in order, without repeats, in chunks of at most {@code size}. */
    static <T> List<List<T>> chunks(Collection<T> ids, int size) {
        List<T> unique = new ArrayList<>(new LinkedHashSet<>(ids));
        List<List<T>> chunks = new ArrayList<>();
        for (int from = 0; from < unique.size(); from += size) {
            chunks.add(new ArrayList<>(unique.subList(from, Math.min(unique.size(), from + size))));
        }
        return chunks;
    }

    // ========== Lists ==========

    /**
     * Read from the engine's table, not its channel cache: the names are all the list needs, and the cache loads every
     * channel's XML when it is cold after a restart.
     *
     * @param visible whether the user may see a channel, by its ID
     */
    List<HistoryItemInfo> listChannels(Predicate<String> visible) {
        Map<String, Summary> summaries = historySummaries("getChannelHistorySummaries");
        List<HistoryItemInfo> items = new ArrayList<>();
        for (Map<String, Object> row : SqlConfig.getInstance().getSqlSessionManager()
                .<Map<String, Object>>selectList(stmt("getAllChannelNames"))) {
            String id = trimmed(row.get("id"));
            if (visible.test(id)) {
                items.add(item(id, (String) row.get("name"), DeletedItemInfo.TYPE_CHANNEL, null, summaries));
            }
        }
        return items;
    }

    List<HistoryItemInfo> listCodeTemplates() throws Exception {
        Map<String, Summary> summaries = historySummaries("getCodeTemplateHistorySummaries");
        Map<String, String> libraryOf = new HashMap<>();
        for (CodeTemplateLibrary library : codeTemplateController.getLibraries(null, false)) {
            for (CodeTemplate reference : library.getCodeTemplates()) {
                libraryOf.put(reference.getId(), library.getName());
            }
        }
        List<HistoryItemInfo> items = new ArrayList<>();
        for (Map<String, Object> row : SqlConfig.getInstance().getSqlSessionManager()
                .<Map<String, Object>>selectList(stmt("getAllCodeTemplateNames"))) {
            String id = trimmed(row.get("id"));
            items.add(item(id, (String) row.get("name"), DeletedItemInfo.TYPE_CODE_TEMPLATE, libraryOf.get(id), summaries));
        }
        return items;
    }

    /** An item's history at a glance: its newest row's date, its rows, and its different revision numbers. */
    record Summary(long lastDate, int rows, int revisions) {
        static final Summary NONE = new Summary(0L, 0, 0);
    }

    static HistoryItemInfo item(String id, String name, String type, String library, Map<String, Summary> summaries) {
        Summary summary = summaries.getOrDefault(id, Summary.NONE);
        HistoryItemInfo info = new HistoryItemInfo();
        info.setItemId(id);
        info.setName(name);
        info.setType(type);
        info.setLibrary(library);
        info.setLastHistoryDate(summary.lastDate());
        info.setHistoryRows(summary.rows());
        info.setRevisions(summary.revisions());
        return info;
    }

    /** Item ID to its history summary, in one query for every item. */
    private static Map<String, Summary> historySummaries(String statement) {
        Map<String, Summary> summaries = new HashMap<>();
        for (Map<String, Object> row : SqlConfig.getInstance().getSqlSessionManager()
                .<Map<String, Object>>selectList(stmt(statement))) {
            Timestamp ts = (Timestamp) row.get("lastDate");
            summaries.put(trimmed(row.get("itemId")), new Summary(ts != null ? ts.getTime() : 0L,
                    count(row.get("rows")), count(row.get("revisions"))));
        }
        return summaries;
    }

    private static int count(Object value) {
        return value != null ? ((Number) value).intValue() : 0;
    }

    // ========== Snapshots ==========

    /** @param written receives the name of each channel a row was written for */
    SnapshotResult snapshotChannels(Collection<String> ids, boolean includeUnchanged, int userId, List<String> written) {
        return snapshot(ids, includeUnchanged, userId, written, channelController,
                "getChannelNames", "getChannelHistoryRevisions", "copyChannelsToHistory");
    }

    /** @param written receives the name of each code template a row was written for */
    SnapshotResult snapshotCodeTemplates(Collection<String> ids, boolean includeUnchanged, int userId, List<String> written) {
        return snapshot(ids, includeUnchanged, userId, written, codeTemplateController,
                "getCodeTemplateNames", "getCodeTemplateHistoryRevisions", "copyCodeTemplatesToHistory");
    }

    private SnapshotResult snapshot(Collection<String> ids, boolean includeUnchanged, int userId, List<String> written,
            Object engineLock, String namesStatement, String revisionsStatement, String copyStatement) {
        SnapshotResult result = new SnapshotResult();
        for (List<String> chunk : chunks(ids)) {
            try {
                snapshotChunk(chunk, includeUnchanged, userId, written, result, engineLock, namesStatement,
                        revisionsStatement, copyStatement);
            } catch (Exception e) {
                // ERROR, as stock OIE logs nothing below it. The chunk's transaction was rolled back: nothing of it written.
                log.error("Snapshot of {} items failed; none of them was written", chunk.size(), e);
                String reason = reason(e);
                for (String id : chunk) {
                    result.getFailed().add(id + ": " + reason);
                }
            }
        }
        return result;
    }

    /**
     * The items whose current revision already has a row in their history.
     *
     * @param current each item's revision in the engine's table (null if the engine has none)
     * @param history the (id, revision) pairs found in the plugin's table, as getChannelHistoryRevisions returns them
     */
    static Set<String> alreadyInHistory(Map<String, Integer> current, List<Map<String, Object>> history) {
        Map<String, Set<Integer>> found = new HashMap<>();
        for (Map<String, Object> row : history) {
            int revision = ((Number) row.get("revision")).intValue();
            found.computeIfAbsent(trimmed(row.get("id")), id -> new HashSet<>()).add(revision);
        }
        Set<String> inHistory = new HashSet<>();
        current.forEach((id, revision) -> {
            if (found.getOrDefault(id, Collections.emptySet()).contains(revision)) {
                inHistory.add(id);
            }
        });
        return inHistory;
    }

    /**
     * One chunk in one transaction, holding the engine controller's lock. The engine holds that same lock across both
     * steps of every save (writing its own table, then calling the plugin's save hook, which writes the history row)
     * and every delete (deleting its row, then calling the plugin's delete hook, which deletes the history). Holding it
     * here means no save or delete is half done while the chunk reads and copies. Without it a save landing between
     * its two steps leaves two rows for one revision, and a delete can leave a history row behind for an item that no
     * longer exists, which reappears if the item is restored from an export. A save waits for the chunk, about 2
     * seconds for 400 channels on Derby (measured 2026-12-09).
     */
    private static void snapshotChunk(List<String> chunk, boolean includeUnchanged, int userId, List<String> written,
            SnapshotResult result, Object engineLock, String namesStatement, String revisionsStatement,
            String copyStatement) {
        Map<String, Object> params = new HashMap<>();
        params.put("ids", chunk);
        synchronized (engineLock) {
            SqlSession session = SqlConfig.getInstance().getSqlSessionManager().openSession(false);
            try {
                Map<String, String> names = new LinkedHashMap<>();
                Map<String, Integer> revisions = new HashMap<>();
                for (Map<String, Object> row : session.<Map<String, Object>>selectList(stmt(namesStatement), params)) {
                    String id = trimmed(row.get("id"));
                    names.put(id, (String) row.get("name"));
                    revisions.put(id, (Integer) row.get("revision"));
                }
                Set<String> upToDate = new HashSet<>();
                Set<Integer> wanted = new HashSet<>(revisions.values());
                wanted.remove(null);
                if (!includeUnchanged && !wanted.isEmpty()) {
                    Map<String, Object> query = new HashMap<>();
                    query.put("ids", new ArrayList<>(names.keySet()));
                    query.put("revisions", new ArrayList<>(wanted));
                    upToDate = alreadyInHistory(revisions,
                            session.<Map<String, Object>>selectList(stmt(revisionsStatement), query));
                }
                List<String> copy = new ArrayList<>();
                for (String id : chunk) {
                    if (names.containsKey(id) && !upToDate.contains(id)) {
                        copy.add(id);
                    }
                }
                if (!copy.isEmpty()) {
                    Map<String, Object> insert = new HashMap<>();
                    insert.put("ids", copy);
                    insert.put("userId", userId);
                    insert.put("dateCreated", new Timestamp(System.currentTimeMillis()));
                    int rows = session.insert(stmt(copyStatement), insert);
                    if (rows != copy.size()) {
                        throw new IllegalStateException("copied " + rows + " rows for " + copy.size() + " items");
                    }
                }
                session.commit();

                result.setSnapshotted(result.getSnapshotted() + copy.size());
                result.setUnchanged(result.getUnchanged() + upToDate.size());
                for (String id : copy) {
                    written.add(names.get(id));
                }
                for (String id : chunk) {
                    if (!names.containsKey(id)) {
                        result.getFailed().add(id + ": no longer exists");
                    }
                }
            } finally {
                session.close(); // without a commit, this rolls the chunk back
            }
        }
    }
}
