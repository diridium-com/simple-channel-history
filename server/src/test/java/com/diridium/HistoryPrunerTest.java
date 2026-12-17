// SPDX-FileCopyrightText: Copyright 2026 Diridium Technologies Inc.
// SPDX-License-Identifier: MPL-2.0

package com.diridium;

import static org.junit.Assert.*;

import java.io.FileInputStream;
import java.io.InputStream;
import java.nio.file.Paths;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

import org.apache.ibatis.builder.xml.XMLMapperBuilder;
import org.apache.ibatis.mapping.BoundSql;
import org.apache.ibatis.session.Configuration;
import org.junit.Test;

import com.mirth.connect.model.ServerEvent.Outcome;

public class HistoryPrunerTest {

    private static String refusal(String rule, int keep, long before) {
        try {
            HistoryPruner.Rule.parse(rule, keep, before);
            return null;
        } catch (IllegalArgumentException e) {
            return e.getMessage();
        }
    }

    @Test
    public void testKeepRevisionsNeedsAtLeastOne() {
        assertNull(refusal("keepRevisions", 1, 0));
        assertNull(refusal("keepRevisions", 10, 0));
        assertEquals("Rule keepRevisions needs keep of at least 1; nothing was pruned.", refusal("keepRevisions", 0, 0));
        assertNotNull(refusal("keepRevisions", -3, 5));
        // 'before' is not what this rule reads, so it can't make a missing 'keep' valid.
        assertNotNull(refusal("keepRevisions", 0, 1_700_000_000_000L));
    }

    @Test
    public void testOlderThanNeedsADateAboveZero() {
        assertNull(refusal("olderThan", 0, 1));
        assertNull(refusal("olderThan", 0, 1_700_000_000_000L));
        assertEquals("Rule olderThan needs before above 0; nothing was pruned.", refusal("olderThan", 0, 0));
        assertNotNull(refusal("olderThan", 5, -1));
        // 'keep' is not what this rule reads.
        assertNotNull(refusal("olderThan", 5, 0));
    }

    @Test
    public void testAnyOtherRuleIsRefused() {
        assertEquals("Rule must be keepRevisions or olderThan; nothing was pruned.", refusal(null, 5, 5));
        assertNotNull(refusal("", 5, 5));
        assertNotNull(refusal("KEEPREVISIONS", 5, 5));
        assertNotNull(refusal("deleteAll", 5, 5));
    }

    @Test
    public void testRuleIsDescribedForTheEventLog() {
        assertEquals("keep the newest 3 revisions", HistoryPruner.Rule.parse("keepRevisions", 3, 0).describe());
        // The date is an instant in UTC, the same text whatever the server's time zone.
        assertEquals("older than 1970-01-02T00:00:00Z",
                HistoryPruner.Rule.parse("olderThan", 0, 86_400_000L).describe());
        assertEquals("older than 2026-09-13T06:00:00.250Z",
                HistoryPruner.Rule.parse("olderThan", 0, 1_789_279_200_250L).describe());
    }

    @Test
    public void testResultsAddUp() {
        PruneResult total = new PruneResult();
        PruneResult first = new PruneResult();
        first.setRows(4);
        first.setItems(1);
        first.getFailed().add("A: boom");
        PruneResult second = new PruneResult();
        second.setRows(3);
        second.setItems(2);
        second.setFailed(null); // a result decoded without a failed list adds nothing
        PruneResult third = new PruneResult();
        third.setFailed(new ArrayList<>(List.of("B: the delete failed")));
        total.add(first);
        total.add(second);
        total.add(third);
        assertEquals(7, total.getRows());
        assertEquals(3, total.getItems());
        assertEquals(List.of("A: boom", "B: the delete failed"), total.getFailed());
        assertEquals(0, new PruneResult().getRows());
        assertTrue(new PruneResult().getFailed().isEmpty());
    }

    @Test
    public void testPruneEventGivesTheRuleTheCountsTheFailuresAndTheNames() {
        PruneResult result = new PruneResult();
        result.setRows(4);
        result.setItems(2);
        result.getFailed().add("x: no");
        Map<String, String> event = HistoryPruner.pruneEvent("Channel history rows pruned",
                HistoryPruner.Rule.parse("keepRevisions", 2, 0),
                new HistoryPruner.Pruned(result, List.of("Lab In", "ADT")));
        assertEquals("[Channel history rows pruned, Rule, Items affected, Failed, Pruned]", event.keySet().toString());
        assertEquals("4", event.get("Channel history rows pruned"));
        assertEquals("keep the newest 2 revisions", event.get("Rule"));
        assertEquals("2", event.get("Items affected"));
        assertEquals("1", event.get("Failed"));
        assertEquals("Lab In, ADT", event.get("Pruned"));
    }

    @Test
    public void testAPruneThatDeletedNothingNamesNoItems() {
        Map<String, String> event = HistoryPruner.pruneEvent("n", HistoryPruner.Rule.parse("keepRevisions", 2, 0),
                new HistoryPruner.Pruned(new PruneResult(), List.of()));
        assertFalse(event.containsKey("Pruned"));
    }

    @Test
    public void testAnItemNoLongerFoundIsNamedByItsId() {
        LinkedHashSet<String> ids = new LinkedHashSet<>(List.of("c1", "c2", "c3"));
        Map<String, String> found = Map.of("c1", "Lab In", "c3", "ADT");
        assertEquals(List.of("Lab In", "c2", "ADT"), HistoryPruner.namesInOrder(ids, found));
    }

    @Test
    public void testTheOutcomeIsFailureWhenAnyPartFailed() {
        assertEquals(Outcome.SUCCESS, HistoryPruner.outcome(List.of()));
        assertEquals(Outcome.FAILURE, HistoryPruner.outcome(List.of("c1: no")));
    }

    private static DeletedItemInfo named(String name) {
        DeletedItemInfo info = new DeletedItemInfo();
        info.setName(name);
        return info;
    }

    @Test
    public void testPurgeEventGivesTheCountAndTheNames() {
        Map<String, String> event = HistoryPruner.purgeEvent("Deleted channel snapshots purged", 2,
                List.of(named("A"), named("B")));
        assertEquals("2", event.get("Deleted channel snapshots purged"));
        assertEquals("A, B", event.get("Purged"));
        assertFalse("no names, no attribute", HistoryPruner.purgeEvent("n", 0, List.of()).containsKey("Purged"));
    }

    // ---- sqlmap.xml: the statements HistoryPruner calls are the ones the mapper defines

    private static Configuration mapper() throws Exception {
        Configuration configuration = new Configuration();
        String file = Paths.get("..", "package", "resources", "sqlmap.xml").toString();
        try (InputStream in = new FileInputStream(file)) {
            new XMLMapperBuilder(in, configuration, file, configuration.getSqlFragments()).parse();
        }
        return configuration;
    }

    private static String sql(Configuration configuration, String id, Map<String, Object> params) {
        BoundSql bound = configuration.getMappedStatement("ChannelHistory." + id).getBoundSql(params);
        return bound.getSql().replaceAll("\\s+", " ").replaceAll(" ?, ?", ",").trim();
    }

    @Test
    public void testPruneReadsTheKeysWithoutTheXmlAndDeletesByRowId() throws Exception {
        Configuration configuration = mapper();
        Map<String, Object> params = new HashMap<>();
        params.put("ids", List.of("a", "b"));
        assertEquals("SELECT id,channel_id AS item_id,revision,date_created FROM channel_history WHERE channel_id IN ( ?,? )",
                sql(configuration, "getChannelPruneRows", params));
        assertEquals("SELECT id,code_template_id AS item_id,revision,date_created FROM code_template_history "
                + "WHERE code_template_id IN ( ?,? )", sql(configuration, "getCodeTemplatePruneRows", params));
        params.put("ids", List.of(1L, 2L, 3L));
        assertEquals("DELETE FROM channel_history WHERE id IN ( ?,?,? )", sql(configuration, "deleteChannelHistoryRows", params));
        assertEquals("DELETE FROM code_template_history WHERE id IN ( ?,?,? )",
                sql(configuration, "deleteCodeTemplateHistoryRows", params));
    }

    @Test
    public void testRowsAreReadWithTheItemTrimmedAndAMissingDateKept() {
        Map<String, Object> dated = new HashMap<>();
        dated.put("id", 7L);
        dated.put("itemId", "abc ");
        dated.put("revision", 3);
        dated.put("dateCreated", new Timestamp(86_400_000L));
        Map<String, Object> undated = new HashMap<>(dated);
        undated.put("id", 8L);
        undated.put("dateCreated", null);
        assertEquals(List.of(new PruneRules.Row(7, "abc", 3, 86_400_000L), new PruneRules.Row(8, "abc", 3, null)),
                HistoryPruner.rows(List.of(dated, undated)));
    }

    @Test
    public void testPruneChunksAreSmallerThanSnapshotChunks() {
        int size = HistoryPruner.PRUNE_CHUNK_SIZE;
        assertTrue("a prune chunk reads its items' rows into memory", size < HistorySnapshots.CHUNK_SIZE);
        List<String> ids = new ArrayList<>();
        for (int i = 0; i < 2 * size + 50; i++) {
            ids.add("c" + i);
        }
        List<List<String>> chunks = HistorySnapshots.chunks(ids, size);
        assertEquals(List.of(size, size, 50), chunks.stream().map(List::size).toList());
    }

    @Test
    public void testPurgeStatementsTakeAListOfRowIds() throws Exception {
        Configuration configuration = mapper();
        Map<String, Object> params = new HashMap<>();
        params.put("ids", List.of(1L, 2L, 3L));
        assertEquals("DELETE FROM deleted_channel WHERE id IN ( ?,?,? )", sql(configuration, "purgeDeletedChannels", params));
        assertEquals("DELETE FROM deleted_code_template WHERE id IN ( ?,?,? )", sql(configuration, "purgeDeletedCodeTemplates", params));
        assertTrue(sql(configuration, "getDeletedChannelsByIds", params).endsWith("WHERE id IN ( ?,?,? )"));
        assertTrue(sql(configuration, "getDeletedCodeTemplatesByIds", params).endsWith("WHERE id IN ( ?,?,? )"));
    }
}
