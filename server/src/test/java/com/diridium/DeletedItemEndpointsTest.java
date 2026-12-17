// SPDX-FileCopyrightText: Copyright 2026 Diridium Technologies Inc.
// SPDX-License-Identifier: MPL-2.0

package com.diridium;

import static org.junit.Assert.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.Test;
import org.junit.function.ThrowingRunnable;

import com.mirth.connect.client.core.ClientException;

/**
 * The Deleted Items endpoints for one snapshot: the restriction check, the purge lock, a failed lookup, and the event
 * after the purge, in one log in the order they happen. The engine's MirthApiException needs a JAX-RS runtime that
 * the unit tests don't have, so a refusal shows here as a RuntimeException (see ChannelRefusalsTest).
 */
public class DeletedItemEndpointsTest {

    private final List<String> log = new ArrayList<>();
    private final List<Map<String, String>> events = new ArrayList<>();

    /**
     * A refusal: the engine's MirthApiException, whose construction throws here (see the class comment), so the
     * check is that the exception comes from building it, not from something else such as a null.
     */
    private static void assertRefused(ThrowingRunnable request) {
        RuntimeException e = assertThrows(RuntimeException.class, request);
        if (e instanceof javax.ws.rs.WebApplicationException) {
            return; // the refusal itself, where a JAX-RS runtime can build it
        }
        boolean fromRefusal = false;
        for (StackTraceElement frame : e.getStackTrace()) {
            fromRefusal |= frame.getClassName().endsWith("MirthApiException");
        }
        assertTrue("not a refusal: " + e, fromRefusal);
    }

    /**
     * Deleted channel c1 is row 1 and code template t1 is row 1; row 2 is found, but someone else purged it before
     * the delete, so the delete finds nothing. The lookups fail when broken is set; the other reads and the deletes
     * fail when workFails is set.
     */
    private DeletedItemStore store(boolean broken, boolean workFails) {
        return new DeletedItemStore() {
            private DeletedItemInfo info(long id, String itemId) {
                log.add("look up " + itemId.charAt(0) + id + (Thread.holdsLock(HistoryPruner.PURGE_LOCK) ? " locked" : ""));
                if (broken) {
                    throw new IllegalStateException("database down");
                }
                if (id != 1 && id != 2) {
                    return null;
                }
                DeletedItemInfo info = new DeletedItemInfo();
                info.setId(id);
                info.setItemId(itemId);
                info.setName("Old " + itemId);
                return info;
            }

            private int purge(String what, long id) {
                log.add("purge " + what + id + (Thread.holdsLock(HistoryPruner.PURGE_LOCK) ? " locked" : ""));
                failWork();
                return id == 2 ? 0 : 1;
            }

            private void failWork() {
                if (workFails) {
                    throw new IllegalStateException("database down");
                }
            }

            @Override
            public List<DeletedItemInfo> getDeletedChannels() {
                failWork();
                List<DeletedItemInfo> items = new ArrayList<>();
                for (String id : List.of("c1", "c2")) {
                    DeletedItemInfo info = new DeletedItemInfo();
                    info.setItemId(id);
                    items.add(info);
                }
                return items;
            }

            @Override
            public List<DeletedItemInfo> getDeletedCodeTemplates() {
                failWork();
                DeletedItemInfo info = new DeletedItemInfo();
                info.setItemId("t1");
                return new ArrayList<>(List.of(info));
            }

            @Override
            public String getDeletedChannelContent(long id) {
                log.add("read c" + id);
                failWork();
                return "<channel/>";
            }

            @Override
            public String getDeletedCodeTemplateContent(long id) {
                log.add("read t" + id);
                failWork();
                return "<codeTemplate/>";
            }

            @Override
            public DeletedItemInfo getDeletedChannelInfo(long id) {
                return info(id, "c1");
            }

            @Override
            public DeletedItemInfo getDeletedCodeTemplateInfo(long id) {
                return info(id, "t1");
            }

            @Override
            public int purgeDeletedChannel(long id) {
                return purge("c", id);
            }

            @Override
            public int purgeDeletedCodeTemplate(long id) {
                return purge("t", id);
            }
        };
    }

    private DeletedItemEndpoints endpoints(boolean restricted, Set<String> outside, boolean broken) {
        return endpoints(restricted, outside, broken, false);
    }

    private DeletedItemEndpoints endpoints(boolean restricted, Set<String> outside, boolean broken,
            boolean workFails) {
        ChannelRefusals refusals = new ChannelRefusals(() -> restricted, outside::contains, attributes -> {
            throw new AssertionError("single-item refusals write no plugin event");
        });
        return new DeletedItemEndpoints(store(broken, workFails), refusals, attributes -> {
            events.add(attributes);
            log.add("event");
        });
    }

    @Test
    public void testAPurgeHoldsTheLockFromTheLookupToTheDeleteThenWritesItsEvent() throws ClientException {
        assertTrue(endpoints(false, Set.of(), false).purgeDeletedChannel(1));
        assertTrue(endpoints(false, Set.of(), false).purgeDeletedCodeTemplate(1));
        assertEquals(List.of("look up c1 locked", "purge c1 locked", "event", "look up t1 locked", "purge t1 locked",
                "event"), log);
        assertEquals("Channel[id=c1,name=Old c1]", events.get(0).get("channel"));
        assertEquals("Old t1", events.get(1).get("Code Template"));
        assertEquals("t1", events.get(1).get("Code Template ID"));
    }

    @Test
    public void testASnapshotAlreadyGoneIsReportedSoAndNothingIsDeleted() throws ClientException {
        assertFalse(endpoints(false, Set.of(), false).purgeDeletedChannel(9));
        assertFalse(endpoints(false, Set.of(), false).purgeDeletedCodeTemplate(9));
        assertEquals(List.of("look up c9 locked", "look up t9 locked"), log);
    }

    @Test
    public void testASnapshotPurgedBetweenTheLookupAndTheDeleteIsReportedAsAlreadyGone() throws ClientException {
        assertFalse(endpoints(false, Set.of(), false).purgeDeletedChannel(2));
        assertFalse(endpoints(false, Set.of(), false).purgeDeletedCodeTemplate(2));
        assertEquals(List.of("look up c2 locked", "purge c2 locked", "look up t2 locked", "purge t2 locked"), log);
    }

    @Test
    public void testAFailedLookupIsReportedAsAFailureNotAsAlreadyGone() {
        assertThrows(ClientException.class, () -> endpoints(false, Set.of(), true).purgeDeletedChannel(1));
        assertThrows(ClientException.class, () -> endpoints(false, Set.of(), true).purgeDeletedCodeTemplate(1));
        assertThrows(ClientException.class, () -> endpoints(true, Set.of(), true).getDeletedChannelContent(1));
        assertEquals(List.of("look up c1 locked", "look up t1 locked", "look up c1"), log);
    }

    @Test
    public void testARestrictedUserIsRefusedASnapshotOutsideOrMissingAfterOneLookup() {
        assertRefused(() -> endpoints(true, Set.of("c1"), false).purgeDeletedChannel(1));
        assertRefused(() -> endpoints(true, Set.of(), false).purgeDeletedChannel(9));
        assertRefused(() -> endpoints(true, Set.of("c1"), false).getDeletedChannelContent(1));
        assertRefused(() -> endpoints(true, Set.of(), false).getDeletedChannelContent(9));
        assertEquals(List.of("look up c1 locked", "look up c9 locked", "look up c1", "look up c9"), log);
    }

    @Test
    public void testARestrictedUserReadsASnapshotInsideTheRestrictions() throws ClientException {
        assertEquals("<channel/>", endpoints(true, Set.of("c9"), false).getDeletedChannelContent(1));
        assertEquals(List.of("look up c1", "read c1"), log);
    }

    @Test
    public void testAnUnrestrictedUserReadsWithoutALookup() throws ClientException {
        assertEquals("<channel/>", endpoints(false, Set.of(), false).getDeletedChannelContent(1));
        assertEquals(List.of("read c1"), log);
    }

    @Test
    public void testAFailedDeleteOrReadIsReportedAsAFailureAndWritesNoEvent() {
        assertThrows(ClientException.class, () -> endpoints(false, Set.of(), false, true).purgeDeletedChannel(1));
        assertThrows(ClientException.class, () -> endpoints(false, Set.of(), false, true).purgeDeletedCodeTemplate(1));
        assertThrows(ClientException.class, () -> endpoints(false, Set.of(), false, true).getDeletedChannels());
        assertThrows(ClientException.class, () -> endpoints(false, Set.of(), false, true).getDeletedCodeTemplates());
        assertThrows(ClientException.class, () -> endpoints(false, Set.of(), false, true).getDeletedChannelContent(1));
        assertThrows(ClientException.class,
                () -> endpoints(false, Set.of(), false, true).getDeletedCodeTemplateContent(1));
        assertEquals(List.of(), events);
    }

    @Test
    public void testCodeTemplatesAreListedAndReadWithoutChannelRestrictions() throws ClientException {
        assertEquals(List.of("t1"), endpoints(true, Set.of("t1"), false).getDeletedCodeTemplates().stream()
                .map(DeletedItemInfo::getItemId).toList());
        assertEquals("<codeTemplate/>", endpoints(true, Set.of("t1"), false).getDeletedCodeTemplateContent(1));
        assertEquals(List.of("read t1"), log);
    }

    @Test
    public void testARestrictedUsersListLeavesOutChannelsOutsideTheRestrictions() throws ClientException {
        assertEquals(List.of("c1"), endpoints(true, Set.of("c2"), false).getDeletedChannels().stream()
                .map(DeletedItemInfo::getItemId).toList());
        assertEquals(2, endpoints(false, Set.of("c2"), false).getDeletedChannels().size());
    }
}
