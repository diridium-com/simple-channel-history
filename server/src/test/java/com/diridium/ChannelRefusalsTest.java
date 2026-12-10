// SPDX-FileCopyrightText: Copyright 2026 Diridium Technologies Inc.
// SPDX-License-Identifier: MPL-2.0

package com.diridium;

import static org.junit.Assert.*;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.Test;

/**
 * The refusal of a bulk request that names a channel outside the user's restrictions, and its event. The engine's
 * MirthApiException needs a JAX-RS runtime that the unit tests don't have, so building it throws a RuntimeException
 * here; it is one too, and the event is written before it is built.
 */
public class ChannelRefusalsTest {

    private final List<Map<String, String>> events = new ArrayList<>();

    private ChannelRefusals refusals(boolean restricted, Set<String> outside) {
        return new ChannelRefusals(() -> restricted, outside::contains, events::add);
    }

    @Test
    public void testARequestNamingAChannelOutsideTheRestrictionsIsRefusedWithAnEventNamingThem() {
        Set<String> named = new LinkedHashSet<>(List.of("c1", "c2", "c3"));
        assertThrows(RuntimeException.class,
                () -> refusals(true, Set.of("c2", "c3")).checkChannels("Prune channel history", named));
        assertEquals(1, events.size());
        assertEquals("Prune channel history", events.get(0).get("Refused"));
        assertEquals("3", events.get(0).get("Items named"));
        assertEquals("c2, c3", events.get(0).get("Channels outside the user's restrictions"));
    }

    @Test
    public void testARequestInsideTheRestrictionsOrWithoutThemPasses() {
        refusals(true, Set.of("c9")).checkChannels("Prune channel history", Set.of("c1", "c2"));
        refusals(false, Set.of("c1")).checkChannels("Prune channel history", Set.of("c1"));
        refusals(true, Set.of("c1")).checkChannels("Prune channel history", null);
        assertEquals(List.of(), events);
    }

    @Test
    public void testARefusalByCountNamesNoChannels() {
        assertEquals(Map.of("Refused", "Purge deleted channel snapshots", "Items named", "4"),
                ChannelRefusals.refusalEvent("Purge deleted channel snapshots", 4, List.of()));
    }
}
