// SPDX-FileCopyrightText: Copyright 2026 Diridium Technologies Inc.
// SPDX-License-Identifier: MPL-2.0

package com.diridium;

import static org.junit.Assert.*;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.Test;

import com.mirth.connect.client.core.ClientException;

/**
 * The prune and multi-purge endpoints: the checks come before the work, and a request that did its work writes one
 * event after it, FAILURE when any part failed. The work and the events go into one log, in the order they happen.
 * The engine's MirthApiException needs a JAX-RS runtime that the unit tests don't have, so a refusal shows here as
 * a RuntimeException (see ChannelRefusalsTest).
 */
public class PruneEndpointsTest {

    private final List<String> log = new ArrayList<>();
    private final List<Map<String, String>> events = new ArrayList<>();

    private PruneEndpoints endpoints(boolean restricted, Set<String> outside, HistoryPruner pruner) {
        ChannelRefusals refusals = new ChannelRefusals(() -> restricted, outside::contains, attributes -> {
            events.add(attributes);
            log.add("event FAILURE");
        });
        return new PruneEndpoints(pruner, refusals, (attributes, outcome) -> {
            events.add(attributes);
            log.add("event " + outcome);
        });
    }

    private static Map<Long, DeletedItemInfo> deleted(Collection<Long> ids, String prefix) {
        Map<Long, DeletedItemInfo> found = new LinkedHashMap<>();
        for (long id : List.of(1L, 2L)) {
            if (ids.contains(id)) {
                DeletedItemInfo info = new DeletedItemInfo();
                info.setId(id);
                info.setItemId(prefix + id);
                info.setName("Old " + prefix + id);
                found.put(id, info);
            }
        }
        return found;
    }

    /**
     * A pruner that logs its work: a prune deletes 5 rows of 2 items and reports the failures given; the deleted
     * snapshots of each type are rows 1 and 2 (channels c1 and c2, code templates t1 and t2); a purge fails when
     * purgeFails is set.
     */
    private HistoryPruner pruner(List<String> pruneFailures, boolean purgeFails) {
        return new HistoryPruner(null, null) {
            private Pruned pruned(String what, Collection<String> ids) {
                log.add(what + " " + ids);
                PruneResult result = new PruneResult();
                result.setRows(5);
                result.setItems(2);
                result.getFailed().addAll(pruneFailures);
                return new Pruned(result, List.of("Feed A", "Feed B"));
            }

            private int purged(String what, Collection<Long> ids) {
                log.add(what + " " + ids + locked());
                if (purgeFails) {
                    throw new IllegalStateException("database down");
                }
                return ids.size();
            }

            @Override
            Pruned pruneChannels(Collection<String> ids, Rule rule) {
                return pruned("prune channels", ids);
            }

            @Override
            Pruned pruneCodeTemplates(Collection<String> ids, Rule rule) {
                return pruned("prune code templates", ids);
            }

            @Override
            Map<Long, DeletedItemInfo> findDeletedChannels(Collection<Long> ids) {
                log.add("find channels" + locked());
                return deleted(ids, "c");
            }

            @Override
            Map<Long, DeletedItemInfo> findDeletedCodeTemplates(Collection<Long> ids) {
                log.add("find code templates" + locked());
                return deleted(ids, "t");
            }

            @Override
            int purgeDeletedChannels(Collection<Long> ids) {
                return purged("purge channels", ids);
            }

            @Override
            int purgeDeletedCodeTemplates(Collection<Long> ids) {
                return purged("purge code templates", ids);
            }
        };
    }

    private static String locked() {
        return Thread.holdsLock(HistoryPruner.PURGE_LOCK) ? " locked" : "";
    }

    private static Set<String> set(String... ids) {
        return new LinkedHashSet<>(List.of(ids));
    }

    private static Set<Long> rows(Long... ids) {
        return new LinkedHashSet<>(List.of(ids));
    }

    @Test
    public void testAPruneWritesOneEventAfterItsWork() throws ClientException {
        PruneResult result = endpoints(false, Set.of(), pruner(List.of(), false))
                .pruneChannels(set("c1", "c2"), HistoryPruner.KEEP_REVISIONS, 3, 0);
        assertEquals(5, result.getRows());
        assertEquals(List.of("prune channels [c1, c2]", "event SUCCESS"), log);
        assertEquals("5", events.get(0).get("Channel history rows pruned"));
        assertEquals("Feed A, Feed B", events.get(0).get("Pruned"));
    }

    @Test
    public void testACodeTemplatePruneWritesOneEventAfterItsWork() throws ClientException {
        assertEquals(5, endpoints(true, Set.of("t1"), pruner(List.of(), false))
                .pruneCodeTemplates(set("t1"), HistoryPruner.OLDER_THAN, 0, 86_400_000L).getRows());
        // Channel restrictions don't apply to code templates.
        assertEquals(List.of("prune code templates [t1]", "event SUCCESS"), log);
        assertEquals("5", events.get(0).get("Code template history rows pruned"));
    }

    @Test
    public void testAPruneNamingNoItemsPrunesAnEmptySet() throws ClientException {
        endpoints(false, Set.of(), pruner(List.of(), false)).pruneChannels(null, HistoryPruner.KEEP_REVISIONS, 3, 0);
        assertEquals(List.of("prune channels []", "event SUCCESS"), log);
    }

    @Test
    public void testAPruneWithAFailedChunkWritesAFailureEvent() throws ClientException {
        PruneResult result = endpoints(false, Set.of(), pruner(List.of("c2: SQLException: deadlock"), false))
                .pruneChannels(set("c1", "c2"), HistoryPruner.KEEP_REVISIONS, 3, 0);
        assertEquals(List.of("c2: SQLException: deadlock"), result.getFailed());
        assertEquals(List.of("prune channels [c1, c2]", "event FAILURE"), log);
        assertEquals("1", events.get(0).get("Failed"));
    }

    @Test
    public void testAPruneNamingARestrictedChannelIsRefusedBeforeAnyWork() {
        assertThrows(RuntimeException.class, () -> endpoints(true, Set.of("c2"), pruner(List.of(), false))
                .pruneChannels(set("c1", "c2"), HistoryPruner.KEEP_REVISIONS, 3, 0));
        assertEquals(List.of("event FAILURE"), log);
        assertEquals("Prune channel history", events.get(0).get("Refused"));
    }

    @Test
    public void testAPruneWithNoUsableRuleDoesNoWork() {
        assertThrows(RuntimeException.class, () -> endpoints(false, Set.of(), pruner(List.of(), false))
                .pruneChannels(set("c1"), HistoryPruner.KEEP_REVISIONS, 0, 0));
        assertEquals(List.of(), log);
    }

    @Test
    public void testAPurgeWritesOneEventAfterItsWorkNamingWhatItPurged() throws ClientException {
        assertEquals(2, endpoints(false, Set.of(), pruner(List.of(), false)).purgeDeletedChannels(rows(1L, 2L)));
        assertEquals(List.of("find channels locked", "purge channels [1, 2] locked", "event SUCCESS"), log);
        assertEquals("Old c1, Old c2", events.get(0).get("Purged"));
    }

    @Test
    public void testACodeTemplatePurgeWritesOneEventAfterItsWork() throws ClientException {
        assertEquals(1, endpoints(false, Set.of(), pruner(List.of(), false)).purgeDeletedCodeTemplates(rows(2L)));
        assertEquals(List.of("find code templates locked", "purge code templates [2] locked", "event SUCCESS"), log);
        assertEquals("Old t2", events.get(0).get("Purged"));
    }

    @Test
    public void testAnUnrestrictedPurgeOfASnapshotAlreadyGoneGoesAhead() throws ClientException {
        endpoints(false, Set.of(), pruner(List.of(), false)).purgeDeletedChannels(rows(1L, 9L));
        assertEquals(List.of("find channels locked", "purge channels [1, 9] locked", "event SUCCESS"), log);
    }

    @Test
    public void testARestrictedPurgeOfSnapshotsInsideTheRestrictionsGoesAhead() throws ClientException {
        endpoints(true, Set.of("c9"), pruner(List.of(), false)).purgeDeletedChannels(rows(1L, 2L));
        assertEquals(List.of("find channels locked", "purge channels [1, 2] locked", "event SUCCESS"), log);
    }

    @Test
    public void testAPurgeThatFailsIsReportedAndWritesNoEvent() {
        // The purge runs in one transaction, so a failure deleted nothing and there is nothing to record.
        assertThrows(ClientException.class, () -> endpoints(false, Set.of(), pruner(List.of(), true))
                .purgeDeletedChannels(rows(1L, 2L)));
        assertThrows(ClientException.class, () -> endpoints(false, Set.of(), pruner(List.of(), true))
                .purgeDeletedCodeTemplates(rows(1L)));
        assertEquals(List.of("find channels locked", "purge channels [1, 2] locked", "find code templates locked",
                "purge code templates [1] locked"), log);
    }

    @Test
    public void testARestrictedPurgeIsRefusedWholeWhenAnySnapshotIsOutsideOrMissing() {
        assertThrows(RuntimeException.class, () -> endpoints(true, Set.of("c2"), pruner(List.of(), false))
                .purgeDeletedChannels(rows(1L, 2L)));
        assertThrows(RuntimeException.class, () -> endpoints(true, Set.of(), pruner(List.of(), false))
                .purgeDeletedChannels(rows(1L, 9L)));
        assertEquals(List.of("find channels locked", "event FAILURE", "find channels locked", "event FAILURE"), log);
    }
}
