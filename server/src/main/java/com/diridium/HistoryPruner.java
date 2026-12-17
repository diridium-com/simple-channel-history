// SPDX-FileCopyrightText: Copyright 2026 Diridium Technologies Inc.
// SPDX-License-Identifier: MPL-2.0

package com.diridium;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.apache.ibatis.session.SqlSession;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.mirth.connect.model.ServerEvent.Outcome;
import com.mirth.connect.server.controllers.ChannelController;
import com.mirth.connect.server.controllers.CodeTemplateController;
import com.mirth.connect.server.util.SqlConfig;

/**
 * The Prune tab's server side: deleting the history rows a rule selects, for chosen channels or code templates, in
 * the database (sqlmap.xml, "Prune"), and purging several deleted-item snapshots at once.
 */
class HistoryPruner {

    private static final Logger log = LoggerFactory.getLogger(HistoryPruner.class);

    private static final String NAMESPACE = "ChannelHistory";

    static final String KEEP_REVISIONS = "keepRevisions";
    static final String OLDER_THAN = "olderThan";

    /** What decides which rows go: the newest {@code keep} revisions stay, or rows older than {@code before} go. */
    static final class Rule {
        private enum Kind { KEEP_NEWEST, OLDER_THAN_DATE }

        private final Kind kind;
        private final int keep;
        private final long before;

        private Rule(Kind kind, int keep, long before) {
            this.kind = kind;
            this.keep = keep;
            this.before = before;
        }

        /**
         * @param before milliseconds since 1970
         * @throws IllegalArgumentException with the text to send the user, if the parameters name no rule
         */
        static Rule parse(String rule, int keep, long before) {
            if (KEEP_REVISIONS.equals(rule)) {
                if (keep < 1) {
                    throw new IllegalArgumentException("Rule keepRevisions needs keep of at least 1; nothing was pruned.");
                }
                return new Rule(Kind.KEEP_NEWEST, keep, 0);
            }
            if (OLDER_THAN.equals(rule)) {
                if (before <= 0) {
                    throw new IllegalArgumentException("Rule olderThan needs before above 0; nothing was pruned.");
                }
                return new Rule(Kind.OLDER_THAN_DATE, 0, before);
            }
            throw new IllegalArgumentException("Rule must be " + KEEP_REVISIONS + " or " + OLDER_THAN + "; nothing was pruned.");
        }

        /** For the event log. The date is an instant in UTC, so it reads the same whatever the server's time zone. */
        String describe() {
            return kind == Kind.KEEP_NEWEST ? "keep the newest " + keep + " revisions"
                    : "older than " + Instant.ofEpochMilli(before);
        }

        /** True for "keep the newest N revisions", false for "older than a date". */
        boolean keepsRevisions() {
            return kind == Kind.KEEP_NEWEST;
        }

        /** For keepRevisions: how many of the newest revisions to keep. */
        int keep() {
            return keep;
        }

        /** For olderThan: rows created before this, in milliseconds since 1970, are deleted. */
        long before() {
            return before;
        }
    }

    private final ChannelController channelController;
    private final CodeTemplateController codeTemplateController;

    HistoryPruner(ChannelController channelController, CodeTemplateController codeTemplateController) {
        this.channelController = channelController;
        this.codeTemplateController = codeTemplateController;
    }

    private static String stmt(String id) {
        return NAMESPACE + "." + id;
    }

    /**
     * Items per chunk when pruning. Each chunk reads its items' history rows (keys only) into memory and holds the
     * engine controller's lock while it deletes, so its cost follows its rows, not its items. On PostgreSQL
     * (2026-12-12), with 100 channels of 2,048 revisions each (204,800 rows), saves waited throughout the prune and
     * the keys took about 130 MB of the default 256 MB heap.
     */
    // ponytail: rows per chunk are unbounded, near the default heap at about 200,000; add a row budget per chunk,
    // or rank the revisions in SQL, if real histories grow that big.
    static final int PRUNE_CHUNK_SIZE = 100;

    // ========== Prune ==========

    /** A prune's result, and the names of the items that lost rows, for its event. */
    record Pruned(PruneResult result, List<String> names) {
    }

    /** What a prune returns: the result, and the IDs of the items that lost rows. */
    private record Run(PruneResult result, Set<String> itemIds) {
    }

    PruneResult previewChannels(Collection<String> ids, Rule rule) {
        return preview(ids, rule, "getChannelPruneRows");
    }

    PruneResult previewCodeTemplates(Collection<String> ids, Rule rule) {
        return preview(ids, rule, "getCodeTemplatePruneRows");
    }

    Pruned pruneChannels(Collection<String> ids, Rule rule) {
        Run run = prune(ids, rule, channelController, "getChannelPruneRows", "deleteChannelHistoryRows");
        return new Pruned(run.result(), names(run.itemIds(), "getChannelNames"));
    }

    Pruned pruneCodeTemplates(Collection<String> ids, Rule rule) {
        Run run = prune(ids, rule, codeTemplateController, "getCodeTemplatePruneRows", "deleteCodeTemplateHistoryRows");
        return new Pruned(run.result(), names(run.itemIds(), "getCodeTemplateNames"));
    }

    /**
     * The names of these items, in this order, for the event; an item no longer found keeps its ID. The rows are
     * already deleted when this runs, so a failed lookup names the items by ID rather than failing the request.
     */
    private static List<String> names(Set<String> itemIds, String namesStatement) {
        Map<String, String> found = new HashMap<>();
        try {
            for (List<String> chunk : Chunks.of(itemIds)) {
                for (Map<String, Object> row : SqlConfig.getInstance().getSqlSessionManager()
                        .<Map<String, Object>>selectList(stmt(namesStatement), idParams(chunk))) {
                    found.put(((String) row.get("id")).trim(), (String) row.get("name"));
                }
            }
        } catch (Exception e) {
            log.error("Could not look up the names of the pruned items; the event names them by ID", e);
        }
        return namesInOrder(itemIds, found);
    }

    /** Each ID's name from found, or the ID itself when found has none. */
    static List<String> namesInOrder(Collection<String> itemIds, Map<String, String> found) {
        List<String> names = new ArrayList<>(itemIds.size());
        for (String id : itemIds) {
            names.add(found.getOrDefault(id, id));
        }
        return names;
    }

    /** Counts what the rule would delete. Reads without a transaction or the lock, and deletes nothing. */
    private static PruneResult preview(Collection<String> ids, Rule rule, String rowsStatement) {
        PruneResult result = new PruneResult();
        for (List<String> chunk : Chunks.of(ids, PRUNE_CHUNK_SIZE)) {
            try {
                PruneRules.Selection selection = PruneRules.select(
                        rows(SqlConfig.getInstance().getSqlSessionManager().selectList(stmt(rowsStatement), idParams(chunk))),
                        rule);
                result.setRows(result.getRows() + selection.ids().size());
                result.setItems(result.getItems() + selection.items());
            } catch (Exception e) {
                failed(result, chunk, "Preview of a prune", e);
            }
        }
        return result;
    }

    private static Run prune(Collection<String> ids, Rule rule, Object engineLock, String rowsStatement,
            String deleteStatement) {
        PruneResult result = new PruneResult();
        Set<String> itemIds = new LinkedHashSet<>();
        for (List<String> chunk : Chunks.of(ids, PRUNE_CHUNK_SIZE)) {
            try {
                itemIds.addAll(pruneChunk(chunk, rule, result, engineLock, rowsStatement, deleteStatement));
            } catch (Exception e) {
                failed(result, chunk, "Prune", e); // the chunk's transaction was rolled back: nothing of it deleted
            }
        }
        return new Run(result, itemIds);
    }

    /** ERROR, as stock OIE logs nothing below it; each of the chunk's items is reported with the root cause. */
    private static void failed(PruneResult result, List<String> chunk, String what, Exception e) {
        log.error("{} of {} items failed", what, chunk.size(), e);
        Chunks.addFailures(result.getFailed(), chunk, e);
    }

    private static Map<String, Object> idParams(List<?> ids) {
        Map<String, Object> params = new HashMap<>();
        params.put("ids", ids);
        return params;
    }

    /** The rows a prune statement returned (pruneRowResult in sqlmap.xml), as PruneRules reads them. */
    static List<PruneRules.Row> rows(List<Map<String, Object>> found) {
        List<PruneRules.Row> rows = new ArrayList<>(found.size());
        for (Map<String, Object> row : found) {
            Timestamp date = (Timestamp) row.get("dateCreated");
            rows.add(new PruneRules.Row((Long) row.get("id"), ((String) row.get("itemId")).trim(),
                    (Integer) row.get("revision"), date != null ? date.getTime() : null));
        }
        return rows;
    }

    /**
     * One chunk in one transaction, holding the engine controller's lock, as HistorySnapshots does: the engine holds
     * it across both steps of every save and delete, so a prune never sees a save half done, and the rows read are
     * the rows the deletes find. The deletes go by row ID, 1,000 at a time.
     *
     * @return the IDs of the items that lost rows
     */
    private static Set<String> pruneChunk(List<String> chunk, Rule rule, PruneResult result, Object engineLock,
            String rowsStatement, String deleteStatement) {
        synchronized (engineLock) {
            SqlSession session = SqlConfig.getInstance().getSqlSessionManager().openSession(false);
            try {
                PruneRules.Selection selection = PruneRules.select(
                        rows(session.selectList(stmt(rowsStatement), idParams(chunk))), rule);
                int rows = 0;
                for (List<Long> part : Chunks.of(selection.ids())) {
                    rows += session.delete(stmt(deleteStatement), idParams(part));
                }
                session.commit();
                result.setRows(result.getRows() + rows);
                result.setItems(result.getItems() + (rows == 0 ? 0 : selection.items()));
                return rows == 0 ? Set.of() : selection.itemIds();
            } finally {
                session.close(); // without a commit, this rolls the chunk back
            }
        }
    }

    // ========== Purge several deleted items ==========

    /**
     * Held from the lookup to the delete of every purge, single or several, so a purge's event names only the
     * snapshots it deleted: no other purge on this engine deletes one in between.
     */
    // ponytail: one lock per engine, held across database calls that have no query timeout, so a purge stuck in the
    // database holds up every other purge on the engine; if a purge is ever seen waiting on one that never finishes,
    // set a query timeout on the purge statements or take the lock with a timeout.
    static final Object PURGE_LOCK = new Object();

    /** The deleted channel snapshots among these row IDs, by row ID, with the channel's ID and name. */
    Map<Long, DeletedItemInfo> findDeletedChannels(Collection<Long> ids) {
        return findDeleted(ids, "getDeletedChannelsByIds", "channelId");
    }

    Map<Long, DeletedItemInfo> findDeletedCodeTemplates(Collection<Long> ids) {
        return findDeleted(ids, "getDeletedCodeTemplatesByIds", "codeTemplateId");
    }

    private static Map<Long, DeletedItemInfo> findDeleted(Collection<Long> ids, String statement, String itemKey) {
        Map<Long, DeletedItemInfo> found = new LinkedHashMap<>();
        for (List<Long> chunk : Chunks.of(ids)) {
            Map<String, Object> params = new HashMap<>();
            params.put("ids", chunk);
            for (Map<String, Object> row : SqlConfig.getInstance().getSqlSessionManager()
                    .<Map<String, Object>>selectList(stmt(statement), params)) {
                DeletedItemInfo info = new DeletedItemInfo();
                info.setId((Long) row.get("id"));
                info.setItemId((String) row.get(itemKey));
                info.setName((String) row.get("name"));
                found.put(info.getId(), info);
            }
        }
        return found;
    }

    /**
     * @return the rows deleted. One statement per chunk, all in one transaction: a failure deletes nothing, so the
     *         request reports it as a whole.
     */
    int purgeDeletedChannels(Collection<Long> ids) {
        return purge(ids, "purgeDeletedChannels");
    }

    int purgeDeletedCodeTemplates(Collection<Long> ids) {
        return purge(ids, "purgeDeletedCodeTemplates");
    }

    private static int purge(Collection<Long> ids, String statement) {
        SqlSession session = SqlConfig.getInstance().getSqlSessionManager().openSession(false);
        try {
            int purged = 0;
            for (List<Long> chunk : Chunks.of(ids)) {
                purged += session.delete(stmt(statement), idParams(chunk));
            }
            session.commit();
            log.info("Purged {} deleted snapshot(s) with {}", purged, statement);
            return purged;
        } finally {
            session.close(); // without a commit, this rolls the purge back
        }
    }

    // ========== Events ==========

    /** The attributes of the one event a prune request writes: the counts, the rule and the items that lost rows. */
    static Map<String, String> pruneEvent(String countLabel, Rule rule, Pruned pruned) {
        PruneResult result = pruned.result();
        Map<String, String> attributes = new LinkedHashMap<>();
        attributes.put(countLabel, String.valueOf(result.getRows()));
        attributes.put("Rule", rule.describe());
        attributes.put("Items affected", String.valueOf(result.getItems()));
        attributes.put("Failed", String.valueOf(result.getFailed().size()));
        if (!pruned.names().isEmpty()) {
            attributes.put("Pruned", String.join(", ", pruned.names()));
        }
        return attributes;
    }

    /** A bulk request's event outcome: FAILURE when any part of it failed, as the "Failed" attribute counts. */
    static Outcome outcome(List<String> failed) {
        return failed.isEmpty() ? Outcome.SUCCESS : Outcome.FAILURE;
    }

    /** The attributes of the one event a multi-purge request writes: the count and the names purged. */
    static Map<String, String> purgeEvent(String countLabel, int purged, Collection<DeletedItemInfo> found) {
        Map<String, String> attributes = new LinkedHashMap<>();
        attributes.put(countLabel, String.valueOf(purged));
        List<String> names = found.stream().map(DeletedItemInfo::getName).toList();
        if (!names.isEmpty()) {
            attributes.put("Purged", String.join(", ", names));
        }
        return attributes;
    }
}
