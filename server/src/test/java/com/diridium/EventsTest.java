// SPDX-FileCopyrightText: Copyright 2026 Diridium Technologies Inc.
// SPDX-License-Identifier: MPL-2.0

package com.diridium;

import static org.junit.Assert.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.Test;

public class EventsTest {

    @Test
    public void testTheEventIsHandedOn() {
        List<String> queued = new ArrayList<>();
        Events.dispatchOrLog(() -> queued.add("event"), Map.of("Channels snapshotted", "2"));
        assertEquals(List.of("event"), queued);
    }

    @Test
    public void testAnEventThatCannotBeQueuedIsLoggedNotThrown() {
        // The work the event records is done, so the request must still return its result.
        Events.dispatchOrLog(() -> {
            throw new IllegalStateException("event queue gone");
        }, Map.of("Channel history rows pruned", "5"));
    }
}
