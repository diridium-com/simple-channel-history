// SPDX-FileCopyrightText: Copyright 2026 Diridium Technologies Inc.
// SPDX-License-Identifier: MPL-2.0

package com.diridium;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Predicate;

import javax.ws.rs.core.Response.Status;

import com.mirth.connect.client.core.api.MirthApiException;

/**
 * Refuses the bulk requests (snapshot, prune, purge of several snapshots) that name a channel outside the user's
 * restrictions: one FAILURE event, then HTTP 403. These operations aren't auditable, so the engine writes no event
 * for them, refused or not. The servlet hands in what only it can do: the restrictions and the event.
 */
class ChannelRefusals {

    private final BooleanSupplier hasChannelRestrictions;
    private final Predicate<String> isChannelRedacted;
    private final Consumer<Map<String, String>> auditFailure;

    ChannelRefusals(BooleanSupplier hasChannelRestrictions, Predicate<String> isChannelRedacted,
            Consumer<Map<String, String>> auditFailure) {
        this.hasChannelRestrictions = hasChannelRestrictions;
        this.isChannelRedacted = isChannelRedacted;
        this.auditFailure = auditFailure;
    }

    /**
     * Refuses the request whole if any channel is outside the user's restrictions, before anything is looked up, so
     * a restricted user can't learn which channels exist.
     */
    void checkChannels(String action, Set<String> channelIds) {
        if (channelIds != null && hasChannelRestrictions.getAsBoolean()) {
            for (String id : channelIds) {
                if (isChannelRedacted.test(id)) {
                    throw refuse(action, channelIds.size());
                }
            }
        }
    }

    /** Writes the FAILURE event for an action and the number of items it named, and returns the HTTP 403 to throw. */
    MirthApiException refuse(String action, int itemsNamed) {
        Map<String, String> attributes = new LinkedHashMap<>();
        attributes.put("Refused", action);
        attributes.put("Items named", String.valueOf(itemsNamed));
        auditFailure.accept(attributes);
        return new MirthApiException(Status.FORBIDDEN);
    }
}
