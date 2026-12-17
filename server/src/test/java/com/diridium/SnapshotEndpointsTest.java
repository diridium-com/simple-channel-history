// SPDX-FileCopyrightText: Copyright 2026 Diridium Technologies Inc.
// SPDX-License-Identifier: MPL-2.0

package com.diridium;

import static org.junit.Assert.*;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

import org.junit.Test;

import com.mirth.connect.client.core.ClientException;

/** The Snapshots endpoints: the restricted list, and one event after a snapshot's work, in one ordered log. */
public class SnapshotEndpointsTest {

    private final List<String> log = new ArrayList<>();
    private final List<Map<String, String>> events = new ArrayList<>();

    /** Channels c1 to c3; a snapshot writes a row for each ID except those failing. */
    private SnapshotEndpoints endpoints(boolean restricted, Set<String> outside, Set<String> failing) {
        HistorySnapshots snapshots = new HistorySnapshots(null, null) {
            @Override
            List<HistoryItemInfo> listChannels(Predicate<String> visible) {
                List<HistoryItemInfo> items = new ArrayList<>();
                for (String id : List.of("c1", "c2", "c3")) {
                    if (visible.test(id)) {
                        HistoryItemInfo item = new HistoryItemInfo();
                        item.setItemId(id);
                        items.add(item);
                    }
                }
                return items;
            }

            @Override
            SnapshotResult snapshotChannels(Collection<String> ids, boolean includeUnchanged, int userId,
                    List<String> written) {
                return snapshot("snapshot channels", ids, written);
            }

            @Override
            SnapshotResult snapshotCodeTemplates(Collection<String> ids, boolean includeUnchanged, int userId,
                    List<String> written) {
                return snapshot("snapshot code templates", ids, written);
            }

            private SnapshotResult snapshot(String what, Collection<String> ids, List<String> written) {
                log.add(what + " " + ids);
                SnapshotResult result = new SnapshotResult();
                for (String id : ids) {
                    if (failing.contains(id)) {
                        result.getFailed().add(id + ": SQLException: deadlock");
                    } else {
                        written.add("Feed " + id);
                        result.setSnapshotted(result.getSnapshotted() + 1);
                    }
                }
                return result;
            }
        };
        ChannelRefusals refusals = new ChannelRefusals(() -> restricted, outside::contains, attributes -> {
            events.add(attributes);
            log.add("event FAILURE");
        });
        return new SnapshotEndpoints(snapshots, refusals, () -> 1, (attributes, outcome) -> {
            events.add(attributes);
            log.add("event " + outcome);
        });
    }

    @Test
    public void testARestrictedUsersListLeavesOutChannelsOutsideTheirRestrictions() throws ClientException {
        assertEquals(List.of("c1", "c3"), endpoints(true, Set.of("c2"), Set.of()).getChannelSnapshotList().stream()
                .map(HistoryItemInfo::getItemId).toList());
        assertEquals(3, endpoints(false, Set.of("c2"), Set.of()).getChannelSnapshotList().size());
    }

    @Test
    public void testASnapshotWritesOneEventAfterItsWork() throws ClientException {
        SnapshotResult result = endpoints(false, Set.of(), Set.of())
                .snapshotChannels(new LinkedHashSet<>(List.of("c1", "c2")), false);
        assertEquals(2, result.getSnapshotted());
        assertEquals(List.of("snapshot channels [c1, c2]", "event SUCCESS"), log);
        assertEquals("Feed c1, Feed c2", events.get(0).get("Snapshotted"));
    }

    @Test
    public void testASnapshotNamingARestrictedChannelIsRefusedBeforeAnyWork() {
        assertThrows(RuntimeException.class, () -> endpoints(true, Set.of("c2"), Set.of())
                .snapshotChannels(new LinkedHashSet<>(List.of("c1", "c2")), false));
        assertEquals(List.of("event FAILURE"), log);
        assertEquals("Snapshot channels", events.get(0).get("Refused"));
    }

    @Test
    public void testASnapshotNamingNoItemsSnapshotsNothing() throws ClientException {
        assertEquals(0, endpoints(false, Set.of(), Set.of()).snapshotChannels(null, false).getSnapshotted());
        assertEquals(List.of("snapshot channels []", "event SUCCESS"), log);
        assertFalse(events.get(0).containsKey("Snapshotted"));
    }

    @Test
    public void testACodeTemplateSnapshotWritesOneEventAfterItsWork() throws ClientException {
        // Channel restrictions don't apply to code templates.
        assertEquals(1, endpoints(true, Set.of("t1"), Set.of())
                .snapshotCodeTemplates(new LinkedHashSet<>(List.of("t1")), true).getSnapshotted());
        assertEquals(List.of("snapshot code templates [t1]", "event SUCCESS"), log);
        assertEquals("Feed t1", events.get(0).get("Snapshotted"));
    }

    @Test
    public void testACodeTemplateSnapshotNamingNoItemsSnapshotsNothing() throws ClientException {
        assertEquals(0, endpoints(false, Set.of(), Set.of()).snapshotCodeTemplates(null, false).getSnapshotted());
        assertEquals(List.of("snapshot code templates []", "event SUCCESS"), log);
    }

    @Test
    public void testASnapshotWithAFailedItemWritesAFailureEvent() throws ClientException {
        endpoints(false, Set.of(), Set.of("c2")).snapshotChannels(new LinkedHashSet<>(List.of("c1", "c2")), false);
        assertEquals(List.of("snapshot channels [c1, c2]", "event FAILURE"), log);
        assertEquals("1", events.get(0).get("Failed"));
    }
}
