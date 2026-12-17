// SPDX-FileCopyrightText: Copyright 2026 Diridium Technologies Inc.
// SPDX-License-Identifier: MPL-2.0

package com.diridium;

import static org.junit.Assert.*;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.jdesktop.swingx.JXTable;
import org.junit.Test;

import com.mirth.connect.client.core.ForbiddenException;

/**
 * Checks the Swing texts against webadmin/test/ui-text.json, the file the web administrator's tests check too, so
 * the two Administrators say the same thing. Every category of the file is checked; a category the file gains and
 * this test doesn't know fails the test.
 */
public class UiTextFixtureTest {

    private static final Set<String> CATEGORIES = Set.of("about", "constants", "pruneConfirmation", "pruneResult",
            "snapshotSummary", "progress", "purgeConfirmOne", "purgeConfirmMany", "purgePartly", "purgeManyRefused",
            "requestFailure", "listLoadFailure", "singlePruneConfirm", "singlePruneResult", "selectionCount",
            "keepProblem", "nameOrder", "purgeAlreadyGone");

    private static final Set<String> CONSTANTS = Set.of("nothingToPrune", "previewFailed", "noAccess",
            "keepAtLeastOne", "keepAtMost", "pickDate", "pickDateAfter1970", "historyRowsTip", "revisionsTip",
            "deletedItemsDescription", "snapshotsDescription", "pruneDescription", "refusedViewSnapshots",
            "refusedViewSnapshot", "refusedDownloadSnapshot", "refusedPurgeSnapshot", "refusedViewChannelHistory",
            "refusedViewCodeTemplateHistory", "refusedRevertChannel", "refusedRevertCodeTemplate",
            "refusedPruneChannelHistory", "refusedPruneCodeTemplateHistory", "noListPermission");

    /** webadmin/test/ui-text.json in the repository this class was built in, wherever the tests are run from. */
    private static Path fixtureFile() throws Exception {
        // client/target/test-classes -> client/target -> client -> the repository root
        Path classes = Paths.get(UiTextFixtureTest.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        return classes.getParent().getParent().getParent().resolve("webadmin").resolve("test").resolve("ui-text.json");
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> fixture() throws Exception {
        Path file = fixtureFile();
        assertTrue("The shared fixture is missing: " + file, Files.isRegularFile(file));
        String json = new String(Files.readAllBytes(file), StandardCharsets.UTF_8);
        return (Map<String, Object>) new MiniJson(json).readDocument();
    }

    /** The cases of a category; each is an object with an "expected" entry (a string, null or a list). */
    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> cases(String category) throws Exception {
        Object value = fixture().get(category);
        assertNotNull(category + " is missing from ui-text.json", value);
        List<Map<String, Object>> cases = (List<Map<String, Object>>) value;
        assertFalse(category + " has no cases", cases.isEmpty());
        for (Map<String, Object> c : cases) {
            assertTrue(category + " has a case without \"expected\": " + c, c.containsKey("expected"));
        }
        return cases;
    }

    private static String expected(Map<String, Object> c) {
        return (String) c.get("expected");
    }

    private static int number(Object value) {
        return ((Long) value).intValue();
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> object(Object value) {
        return (Map<String, Object>) value;
    }

    private static PruneResult prune(Object counts) {
        PruneResult result = new PruneResult();
        result.setRows(number(object(counts).get("rows")));
        result.setItems(number(object(counts).get("items")));
        return result;
    }

    @Test
    public void testTheFileHoldsExactlyTheCategoriesThisTestChecks() throws Exception {
        assertEquals(CATEGORIES, fixture().keySet());
    }

    @Test
    public void testConstants() throws Exception {
        Map<String, Object> constants = object(fixture().get("constants"));
        assertEquals(CONSTANTS, constants.keySet());
        assertEquals(constants.get("nothingToPrune"), PrunePlan.NOTHING_TO_PRUNE);
        assertEquals(constants.get("previewFailed"), PrunePlan.PREVIEW_FAILED);
        assertEquals(constants.get("noAccess"), ChannelHistorySettingsPanel.NO_ACCESS);
        assertEquals(constants.get("keepAtLeastOne"), PrunePlan.KEEP_AT_LEAST_ONE);
        assertEquals(constants.get("keepAtMost"), PrunePlan.KEEP_AT_MOST);
        assertEquals(constants.get("pickDate"), PrunePlan.PICK_DATE);
        assertEquals(constants.get("pickDateAfter1970"), PrunePlan.PICK_DATE_AFTER_1970);
        assertEquals(constants.get("historyRowsTip"), HistoryItemListPanel.HistoryItemTableModel.HISTORY_ROWS_TIP);
        assertEquals(constants.get("revisionsTip"), HistoryItemListPanel.HistoryItemTableModel.REVISIONS_TIP);
        assertEquals(constants.get("deletedItemsDescription"), UiText.DELETED_ITEMS_DESCRIPTION);
        assertEquals(constants.get("snapshotsDescription"), UiText.SNAPSHOTS_DESCRIPTION);
        assertEquals(constants.get("pruneDescription"), UiText.PRUNE_DESCRIPTION);
        assertEquals(constants.get("refusedViewSnapshots"), UiText.REFUSED_VIEW_SNAPSHOTS);
        assertEquals(constants.get("refusedViewSnapshot"), UiText.REFUSED_VIEW_SNAPSHOT);
        assertEquals(constants.get("refusedDownloadSnapshot"), UiText.REFUSED_DOWNLOAD_SNAPSHOT);
        assertEquals(constants.get("refusedPurgeSnapshot"), UiText.REFUSED_PURGE_SNAPSHOT);
        assertEquals(constants.get("refusedViewChannelHistory"), UiText.REFUSED_VIEW_CHANNEL_HISTORY);
        assertEquals(constants.get("refusedViewCodeTemplateHistory"), UiText.REFUSED_VIEW_CODE_TEMPLATE_HISTORY);
        assertEquals(constants.get("refusedRevertChannel"), UiText.REFUSED_REVERT_CHANNEL);
        assertEquals(constants.get("refusedRevertCodeTemplate"), UiText.REFUSED_REVERT_CODE_TEMPLATE);
        assertEquals(constants.get("refusedPruneChannelHistory"), UiText.REFUSED_PRUNE_CHANNEL_HISTORY);
        assertEquals(constants.get("refusedPruneCodeTemplateHistory"), UiText.REFUSED_PRUNE_CODE_TEMPLATE_HISTORY);
        assertEquals(constants.get("noListPermission"), UiText.NO_LIST_PERMISSION);
    }

    @Test
    public void testPruneConfirmation() throws Exception {
        for (Map<String, Object> c : cases("pruneConfirmation")) {
            assertEquals(expected(c), PrunePlan.confirmation(prune(c.get("channels")), prune(c.get("codeTemplates"))));
        }
    }

    @Test
    public void testPruneResult() throws Exception {
        for (Map<String, Object> c : cases("pruneResult")) {
            PruneResult result = new PruneResult();
            result.setRows(number(c.get("rows")));
            assertEquals(expected(c), PrunePlan.result(result));
        }
    }

    @Test
    public void testSnapshotSummary() throws Exception {
        for (Map<String, Object> c : cases("snapshotSummary")) {
            SnapshotResult result = new SnapshotResult();
            result.setSnapshotted(number(c.get("snapshotted")));
            result.setUnchanged(number(c.get("unchanged")));
            assertEquals(expected(c), SnapshotPlan.summary(result, (Boolean) c.get("includeUnchanged")));
        }
    }

    @Test
    public void testProgress() throws Exception {
        for (Map<String, Object> c : cases("progress")) {
            assertEquals(expected(c), UiText.progress((String) c.get("verb"), number(c.get("items"))));
        }
    }

    @Test
    public void testPurgeConfirmOne() throws Exception {
        for (Map<String, Object> c : cases("purgeConfirmOne")) {
            assertEquals(expected(c), DeletedItemPurger.confirmOne((String) c.get("name")));
        }
    }

    @Test
    public void testPurgeAlreadyGone() throws Exception {
        for (Map<String, Object> c : cases("purgeAlreadyGone")) {
            assertEquals(expected(c), DeletedItemPurger.alreadyPurged((String) c.get("name")));
        }
    }

    @Test
    public void testPurgeConfirmMany() throws Exception {
        for (Map<String, Object> c : cases("purgeConfirmMany")) {
            assertEquals(expected(c), DeletedItemPurger.confirmMany(number(c.get("count"))));
        }
    }

    @Test
    public void testPurgePartly() throws Exception {
        for (Map<String, Object> c : cases("purgePartly")) {
            assertEquals(expected(c), DeletedItemPurger.partlyPurged(number(c.get("purged")), number(c.get("requested"))));
        }
    }

    @Test
    public void testPurgeManyRefused() throws Exception {
        for (Map<String, Object> c : cases("purgeManyRefused")) {
            List<DeletedItemPurger.TypeOutcome> outcomes = new ArrayList<>();
            for (Object o : (List<?>) c.get("outcomes")) {
                Map<String, Object> outcome = object(o);
                outcomes.add(new DeletedItemPurger.TypeOutcome((String) outcome.get("label"),
                        (String) outcome.get("kind"), number(outcome.get("requested")),
                        number(outcome.get("purged")), (String) outcome.get("failure")));
            }
            assertEquals(expected(c), DeletedItemPurger.manyMessage(outcomes));
        }
    }

    @Test
    public void testRequestFailure() throws Exception {
        for (Map<String, Object> c : cases("requestFailure")) {
            assertEquals(expected(c), UiText.requestFailure((String) c.get("what"), (String) c.get("reason")));
        }
    }

    @Test
    public void testListLoadFailure() throws Exception {
        for (Map<String, Object> c : cases("listLoadFailure")) {
            assertEquals(expected(c), UiText.listLoadFailure((String) c.get("what"), (String) c.get("reason")));
        }
    }

    /** A refused request is described by the reason the file's cases use, and the failure texts carry it. */
    @Test
    public void testRefusalReasonIsTheOneTheFileUses() {
        Throwable refusal = new ForbiddenException("HTTP/1.1 403 Forbidden");
        assertEquals(UiText.NOT_AUTHORIZED, UiText.describe(refusal));
        assertEquals("Channels could not be loaded: " + UiText.NOT_AUTHORIZED,
                UiText.listLoadFailure("Channels", UiText.describe(refusal)));
        assertEquals("Channels: You are not authorized.",
                UiText.requestFailure("Channels", UiText.describe(refusal)));
    }

    @Test
    public void testKeepProblem() throws Exception {
        for (Map<String, Object> c : cases("keepProblem")) {
            assertEquals("keep text \"" + c.get("keepText") + "\"", c.get("expected"),
                    UiText.keepProblem((String) c.get("keepText")));
        }
    }

    @Test
    public void testNameOrder() throws Exception {
        for (Map<String, Object> c : cases("nameOrder")) {
            List<String> names = new ArrayList<>();
            for (Object name : (List<?>) c.get("names")) {
                names.add((String) name);
            }
            // The lists start sorted this way, by name within a type; the sort is stable.
            List<String> started = new ArrayList<>(names);
            started.sort((a, b) -> ItemLists.compareTypeThenName(DeletedItemInfo.TYPE_CHANNEL, a,
                    DeletedItemInfo.TYPE_CHANNEL, b));
            assertEquals(c.get("expected"), started);

            // A click on the Name header of either table sorts the same way.
            List<HistoryItemInfo> historyItems = new ArrayList<>();
            List<DeletedItemInfo> deletedItems = new ArrayList<>();
            for (String name : names) {
                HistoryItemInfo history = new HistoryItemInfo();
                history.setName(name);
                historyItems.add(history);
                DeletedItemInfo deleted = new DeletedItemInfo();
                deleted.setName(name);
                deletedItems.add(deleted);
            }
            JXTable historyTable = new JXTable(new HistoryItemListPanel.HistoryItemTableModel(historyItems));
            HistoryItemListPanel.setColumnDecorations(historyTable);
            historyTable.toggleSortOrder(1);
            assertEquals("Snapshots and Prune tables", c.get("expected"), column(historyTable, 1));
            JXTable deletedTable = new JXTable(new DeletedItemsPanel.DeletedItemTableModel(deletedItems));
            DeletedItemsPanel.setColumnDecorations(deletedTable);
            deletedTable.toggleSortOrder(1);
            assertEquals("Deleted Items table", c.get("expected"), column(deletedTable, 1));
        }
    }

    private static List<Object> column(JXTable table, int column) {
        List<Object> values = new ArrayList<>();
        for (int row = 0; row < table.getRowCount(); row++) {
            values.add(table.getValueAt(row, column));
        }
        return values;
    }

    @Test
    public void testSinglePruneConfirm() throws Exception {
        for (Map<String, Object> c : cases("singlePruneConfirm")) {
            assertEquals(expected(c), UiText.singlePruneConfirm(number(c.get("rows")), (String) c.get("revision")));
        }
    }

    @Test
    public void testSinglePruneResult() throws Exception {
        for (Map<String, Object> c : cases("singlePruneResult")) {
            assertEquals(expected(c), UiText.singlePruneResult(number(c.get("rows"))));
        }
    }

    @Test
    public void testSelectionCount() throws Exception {
        for (Map<String, Object> c : cases("selectionCount")) {
            assertEquals(expected(c), UiText.selectionCount(number(c.get("selected")), number(c.get("shown"))));
        }
    }

    @Test
    public void testTheReaderHandlesWhatTheFileUses() {
        Object read = new MiniJson("{\"a\": [1, -2, true, false, null], \"b\": \"x\\\"y\\\\z\\n\\u00e9\", \"c\": {}}")
                .readDocument();
        Map<String, Object> map = object(read);
        assertEquals(java.util.Arrays.asList(1L, -2L, true, false, null), map.get("a"));
        assertEquals("x\"y\\z\n\u00e9", map.get("b"));
        assertEquals(Map.of(), map.get("c"));
    }

    @Test
    public void testTheReaderRefusesTextAfterTheDocument() {
        assertThrows(IllegalArgumentException.class, () -> new MiniJson("{} x").readDocument());
        assertThrows(IllegalArgumentException.class, () -> new MiniJson("{\"a\" 1}").readDocument());
    }

    /** A small JSON reader: objects, arrays, strings, integers, true, false and null. The client tests have no JSON library. */
    private static final class MiniJson {
        private final String text;
        private int pos;

        MiniJson(String text) {
            this.text = text;
        }

        Object readDocument() {
            Object value = readValue();
            skipSpace();
            if (pos != text.length()) {
                throw new IllegalArgumentException("Text after the document at " + pos);
            }
            return value;
        }

        private Object readValue() {
            skipSpace();
            char c = peek();
            if (c == '{') return readObject();
            if (c == '[') return readArray();
            if (c == '"') return readString();
            if (text.startsWith("true", pos)) { pos += 4; return Boolean.TRUE; }
            if (text.startsWith("false", pos)) { pos += 5; return Boolean.FALSE; }
            if (text.startsWith("null", pos)) { pos += 4; return null; }
            return readInteger();
        }

        private Map<String, Object> readObject() {
            Map<String, Object> map = new LinkedHashMap<>();
            expect('{');
            skipSpace();
            if (peek() == '}') { pos++; return map; }
            while (true) {
                skipSpace();
                String name = readString();
                skipSpace();
                expect(':');
                map.put(name, readValue());
                skipSpace();
                if (peek() == ',') { pos++; continue; }
                expect('}');
                return map;
            }
        }

        private List<Object> readArray() {
            List<Object> list = new ArrayList<>();
            expect('[');
            skipSpace();
            if (peek() == ']') { pos++; return list; }
            while (true) {
                list.add(readValue());
                skipSpace();
                if (peek() == ',') { pos++; continue; }
                expect(']');
                return list;
            }
        }

        private String readString() {
            expect('"');
            StringBuilder out = new StringBuilder();
            while (true) {
                char c = next();
                if (c == '"') return out.toString();
                if (c != '\\') { out.append(c); continue; }
                char escape = next();
                switch (escape) {
                    case '"', '\\', '/' -> out.append(escape);
                    case 'n' -> out.append('\n');
                    case 't' -> out.append('\t');
                    case 'r' -> out.append('\r');
                    case 'u' -> {
                        out.append((char) Integer.parseInt(text.substring(pos, pos + 4), 16));
                        pos += 4;
                    }
                    default -> throw new IllegalArgumentException("Unknown escape \\" + escape + " at " + pos);
                }
            }
        }

        private Long readInteger() {
            int start = pos;
            if (peek() == '-') pos++;
            while (pos < text.length() && Character.isDigit(text.charAt(pos))) pos++;
            if (start == pos || (pos == start + 1 && text.charAt(start) == '-')) {
                throw new IllegalArgumentException("Unexpected character at " + start);
            }
            return Long.valueOf(text.substring(start, pos));
        }

        private void skipSpace() {
            while (pos < text.length() && Character.isWhitespace(text.charAt(pos))) pos++;
        }

        private char peek() {
            if (pos >= text.length()) throw new IllegalArgumentException("Unexpected end of text");
            return text.charAt(pos);
        }

        private char next() {
            char c = peek();
            pos++;
            return c;
        }

        private void expect(char c) {
            if (next() != c) throw new IllegalArgumentException("Expected '" + c + "' at " + (pos - 1));
        }
    }
}
