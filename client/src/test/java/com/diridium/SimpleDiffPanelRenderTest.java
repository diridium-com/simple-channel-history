// SPDX-FileCopyrightText: Copyright 2025-2026 Diridium Technologies Inc.
// SPDX-License-Identifier: MPL-2.0

package com.diridium;

import static org.junit.Assert.*;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import javax.swing.JScrollBar;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTextArea;
import javax.swing.JTextPane;
import javax.swing.SwingUtilities;
import javax.swing.text.AttributeSet;
import javax.swing.text.StyleConstants;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TestRule;
import org.junit.runners.model.Statement;

/**
 * What the two-sided diff panel shows: line numbers, line and word colours, alignment, scrolling and sizes.
 *
 * <p>The checks on opacity, font, line number colours, resize weight, sizes and viewport colour pin the current look
 * on purpose, so a mutation that drops a styling call is caught. Restyling the panel means updating them.
 */
public class SimpleDiffPanelRenderTest {

    private static final Color DELETED = new Color(255, 200, 200);
    private static final Color ADDED = new Color(200, 255, 200);
    private static final Color WORD_DELETED = new Color(255, 150, 150);
    private static final Color WORD_ADDED = new Color(130, 220, 130);
    private static final Color PADDING = new Color(220, 220, 220);

    /** Swing components are built, painted and scrolled on the event thread, as they are in the Administrator. */
    @Rule
    public final TestRule runOnEventThread = (base, description) -> new Statement() {
        @Override
        public void evaluate() throws Throwable {
            Throwable[] failure = new Throwable[1];
            SwingUtilities.invokeAndWait(() -> {
                try {
                    base.evaluate();
                } catch (Throwable t) {
                    failure[0] = t;
                }
            });
            if (failure[0] != null) {
                throw failure[0];
            }
        }
    };

    private static void collect(Container container, List<JScrollPane> scrollPanes, List<JTextPane> panes,
            List<JSplitPane> splits) {
        for (Component child : container.getComponents()) {
            if (child instanceof JScrollPane) {
                scrollPanes.add((JScrollPane) child);
            } else if (child instanceof JTextPane) {
                panes.add((JTextPane) child);
            } else if (child instanceof JSplitPane) {
                splits.add((JSplitPane) child);
            }
            if (child instanceof Container) {
                collect((Container) child, scrollPanes, panes, splits);
            }
        }
    }

    /** The panel's parts, left side first. */
    private static final class Parts {
        final SimpleDiffPanel panel;
        final List<JScrollPane> scrollPanes = new ArrayList<>();
        final List<JTextPane> panes = new ArrayList<>();
        final List<JSplitPane> splits = new ArrayList<>();

        Parts(String left, String right) {
            panel = new SimpleDiffPanel(left, right);
            collect(panel, scrollPanes, panes, splits);
            assertEquals(2, scrollPanes.size());
            assertEquals(2, panes.size());
            assertEquals(1, splits.size());
        }

        JTextArea lineNumbers(int side) {
            return (JTextArea) scrollPanes.get(side).getRowHeader().getView();
        }
    }

    /** The background painted across the whole width of a line, sampled at its right-hand end. */
    private static Color lineBackground(JTextPane pane, int line) throws Exception {
        pane.setSize(600, 400);
        BufferedImage image = new BufferedImage(600, 400, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        pane.paint(g);
        g.dispose();
        int offset = pane.getDocument().getDefaultRootElement().getElement(line).getStartOffset();
        Rectangle2D view = pane.modelToView2D(offset);
        return new Color(image.getRGB(595, (int) (view.getY() + view.getHeight() / 2)));
    }

    private static Color characterBackground(JTextPane pane, int offset) {
        AttributeSet attributes = pane.getStyledDocument().getCharacterElement(offset).getAttributes();
        return attributes.isDefined(StyleConstants.Background) ? StyleConstants.getBackground(attributes) : null;
    }

    @Test
    public void testLineNumbersSkipPaddingLines() {
        Parts parts = new Parts("a\nb\nc", "a\nc\nd");

        assertEquals("   1 \n   2 \n   3 \n     ", parts.lineNumbers(0).getText());
        assertEquals("   1 \n     \n   2 \n   3 ", parts.lineNumbers(1).getText());
    }

    @Test
    public void testLineNumbersAreAsciiDigitsWhateverTheDefaultLocale() {
        // String.format reads the FORMAT category, so only that is changed and put back.
        Locale saved = Locale.getDefault(Locale.Category.FORMAT);
        try {
            // A default locale with its own digits, as an Administrator can run under.
            Locale.setDefault(Locale.Category.FORMAT, Locale.forLanguageTag("th-TH-u-nu-thai"));
            Parts parts = new Parts("a\nb", "a\nX");
            assertEquals("   1 \n   2 ", parts.lineNumbers(0).getText());
            assertEquals("   1 \n   2 ", parts.lineNumbers(1).getText());
        } finally {
            Locale.setDefault(Locale.Category.FORMAT, saved);
        }
    }

    @Test
    public void testLineNumbersOfChangedAndUnequalBlocks() {
        // One old line becomes three new ones: the new lines are numbered, the left side is padded.
        Parts parts = new Parts("a", "x\ny\nz");

        assertEquals("   1 \n     \n     ", parts.lineNumbers(0).getText());
        assertEquals("   1 \n   2 \n   3 ", parts.lineNumbers(1).getText());

        // Two old lines become one new one.
        Parts shrinking = new Parts("x\ny", "a");
        assertEquals("   1 \n   2 ", shrinking.lineNumbers(0).getText());
        assertEquals("   1 \n     ", shrinking.lineNumbers(1).getText());
    }

    @Test
    public void testUnchangedLinesAfterTheLastChangeAreShownWithTheirNumbers() {
        Parts parts = new Parts("a\nb\nc\nd", "a\nX\nc\nd");

        assertEquals("   1 \n   2 \n   3 \n   4 ", parts.lineNumbers(0).getText());
        assertEquals("   1 \n   2 \n   3 \n   4 ", parts.lineNumbers(1).getText());
        assertEquals("a\nb\nc\nd", parts.panes.get(0).getText().replace("\r", ""));
        assertEquals("a\nX\nc\nd", parts.panes.get(1).getText().replace("\r", ""));
    }

    @Test
    public void testIdenticalContentHasNoColour() throws Exception {
        Parts parts = new Parts("a\nb", "a\nb");

        assertEquals("a\nb", parts.panes.get(0).getText());
        assertEquals("a\nb", parts.panes.get(1).getText());
        for (int side = 0; side < 2; side++) {
            for (int line = 0; line < 2; line++) {
                assertEquals(Color.WHITE, lineBackground(parts.panes.get(side), line));
            }
        }
    }

    @Test
    public void testDeletedAddedAndPaddingLinesAreColoured() throws Exception {
        Parts parts = new Parts("a\nb\nc", "a\nc\nd");
        JTextPane left = parts.panes.get(0);
        JTextPane right = parts.panes.get(1);

        assertEquals(Color.WHITE, lineBackground(left, 0));
        assertEquals(DELETED, lineBackground(left, 1));
        assertEquals(Color.WHITE, lineBackground(left, 2));
        assertEquals(PADDING, lineBackground(left, 3));
        assertEquals(Color.WHITE, lineBackground(right, 0));
        assertEquals(PADDING, lineBackground(right, 1));
        assertEquals(Color.WHITE, lineBackground(right, 2));
        assertEquals(ADDED, lineBackground(right, 3));
    }

    @Test
    public void testChangedLinesAreColouredAndTheChangedWordsMarkedDarker() throws Exception {
        Parts parts = new Parts("hello world", "hello earth");
        JTextPane left = parts.panes.get(0);
        JTextPane right = parts.panes.get(1);

        assertEquals(DELETED, lineBackground(left, 0));
        assertEquals(ADDED, lineBackground(right, 0));
        // "hello " is the base shade of a changed line, "world" and "earth" the darker one
        assertEquals(DELETED, characterBackground(left, 0));
        assertEquals(DELETED, characterBackground(left, 5));
        assertEquals(WORD_DELETED, characterBackground(left, 6));
        assertEquals(WORD_DELETED, characterBackground(left, 10));
        assertEquals(ADDED, characterBackground(right, 0));
        assertEquals(ADDED, characterBackground(right, 5));
        assertEquals(WORD_ADDED, characterBackground(right, 6));
        assertEquals(WORD_ADDED, characterBackground(right, 10));
    }

    @Test
    public void testUnchangedTextHasNoCharacterBackground() {
        Parts parts = new Parts("a\nb", "a\nB");

        assertNull(characterBackground(parts.panes.get(0), 0));
        assertNull(characterBackground(parts.panes.get(1), 0));
    }

    @Test
    public void testUnequalChangedBlocksAreColouredAndPadded() throws Exception {
        Parts parts = new Parts("a", "x\ny\nz");
        JTextPane left = parts.panes.get(0);
        JTextPane right = parts.panes.get(1);

        assertEquals(DELETED, lineBackground(left, 0));
        assertEquals(PADDING, lineBackground(left, 1));
        assertEquals(PADDING, lineBackground(left, 2));
        assertEquals(ADDED, lineBackground(right, 0));
        assertEquals(ADDED, lineBackground(right, 1));
        assertEquals(ADDED, lineBackground(right, 2));

        Parts shrinking = new Parts("x\ny", "a");
        assertEquals(DELETED, lineBackground(shrinking.panes.get(0), 0));
        assertEquals(DELETED, lineBackground(shrinking.panes.get(0), 1));
        assertEquals(ADDED, lineBackground(shrinking.panes.get(1), 0));
        assertEquals(PADDING, lineBackground(shrinking.panes.get(1), 1));
    }

    @Test
    public void testLineNumberColumnIsAsWideAsFourDigitsPlusMargin() {
        Parts small = new Parts("a\nb\nc", "a\nb\nc");
        JTextArea area = small.lineNumbers(0);
        FontMetrics metrics = area.getFontMetrics(area.getFont());
        // The widest number is padded to at least four digits, plus two characters of margin.
        assertEquals(metrics.charWidth('0') * 6, area.getPreferredSize().width);
        assertEquals(metrics.charWidth('0') * 6, small.lineNumbers(1).getPreferredSize().width);
    }

    @Test
    public void testBothSidesStartScrolledToTheTop() throws Exception {
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < 200; i++) {
            text.append(i == 0 ? "" : "\n").append("line ").append(i);
        }
        // The caret follows inserted text on the event thread unless the panel puts it back.
        Parts parts = new Parts(text.toString(), text.toString() + "\nmore");

        assertEquals(0, parts.panes.get(0).getCaretPosition());
        assertEquals(0, parts.panes.get(1).getCaretPosition());
    }

    private static void layoutAll(Container container) {
        container.doLayout();
        for (Component child : container.getComponents()) {
            if (child instanceof Container) {
                layoutAll((Container) child);
            }
        }
    }

    @Test
    public void testScrollingOneSideScrollsTheOther() {
        // Long and many lines, laid out at a size that makes both sides scrollable in both directions.
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < 200; i++) {
            text.append(i == 0 ? "" : "\n").append("line ").append(i).append(" ").append("x".repeat(300));
        }
        Parts parts = new Parts(text.toString(), text + "\nmore");
        parts.panel.setSize(600, 300);
        layoutAll(parts.panel);
        JScrollBar leftVertical = parts.scrollPanes.get(0).getVerticalScrollBar();
        JScrollBar rightVertical = parts.scrollPanes.get(1).getVerticalScrollBar();
        JScrollBar leftHorizontal = parts.scrollPanes.get(0).getHorizontalScrollBar();
        JScrollBar rightHorizontal = parts.scrollPanes.get(1).getHorizontalScrollBar();

        leftVertical.setValue(30);
        assertEquals(30, leftVertical.getValue());
        assertEquals(30, rightVertical.getValue());
        rightVertical.setValue(50);
        assertEquals(50, rightVertical.getValue());
        assertEquals(50, leftVertical.getValue());
        leftHorizontal.setValue(20);
        assertEquals(20, leftHorizontal.getValue());
        assertEquals(20, rightHorizontal.getValue());
        rightHorizontal.setValue(40);
        assertEquals(40, rightHorizontal.getValue());
        assertEquals(40, leftHorizontal.getValue());
        // Syncing does not leave a side stuck: the next scroll still goes through.
        leftVertical.setValue(10);
        assertEquals(10, rightVertical.getValue());
    }

    @Test
    public void testScrollingTheLongerRightSideToTheEndDoesNotPullItBack() {
        assertLongSideScrollsToItsEnd(1, 5);
    }

    @Test
    public void testScrollingTheLongerLeftSideToTheEndDoesNotPullItBack() {
        assertLongSideScrollsToItsEnd(0, 5);
    }

    @Test
    public void testScrollingTheWiderRightSideToTheEndDoesNotPullItBack() {
        assertLongSideScrollsToItsEnd(1, 150);
    }

    @Test
    public void testScrollingTheWiderLeftSideToTheEndDoesNotPullItBack() {
        assertLongSideScrollsToItsEnd(0, 150);
    }

    /**
     * One side has longer lines and more of them, so it scrolls further than the other. Scrolling it to the
     * end takes the other side only as far as that side can go; the other side's clamped position must not
     * drag the long side back. With short lines on the other side that side has no horizontal scroll bar,
     * so its view is taller and the two scroll different distances vertically too.
     */
    private static void assertLongSideScrollsToItsEnd(int longSide, int shortLineLength) {
        StringBuilder shortLines = new StringBuilder();
        StringBuilder longLines = new StringBuilder();
        for (int i = 0; i < 100; i++) {
            shortLines.append(i == 0 ? "" : "\n").append("line ").append(i).append(" ").append("x".repeat(shortLineLength));
            longLines.append(i == 0 ? "" : "\n").append("line ").append(i).append(" ").append("x".repeat(400));
        }
        String longText = longLines + "\n" + "extra\n".repeat(100);
        Parts parts = longSide == 1 ? new Parts(shortLines.toString(), longText) : new Parts(longText, shortLines.toString());
        parts.panel.setSize(600, 300);
        layoutAll(parts.panel);
        JScrollPane longPane = parts.scrollPanes.get(longSide);
        JScrollPane shortPane = parts.scrollPanes.get(1 - longSide);
        JScrollBar longVertical = longPane.getVerticalScrollBar();
        JScrollBar shortVertical = shortPane.getVerticalScrollBar();
        JScrollBar longHorizontal = longPane.getHorizontalScrollBar();
        JScrollBar shortHorizontal = shortPane.getHorizontalScrollBar();
        int longVerticalEnd = longVertical.getMaximum() - longVertical.getVisibleAmount();
        int longHorizontalEnd = longHorizontal.getMaximum() - longHorizontal.getVisibleAmount();
        int shortVerticalEnd = shortVertical.getMaximum() - shortVertical.getVisibleAmount();
        int shortHorizontalEnd = shortHorizontal.getMaximum() - shortHorizontal.getVisibleAmount();
        if (shortLineLength < 100) {
            assertTrue(longVerticalEnd + " <= " + shortVerticalEnd, longVerticalEnd > shortVerticalEnd);
        } else {
            assertTrue("the short side scrolls sideways too", shortHorizontalEnd > 0);
        }
        assertTrue(longHorizontalEnd + " <= " + shortHorizontalEnd, longHorizontalEnd > shortHorizontalEnd);

        longVertical.setValue(longVerticalEnd);
        longHorizontal.setValue(longHorizontalEnd);

        assertEquals(longVerticalEnd, longVertical.getValue());
        assertEquals(longHorizontalEnd, longHorizontal.getValue());
        assertEquals(shortVerticalEnd, shortVertical.getValue());
        assertEquals(shortHorizontalEnd, shortHorizontal.getValue());

        // From the other side: the short side goes to its end, the long side follows to that position.
        longVertical.setValue(0);
        longHorizontal.setValue(0);
        assertEquals(0, shortVertical.getValue());
        assertEquals(0, shortHorizontal.getValue());
        shortVertical.setValue(shortVerticalEnd);
        shortHorizontal.setValue(shortHorizontalEnd);
        assertEquals(shortVerticalEnd, shortVertical.getValue());
        assertEquals(shortHorizontalEnd, shortHorizontal.getValue());
        assertEquals(shortVerticalEnd, longVertical.getValue());
        assertEquals(shortHorizontalEnd, longHorizontal.getValue());
    }

    @Test
    public void testTextIsAtLeastAsWideAsTheViewport() {
        Parts parts = new Parts("a", "b");
        parts.panel.setSize(800, 300);
        layoutAll(parts.panel);

        for (int side = 0; side < 2; side++) {
            int viewportWidth = parts.scrollPanes.get(side).getViewport().getWidth();
            assertTrue(viewportWidth > 100);
            assertTrue(parts.panes.get(side).getWidth() + " < " + viewportWidth,
                    parts.panes.get(side).getWidth() >= viewportWidth);
        }
    }

    @Test
    public void testTextIsDrawnOverTheBackground() throws Exception {
        Parts parts = new Parts("WWWWWWWWWW\nb", "WWWWWWWWWW\nc");
        JTextPane pane = parts.panes.get(0);
        pane.setSize(600, 400);
        BufferedImage image = new BufferedImage(600, 400, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        pane.paint(g);
        g.dispose();
        Rectangle2D line = pane.modelToView2D(0);

        int dark = 0;
        for (int x = 0; x < 120; x++) {
            for (int y = (int) line.getY(); y < line.getY() + line.getHeight(); y++) {
                Color c = new Color(image.getRGB(x, y));
                if (c.getRed() < 128 && c.getGreen() < 128 && c.getBlue() < 128) {
                    dark++;
                }
            }
        }
        assertTrue("dark pixels in the first line: " + dark, dark > 10);
    }

    @Test
    public void testChangedLineEndingInUnchangedTextIsHighlightedOnlyWhereItDiffers() {
        Parts parts = new Parts("abc def", "abX def");

        assertEquals(DELETED, characterBackground(parts.panes.get(0), 0));
        assertEquals(WORD_DELETED, characterBackground(parts.panes.get(0), 2));
        assertEquals(DELETED, characterBackground(parts.panes.get(0), 3));
        assertEquals(DELETED, characterBackground(parts.panes.get(0), 6));
        assertEquals("abc def", parts.panes.get(0).getText());
        assertEquals(WORD_ADDED, characterBackground(parts.panes.get(1), 2));
        assertEquals(ADDED, characterBackground(parts.panes.get(1), 6));
        assertEquals("abX def", parts.panes.get(1).getText());
    }

    @Test
    public void testLayoutAndSizes() {
        Parts parts = new Parts("a", "b");

        assertTrue(parts.panel.getLayout() instanceof BorderLayout);
        assertSame(parts.splits.get(0), ((BorderLayout) parts.panel.getLayout()).getLayoutComponent(BorderLayout.CENTER));
        JSplitPane split = parts.splits.get(0);
        assertEquals(0.5, split.getResizeWeight(), 0.0);
        assertSame(parts.scrollPanes.get(0), split.getLeftComponent());
        assertSame(parts.scrollPanes.get(1), split.getRightComponent());
        for (int side = 0; side < 2; side++) {
            JScrollPane scroll = parts.scrollPanes.get(side);
            // Fixed zero sizes, so the content does not drive the layout.
            assertEquals(new Dimension(0, 0), scroll.getMinimumSize());
            assertEquals(new Dimension(0, 0), scroll.getPreferredSize());
            assertEquals(Color.WHITE, scroll.getViewport().getBackground());
            assertNotNull(scroll.getRowHeader());
            assertSame(parts.panes.get(side), scroll.getViewport().getView());
        }
    }

    @Test
    public void testTextAndLineNumberAppearance() {
        Parts parts = new Parts("a", "b");

        for (int side = 0; side < 2; side++) {
            JTextPane pane = parts.panes.get(side);
            assertFalse(pane.isEditable());
            assertFalse(pane.isOpaque());
            assertEquals(new Font("Monospaced", Font.PLAIN, 12), pane.getFont());

            JTextArea numbers = parts.lineNumbers(side);
            assertFalse(numbers.isEditable());
            assertEquals(new Font("Monospaced", Font.PLAIN, 12), numbers.getFont());
            assertEquals(new Color(240, 240, 240), numbers.getBackground());
            assertEquals(Color.GRAY, numbers.getForeground());
            assertSame(numbers, parts.scrollPanes.get(side).getRowHeader().getView());
        }
    }

    @Test
    public void testHighlightsAreClippedToTheLine() {
        // A change that runs past the end of the line it is applied to marks only the line's own characters.
        com.github.difflib.patch.Patch<String> patch = com.github.difflib.DiffUtils.diff(
                SimpleDiffPanel.toCharList("abc"), SimpleDiffPanel.toCharList("xyz"));

        boolean[] highlights = SimpleDiffPanel.computeInlineHighlights(2, patch, true);

        assertArrayEquals(new boolean[] {true, true}, highlights);
    }
}
