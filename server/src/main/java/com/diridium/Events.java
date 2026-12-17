// SPDX-FileCopyrightText: Copyright 2026 Diridium Technologies Inc.
// SPDX-License-Identifier: MPL-2.0

package com.diridium;

import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Hands the plugin's events to the engine. The engine's dispatchEvent only queues an event; its own thread writes it
 * to the database and logs a write that fails. Every event here records work that is already done, so a failure to
 * build or queue one is logged with what it would have said and never reported to the user as their request failing.
 */
final class Events {

    private static final Logger log = LoggerFactory.getLogger(Events.class);

    private Events() {
    }

    /** Runs dispatch; a RuntimeException from it is logged at ERROR with the event's attributes, not thrown. */
    static void dispatchOrLog(Runnable dispatch, Map<String, String> attributes) {
        try {
            dispatch.run();
        } catch (RuntimeException e) {
            log.error("An event could not be queued for the event log: {}", attributes, e);
        }
    }
}
