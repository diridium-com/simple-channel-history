// SPDX-FileCopyrightText: Copyright 2026 Diridium Technologies Inc.
// SPDX-License-Identifier: MPL-2.0

package com.diridium;

import static org.junit.Assert.*;

import java.util.List;

import org.junit.Test;

public class DeletedItemPurgerTest {

    @Test
    public void testConfirmationTexts() {
        assertEquals("Permanently delete the snapshot for \"ADT\"?\nThis cannot be undone.",
                DeletedItemPurger.confirmOne("ADT"));
        assertEquals("Permanently delete 3 snapshots?\nThis cannot be undone.", DeletedItemPurger.confirmMany(3));
        assertEquals("The snapshot for \"ADT\" was already purged.", DeletedItemPurger.alreadyPurged("ADT"));
    }

    private static DeletedItemPurger.TypeOutcome channels(int requested, int purged, String failure) {
        return new DeletedItemPurger.TypeOutcome("Channels", "channel", requested, purged, failure);
    }

    private static DeletedItemPurger.TypeOutcome templates(int requested, int purged, String failure) {
        return new DeletedItemPurger.TypeOutcome("Code templates", "code template", requested, purged, failure);
    }

    @Test
    public void testManyMessageIsNullWhenEverythingWasPurged() {
        assertNull(DeletedItemPurger.manyMessage(List.of(channels(2, 2, null), templates(1, 1, null))));
        assertNull(DeletedItemPurger.manyMessage(List.of(channels(2, 2, null), templates(0, 0, null))));
    }

    @Test
    public void testManyMessagePartlyPurgedKeepsTheUnrestrictedText() {
        assertEquals("2 of 3 snapshots purged. The others were already purged.",
                DeletedItemPurger.manyMessage(List.of(channels(2, 1, null), templates(1, 1, null))));
    }

    @Test
    public void testManyMessageReportsOneTypePurgedAndTheOtherFailed() {
        assertEquals("2 channel snapshots purged. Code templates: You are not authorized.",
                DeletedItemPurger.manyMessage(List.of(channels(2, 2, null), templates(1, 0, "you are not authorized."))));
        assertEquals("1 code template snapshot purged. Channels: Connection refused.",
                DeletedItemPurger.manyMessage(List.of(channels(2, 0, "Connection refused"), templates(1, 1, null))));
        assertEquals("1 of 2 channel snapshots purged. The others were already purged. Code templates: Boom.",
                DeletedItemPurger.manyMessage(List.of(channels(2, 1, null), templates(1, 0, "Boom"))));
    }

    @Test
    public void testManyMessageWhenOnlyOneTypeWasSelectedAndFailed() {
        assertEquals("Channels: You are not authorized.",
                DeletedItemPurger.manyMessage(List.of(channels(2, 0, "you are not authorized."), templates(0, 0, null))));
        assertEquals("Channels: A. Code templates: B.",
                DeletedItemPurger.manyMessage(List.of(channels(2, 0, "A"), templates(1, 0, "B"))));
    }

    @Test
    public void testPartlyPurgedText() {
        assertEquals("2 of 3 snapshots purged. The others were already purged.", DeletedItemPurger.partlyPurged(2, 3));
    }
}
