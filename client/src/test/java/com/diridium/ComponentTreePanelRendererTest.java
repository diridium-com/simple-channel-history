// SPDX-FileCopyrightText: Copyright 2025-2026 Diridium Technologies Inc.
// SPDX-License-Identifier: MPL-2.0

package com.diridium;

import static org.junit.Assert.*;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.LinkedHashMap;
import java.util.Map;

import javax.swing.Icon;
import javax.swing.JCheckBox;
import javax.swing.JLabel;
import javax.swing.JTree;
import javax.swing.tree.DefaultMutableTreeNode;
import javax.swing.tree.DefaultTreeCellRenderer;
import javax.swing.tree.TreeCellRenderer;

import org.junit.Test;

/**
 * How each row of the component tree looks: its text, icon and colour for each kind of change.
 *
 * <p>The icon size, icon edge and exact colour checks pin the current look on purpose, so a mutation that drops a
 * styling call is caught. Restyling the panel means updating them.
 *
 * <p>The tree reuses one renderer for every row, and the base renderer keeps the font it was last given, so a font
 * set for one row stays for the next unless the renderer sets it again. Changed rows are bold; the last two tests
 * check that an unchanged row drawn after one is not.
 */
public class ComponentTreePanelRendererTest {

    private static final Color MODIFIED = new Color(200, 130, 0);
    private static final Color LEFT_ONLY = new Color(200, 50, 50);
    private static final Color RIGHT_ONLY = new Color(50, 140, 50);
    private static final Color UNCHANGED = Color.GRAY;

    private static final ComponentTreePanel.ChangeType[] TYPES = {
        ComponentTreePanel.ChangeType.UNCHANGED, ComponentTreePanel.ChangeType.MODIFIED,
        ComponentTreePanel.ChangeType.LEFT_ONLY, ComponentTreePanel.ChangeType.RIGHT_ONLY};

    /**
     * A panel with one component, changed on the right if asked. Building a panel draws its rows with the shared
     * renderer, so with no change it has drawn no bold row before a test renders one.
     */
    private static ComponentTreePanel panel(boolean withChange) {
        Map<String, DecomposedComponent> left = new LinkedHashMap<>();
        left.put("G/a", new DecomposedComponent("G/a", "a", "1", "G"));
        Map<String, DecomposedComponent> right = new LinkedHashMap<>(left);
        if (withChange) {
            right.put("G/a", new DecomposedComponent("G/a", "a", "2", "G"));
        }
        return new ComponentTreePanel(left, right, null, null);
    }

    /** The row the panel's tree draws for value, a tree node such as {@link #component} returns. */
    private static JLabel render(ComponentTreePanel panel, Object value) {
        JTree tree = ComponentTreePanelTestSupport.findTree(panel);
        TreeCellRenderer renderer = tree.getCellRenderer();
        return (JLabel) renderer.getTreeCellRendererComponent(tree, value, false, false, true, 0, false);
    }

    /** The row the tree draws for a node holding userObject, a ComponentNodeData or GroupNodeData. */
    private static JLabel renderUserObject(JTree tree, Object userObject) {
        TreeCellRenderer renderer = tree.getCellRenderer();
        return (JLabel) renderer.getTreeCellRendererComponent(tree, new DefaultMutableTreeNode(userObject),
                false, false, true, 0, false);
    }

    private static DefaultMutableTreeNode component(ComponentTreePanel.ChangeType type) {
        return new DefaultMutableTreeNode(new ComponentTreePanel.ComponentNodeData("k", "Name", type));
    }

    private static DefaultMutableTreeNode group(ComponentTreePanel.ChangeType type) {
        return new DefaultMutableTreeNode(new ComponentTreePanel.GroupNodeData("Name", type));
    }

    private static Color colorOf(Icon icon) {
        BufferedImage image = new BufferedImage(icon.getIconWidth(), icon.getIconHeight(), BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = image.createGraphics();
        icon.paintIcon(null, g, 0, 0);
        g.dispose();
        return new Color(image.getRGB(icon.getIconWidth() / 2, icon.getIconHeight() / 2), true);
    }

    private static Color expectedColor(ComponentTreePanel.ChangeType type) {
        return switch (type) {
            case MODIFIED -> MODIFIED;
            case LEFT_ONLY -> LEFT_ONLY;
            case RIGHT_ONLY -> RIGHT_ONLY;
            case UNCHANGED -> UNCHANGED;
        };
    }

    private static String expectedSuffix(ComponentTreePanel.ChangeType type) {
        return switch (type) {
            case MODIFIED -> " (changed)";
            case LEFT_ONLY -> " (removed)";
            case RIGHT_ONLY -> " (added)";
            case UNCHANGED -> "";
        };
    }

    @Test
    public void testNodeLabelsNameTheChange() {
        for (ComponentTreePanel.ChangeType type : TYPES) {
            assertEquals(type.name(), "Name" + expectedSuffix(type),
                    new ComponentTreePanel.ComponentNodeData("k", "Name", type).toStringWithLabel());
            assertEquals(type.name(), "Name" + expectedSuffix(type),
                    new ComponentTreePanel.GroupNodeData("Name", type).toStringWithLabel());
        }
        assertEquals("Name", new ComponentTreePanel.ComponentNodeData("k", "Name", TYPES[1]).toString());
        assertEquals("Name", new ComponentTreePanel.GroupNodeData("Name", TYPES[1]).toString());
        assertEquals("k", new ComponentTreePanel.ComponentNodeData("k", "Name", TYPES[1]).key);
    }

    @Test
    public void testRowTextHasTheChangeLabelWhileLabelsAreShown() {
        ComponentTreePanel panel = panel(false);
        for (ComponentTreePanel.ChangeType type : TYPES) {
            assertEquals(type.name(), "Name" + expectedSuffix(type), render(panel, component(type)).getText());
            assertEquals(type.name(), "Name" + expectedSuffix(type), render(panel, group(type)).getText());
        }
    }

    @Test
    public void testRowTextHasNoLabelWhenLabelsAreHidden() {
        ComponentTreePanel panel = panel(false);
        JCheckBox labels = ComponentTreePanelTestSupport.findCheckBox(panel, "Show Labels");
        labels.doClick(0);
        assertFalse(labels.isSelected());

        for (ComponentTreePanel.ChangeType type : TYPES) {
            assertEquals(type.name(), "Name", render(panel, component(type)).getText());
            assertEquals(type.name(), "Name", render(panel, group(type)).getText());
        }
    }

    @Test
    public void testRowIconIsACircleInTheChangeColour() {
        ComponentTreePanel panel = panel(false);
        for (ComponentTreePanel.ChangeType type : TYPES) {
            for (DefaultMutableTreeNode node : new DefaultMutableTreeNode[] {component(type), group(type)}) {
                Icon icon = render(panel, node).getIcon();
                assertNotNull(type.name(), icon);
                assertEquals(7, icon.getIconWidth());
                assertEquals(7, icon.getIconHeight());
                assertEquals(type.name(), expectedColor(type), colorOf(icon));
            }
        }
    }

    @Test
    public void testChangedRowsAreBoldInTheChangeColour() {
        for (ComponentTreePanel.ChangeType type : new ComponentTreePanel.ChangeType[] {TYPES[1], TYPES[2], TYPES[3]}) {
            for (DefaultMutableTreeNode node : new DefaultMutableTreeNode[] {component(type), group(type)}) {
                ComponentTreePanel panel = panel(false);
                JLabel label = render(panel, node);
                assertEquals(type.name(), expectedColor(type), label.getForeground());
                assertEquals(type.name(), ComponentTreePanelTestSupport.findTree(panel).getFont().deriveFont(java.awt.Font.BOLD),
                        label.getFont());
            }
        }
    }

    @Test
    public void testUnchangedRowKeepsTheTreesOwnColour() {
        ComponentTreePanel panel = panel(false);
        for (DefaultMutableTreeNode node : new DefaultMutableTreeNode[] {component(TYPES[0]), group(TYPES[0])}) {
            JLabel label = render(panel, node);
            // The colour the tree itself uses for text that is not selected.
            JTree tree = ComponentTreePanelTestSupport.findTree(panel);
            assertEquals(((DefaultTreeCellRenderer) tree.getCellRenderer()).getTextNonSelectionColor(), label.getForeground());
            assertEquals(tree.getFont(), label.getFont());
        }
    }

    @Test
    public void testRowThatIsNeitherAComponentNorAGroupIsLeftAsTheTreeDraws() {
        ComponentTreePanel panel = panel(false);

        // The invisible root holds a plain string; a bare string is not even a tree node.
        assertEquals("Components", render(panel, new DefaultMutableTreeNode("Components")).getText());
        assertEquals("plain", render(panel, "plain").getText());
    }

    @Test
    public void testIconEdgeIsSmooth() {
        // A pixel the circle only partly covers is neither the full colour nor transparent.
        Icon icon = render(panel(false), component(TYPES[1])).getIcon();
        BufferedImage image = new BufferedImage(7, 7, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = image.createGraphics();
        icon.paintIcon(null, g, 0, 0);
        g.dispose();

        int alpha = new Color(image.getRGB(0, 1), true).getAlpha();

        assertTrue("alpha " + alpha, alpha > 0 && alpha < 255);
    }

    @Test
    public void testUnchangedRowAfterAChangedRowIsNotBold() {
        JTree tree = ComponentTreePanelTestSupport.findTree(panel(false));
        Object[][] rows = {
            { new ComponentTreePanel.ComponentNodeData("k", "Changed", ComponentTreePanel.ChangeType.MODIFIED),
              new ComponentTreePanel.ComponentNodeData("k", "Unchanged", ComponentTreePanel.ChangeType.UNCHANGED) },
            { new ComponentTreePanel.GroupNodeData("Changed", ComponentTreePanel.ChangeType.MODIFIED),
              new ComponentTreePanel.GroupNodeData("Unchanged", ComponentTreePanel.ChangeType.UNCHANGED) },
        };
        for (Object[] pair : rows) {
            assertTrue("changed row is bold", renderUserObject(tree, pair[0]).getFont().isBold());
            assertEquals("unchanged row after it", tree.getFont(), renderUserObject(tree, pair[1]).getFont());
        }
    }

    @Test
    public void testUnchangedRowIsNotBoldInAPanelWithChanges() {
        // Building a panel with a change already draws its changed rows with the shared renderer.
        JTree tree = ComponentTreePanelTestSupport.findTree(panel(true));
        JLabel label = renderUserObject(tree,
                new ComponentTreePanel.ComponentNodeData("k", "Unchanged", ComponentTreePanel.ChangeType.UNCHANGED));
        assertEquals(tree.getFont(), label.getFont());
    }
}
