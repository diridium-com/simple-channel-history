// SPDX-FileCopyrightText: Copyright 2026 Diridium Technologies Inc.
// SPDX-License-Identifier: MPL-2.0

package com.diridium;

import static org.junit.Assert.*;

import java.util.List;
import java.util.Set;

import org.junit.Test;

public class DeletedItemPurgerTest {

    private static DeletedItemInfo item(long id, String type) {
        DeletedItemInfo info = new DeletedItemInfo();
        info.setId(id);
        info.setType(type);
        return info;
    }

    // Built in each test, not once in a static field, so PIT's mutants meet fresh objects.
    private static List<DeletedItemInfo> items() {
        return List.of(item(7, DeletedItemInfo.TYPE_CHANNEL), item(3, DeletedItemInfo.TYPE_CODE_TEMPLATE),
                item(5, DeletedItemInfo.TYPE_CHANNEL));
    }

    @Test
    public void testIdsOfTypeKeepsOrderAndSplitsByType() {
        assertEquals(List.of(7L, 5L), List.copyOf(DeletedItemPurger.idsOfType(items(), DeletedItemInfo.TYPE_CHANNEL)));
        assertEquals(Set.of(3L), DeletedItemPurger.idsOfType(items(), DeletedItemInfo.TYPE_CODE_TEMPLATE));
        assertTrue(DeletedItemPurger.idsOfType(List.of(), DeletedItemInfo.TYPE_CHANNEL).isEmpty());
    }

    @Test
    public void testConfirmationTexts() {
        assertEquals("Permanently delete the snapshot for \"ADT\"?\nThis action cannot be undone.",
                DeletedItemPurger.confirmOne("ADT"));
        assertEquals("Permanently delete 3 snapshots? This cannot be undone.", DeletedItemPurger.confirmMany(3));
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
    public void testEachPartEndsAsASentence() {
        assertEquals("Ends here.", DeletedItemPurger.sentence("Ends here"));
        assertEquals("Ends here.", DeletedItemPurger.sentence("Ends here."));
        assertEquals("Really?", DeletedItemPurger.sentence("Really?"));
        assertEquals("Stop!", DeletedItemPurger.sentence("Stop!"));
    }

    @Test
    public void testPartlyPurgedText() {
        assertEquals("2 of 3 snapshots purged. The others were already purged.", DeletedItemPurger.partlyPurged(2, 3));
    }
}
