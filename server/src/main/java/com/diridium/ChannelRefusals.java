// SPDX-FileCopyrightText: Copyright 2026 Diridium Technologies Inc.
// SPDX-License-Identifier: MPL-2.0

package com.diridium;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Predicate;

import javax.ws.rs.core.Response.Status;

import com.mirth.connect.client.core.api.MirthApiException;

/**
 * The user's channel restrictions, which an authorization plugin such as rbac sets, for every endpoint the engine's
 * {@code @CheckAuthorizedChannelId} can't check: the lists and the requests that name deleted snapshots by row number,
 * and the bulk requests (snapshot, prune, purge of several snapshots). A bulk request that names a channel outside
 * the restrictions is refused with one FAILURE event, then HTTP 403; these operations aren't auditable, so the engine
 * writes no event for them, refused or not. The servlet hands in what only it can do: the restrictions and the event.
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
     * a restricted user can't learn which channels exist. The event, which only the engine's event log shows, lists
     * the IDs of the channels outside them.
     */
    void checkChannels(String action, Set<String> channelIds) {
        if (channelIds != null && hasChannelRestrictions.getAsBoolean()) {
            List<String> outside = new ArrayList<>();
            for (String id : channelIds) {
                if (isChannelRedacted.test(id)) {
                    outside.add(id);
                }
            }
            if (!outside.isEmpty()) {
                auditFailure.accept(refusalEvent(action, channelIds.size(), outside));
                throw new MirthApiException(Status.FORBIDDEN);
            }
        }
    }

    /** True when the user's role restricts which channels they see. */
    boolean restricted() {
        return hasChannelRestrictions.getAsBoolean();
    }

    /** True when the channel is outside the user's restrictions. */
    boolean outside(String channelId) {
        return isChannelRedacted.test(channelId);
    }

    /** Writes the FAILURE event for an action and the number of items it named, and returns the HTTP 403 to throw. */
    MirthApiException refuse(String action, int itemsNamed) {
        auditFailure.accept(refusalEvent(action, itemsNamed, List.of()));
        return new MirthApiException(Status.FORBIDDEN);
    }

    /** The attributes of a refusal's event: the action, how many items it named, and the channels outside them. */
    static Map<String, String> refusalEvent(String action, int itemsNamed, List<String> channelsOutside) {
        Map<String, String> attributes = new LinkedHashMap<>();
        attributes.put("Refused", action);
        attributes.put("Items named", String.valueOf(itemsNamed));
        if (!channelsOutside.isEmpty()) {
            attributes.put("Channels outside the user's restrictions", String.join(", ", channelsOutside));
        }
        return attributes;
    }
}
