// SPDX-FileCopyrightText: Copyright 2025-2026 Diridium Technologies Inc.
// SPDX-License-Identifier: MPL-2.0

package com.diridium;

import static org.junit.Assert.*;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Container;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import javax.swing.JCheckBox;
import javax.swing.JScrollPane;
import javax.swing.JTree;
import javax.swing.RepaintManager;
import javax.swing.tree.DefaultMutableTreeNode;
import javax.swing.tree.TreePath;
import javax.swing.tree.TreeSelectionModel;

import org.junit.Test;

/** The tree ComponentTreePanel builds from two versions of a channel: its groups, labels, selection and filters. */
public class ComponentTreePanelTreeTest {

    private static void put(Map<String, DecomposedComponent> map, String key, String displayName, String content,
            String group) {
        map.put(key, new DecomposedComponent(key, displayName, content, group));
    }

    /** The versions compared in most tests. Keys in the order the tree groups them. */
    private static Map<String, DecomposedComponent> left() {
        Map<String, DecomposedComponent> m = new LinkedHashMap<>();
        put(m, "Channel Scripts/Undeploy Script", "Undeploy Script", "same", "Channel Scripts");
        put(m, "Channel Scripts/Deploy Script", "Deploy Script", "old", "Channel Scripts");
        put(m, "Source Connector/Configuration", "Configuration", "src", "Source Connector");
        put(m, "Destination [1]/Configuration", "Configuration", "cfg", "Destination [1]");
        put(m, "Destination [1]/Script", "Script", "old script", "Destination [1]");
        put(m, "Destination [1]/Filter/Step 0", "Step 0: F", "f", "Destination [1]/Filter");
        put(m, "Destination [1]/Transformer/Step 0", "Step 0: T", "t1", "Destination [1]/Transformer");
        put(m, "Destination [1]/Transformer/Step 1", "Step 1: U", "u", "Destination [1]/Transformer");
        return m;
    }

    private static Map<String, DecomposedComponent> right() {
        Map<String, DecomposedComponent> m = left();
        put(m, "Channel Scripts/Deploy Script", "Deploy Script", "new", "Channel Scripts");
        m.remove("Destination [1]/Script");
        put(m, "Destination [1]/Transformer/Step 0", "Step 0: T", "t2", "Destination [1]/Transformer");
        put(m, "Destination [2]/Configuration", "Configuration", "added", "Destination [2]");
        return m;
    }

    private static ComponentTreePanel panel() {
        Map<String, String> leftNames = new LinkedHashMap<>();
        leftNames.put("Source Connector", "Source: left name");
        leftNames.put("Destination [1]", "Destination: Old [1]");
        Map<String, String> rightNames = new LinkedHashMap<>();
        rightNames.put("Destination [1]", "Destination: New [1]");
        rightNames.put("Destination [2]", "Destination: Two [2]");
        return new ComponentTreePanel(left(), right(), leftNames, rightNames);
    }

    static JTree findTree(Container container) {
        for (Component child : container.getComponents()) {
            if (child instanceof JTree) {
                return (JTree) child;
            }
            if (child instanceof Container) {
                JTree found = findTree((Container) child);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    static JCheckBox findCheckBox(Container container, String text) {
        for (Component child : container.getComponents()) {
            if (child instanceof JCheckBox && text.equals(((JCheckBox) child).getText())) {
                return (JCheckBox) child;
            }
            if (child instanceof Container) {
                JCheckBox found = findCheckBox((Container) child, text);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    /** Each node below the root as "G" (group) or "L" (component), its label and its change type, indented by depth. */
    private static List<String> outline(ComponentTreePanel panel) {
        JTree tree = findTree(panel);
        assertNotNull(tree);
        List<String> lines = new ArrayList<>();
        DefaultMutableTreeNode root = (DefaultMutableTreeNode) tree.getModel().getRoot();
        Enumeration<?> nodes = root.preorderEnumeration();
        while (nodes.hasMoreElements()) {
            DefaultMutableTreeNode node = (DefaultMutableTreeNode) nodes.nextElement();
            if (node == root) {
                continue;
            }
            Object data = node.getUserObject();
            String indent = "  ".repeat(node.getLevel() - 1);
            if (data instanceof ComponentTreePanel.GroupNodeData g) {
                lines.add(indent + "G " + g + " " + g.changeType);
            } else if (data instanceof ComponentTreePanel.ComponentNodeData c) {
                lines.add(indent + "L " + c + " " + c.changeType);
            } else {
                fail("unexpected node " + data);
            }
        }
        return lines;
    }

    private static String selectedKey(ComponentTreePanel panel) {
        Object node = findTree(panel).getLastSelectedPathComponent();
        if (node == null) {
            return null;
        }
        Object data = ((DefaultMutableTreeNode) node).getUserObject();
        return data instanceof ComponentTreePanel.ComponentNodeData c ? c.key : "group:" + data;
    }

    private static DefaultMutableTreeNode nodeFor(JTree tree, String label) {
        Enumeration<?> nodes = ((DefaultMutableTreeNode) tree.getModel().getRoot()).preorderEnumeration();
        while (nodes.hasMoreElements()) {
            DefaultMutableTreeNode node = (DefaultMutableTreeNode) nodes.nextElement();
            if (label.equals(String.valueOf(node.getUserObject()))) {
                return node;
            }
        }
        throw new AssertionError("no node labelled " + label);
    }

    @Test
    public void testTreeShowsGroupsSubGroupsAndChangeTypes() {
        assertEquals(List.of(
                "G Channel Scripts MODIFIED",
                "  L Undeploy Script UNCHANGED",
                "  L Deploy Script MODIFIED",
                "G Source: left name UNCHANGED",
                "  L Configuration UNCHANGED",
                "G Destination: New [1] MODIFIED",
                "  L Configuration UNCHANGED",
                "  L Script LEFT_ONLY",
                "  G Filter UNCHANGED",
                "    L Step 0: F UNCHANGED",
                "  G Transformer MODIFIED",
                "    L Step 0: T MODIFIED",
                "    L Step 1: U UNCHANGED",
                "G Destination: Two [2] RIGHT_ONLY",
                "  L Configuration RIGHT_ONLY"), outline(panel()));
    }

    @Test
    public void testCounts() {
        ComponentTreePanel panel = panel();
        // Deploy Script, Script, Transformer Step 0 and the added configuration
        assertEquals(4, panel.getChangedCount());
        assertEquals(9, panel.getTotalCount());
    }

    @Test
    public void testGroupNameFromEitherVersionAlone() {
        // One version's names only: the group still gets its display name.
        Map<String, String> names = new LinkedHashMap<>();
        names.put("Source Connector", "Source: only here");
        List<String> withLeftNames = outline(new ComponentTreePanel(left(), right(), names, null));
        assertTrue(withLeftNames.toString(), withLeftNames.contains("G Source: only here UNCHANGED"));
        List<String> withRightNames = outline(new ComponentTreePanel(left(), right(), null, names));
        assertTrue(withRightNames.toString(), withRightNames.contains("G Source: only here UNCHANGED"));
        List<String> withNone = outline(new ComponentTreePanel(left(), right(), null, null));
        assertTrue(withNone.toString(), withNone.contains("G Source Connector UNCHANGED"));
    }

    @Test
    public void testShowChangedOnlyHidesUnchangedParts() {
        ComponentTreePanel panel = panel();
        JCheckBox changedOnly = findCheckBox(panel, "Show Changed Only");
        assertNotNull(changedOnly);
        assertFalse(changedOnly.isSelected());

        changedOnly.doClick(0);

        assertEquals(List.of(
                "G Channel Scripts MODIFIED",
                "  L Deploy Script MODIFIED",
                "G Destination: New [1] MODIFIED",
                "  L Script LEFT_ONLY",
                "  G Transformer MODIFIED",
                "    L Step 0: T MODIFIED",
                "G Destination: Two [2] RIGHT_ONLY",
                "  L Configuration RIGHT_ONLY"), outline(panel));

        changedOnly.doClick(0);

        assertEquals(15, outline(panel).size());
    }

    @Test
    public void testShowChangedOnlyOnAnUnchangedChannelLeavesNothing() {
        ComponentTreePanel panel = new ComponentTreePanel(left(), left(), null, null);
        assertEquals(0, panel.getChangedCount());
        assertEquals(13, outline(panel).size());
        assertNull(selectedKey(panel));

        findCheckBox(panel, "Show Changed Only").doClick(0);

        assertEquals(List.of(), outline(panel));
        assertNull(selectedKey(panel));
    }

    @Test
    public void testFirstChangedComponentIsSelected() {
        // Undeploy Script comes first and is unchanged; the changed one after it is selected.
        assertEquals("Channel Scripts/Deploy Script", selectedKey(panel()));
    }

    @Test
    public void testFirstChangedComponentInASubGroupIsSelected() {
        Map<String, DecomposedComponent> l = new LinkedHashMap<>();
        put(l, "Source Connector/Configuration", "Configuration", "c", "Source Connector");
        put(l, "Destination [1]/Configuration", "Configuration", "c", "Destination [1]");
        put(l, "Destination [1]/Filter/Step 0", "Step 0", "s0", "Destination [1]/Filter");
        put(l, "Destination [1]/Filter/Step 1", "Step 1", "s1", "Destination [1]/Filter");
        Map<String, DecomposedComponent> r = new LinkedHashMap<>(l);
        put(r, "Destination [1]/Filter/Step 1", "Step 1", "s1 changed", "Destination [1]/Filter");

        assertEquals("Destination [1]/Filter/Step 1", selectedKey(new ComponentTreePanel(l, r, null, null)));
    }

    @Test
    public void testSelectionIsReportedToTheListener() {
        ComponentTreePanel panel = panel();
        JTree tree = findTree(panel);
        List<String> heard = new ArrayList<>();

        panel.setComponentSelectionListener(heard::add);
        // The selection made while the panel was built is replayed to a listener set afterwards.
        assertEquals(java.util.Arrays.asList("Channel Scripts/Deploy Script"), heard);

        heard.clear();
        tree.setSelectionPath(new TreePath(nodeFor(tree, "Script").getPath()));
        assertEquals(java.util.Arrays.asList("Destination [1]/Script"), heard);

        // A group has no component: the listener hears null.
        heard.clear();
        tree.setSelectionPath(new TreePath(nodeFor(tree, "Channel Scripts").getPath()));
        assertEquals(java.util.Arrays.asList((String) null), heard);

        // Clearing the selection tells nobody.
        heard.clear();
        tree.clearSelection();
        assertEquals(List.of(), heard);
    }

    @Test
    public void testSelectingWithoutAListenerIsHarmless() {
        ComponentTreePanel panel = panel();
        JTree tree = findTree(panel);
        tree.setSelectionPath(new TreePath(nodeFor(tree, "Script").getPath()));
        tree.clearSelection();
        tree.setSelectionPath(new TreePath(nodeFor(tree, "Script").getPath()));
        // Taking the listener away while a component is selected
        panel.setComponentSelectionListener(null);
        tree.setSelectionPath(new TreePath(nodeFor(tree, "Configuration").getPath()));
        assertEquals("Source Connector/Configuration", selectedKey(panel));
    }

    @Test
    public void testListenerSetWhileAGroupIsSelectedHearsNothing() {
        ComponentTreePanel panel = panel();
        JTree tree = findTree(panel);
        tree.setSelectionPath(new TreePath(nodeFor(tree, "Channel Scripts").getPath()));
        List<String> heard = new ArrayList<>();

        panel.setComponentSelectionListener(heard::add);

        assertEquals(List.of(), heard);
    }

    @Test
    public void testGroupsAndSubGroupsStartExpanded() {
        ComponentTreePanel panel = panel();
        JTree tree = findTree(panel);

        for (String label : List.of("Channel Scripts", "Destination: New [1]", "Filter", "Transformer", "Destination: Two [2]")) {
            assertTrue(label, tree.isExpanded(new TreePath(nodeFor(tree, label).getPath())));
        }
        assertEquals("Deploy Script is visible without opening anything", "Deploy Script",
                String.valueOf(((DefaultMutableTreeNode) tree.getPathForRow(2).getLastPathComponent()).getUserObject()));
        // Changing the filter rebuilds the tree: the groups that remain are expanded again.
        findCheckBox(panel, "Show Changed Only").doClick(0);
        assertTrue(tree.isExpanded(new TreePath(nodeFor(tree, "Transformer").getPath())));
        assertTrue(tree.isExpanded(new TreePath(nodeFor(tree, "Channel Scripts").getPath())));
    }

    @Test
    public void testSubGroupOfAReorderedTransformerSaysSo() {
        Map<String, DecomposedComponent> l = new LinkedHashMap<>();
        put(l, "D/Configuration", "Configuration", "c", "D");
        put(l, "D/Transformer/Step 0", "Step 0: A", "<sequenceNumber>0</sequenceNumber>a", "D/Transformer");
        put(l, "D/Transformer/Step 1", "Step 1: B", "<sequenceNumber>1</sequenceNumber>b", "D/Transformer");
        Map<String, DecomposedComponent> r = new LinkedHashMap<>(l);
        put(r, "D/Transformer/Step 0", "Step 0: B", "<sequenceNumber>0</sequenceNumber>b", "D/Transformer");
        put(r, "D/Transformer/Step 1", "Step 1: A", "<sequenceNumber>1</sequenceNumber>a", "D/Transformer");

        assertEquals(List.of(
                "G D MODIFIED",
                "  L Configuration UNCHANGED",
                "  G Transformer (steps reordered) MODIFIED",
                "    L Step 0: A MODIFIED",
                "    L Step 1: B MODIFIED"), outline(new ComponentTreePanel(l, r, null, null)));
    }

    @Test
    public void testReorderCheckIgnoresSubGroupsMissingFromTheOtherVersion() {
        Map<String, DecomposedComponent> l = new LinkedHashMap<>();
        put(l, "D/Transformer/Step 0", "Step 0", "a", "D/Transformer");
        put(l, "D/Transformer/Step 1", "Step 1", "b", "D/Transformer");
        Map<String, DecomposedComponent> r = new LinkedHashMap<>();
        put(r, "D/Configuration", "Configuration", "c", "D");

        assertEquals(java.util.Set.of(), ComponentTreePanel.reorderedSubGroups(l, r));
    }

    @Test
    public void testReorderCheckLeavesUnchangedAndResizedSubGroupsAlone() {
        Map<String, DecomposedComponent> l = new LinkedHashMap<>();
        put(l, "D/Transformer/Step 0", "Step 0", "a", "D/Transformer");
        put(l, "D/Transformer/Step 1", "Step 1", "b", "D/Transformer");
        put(l, "D/Filter/Step 0", "Step 0", "x", "D/Filter");
        put(l, "D/Filter/Step 1", "Step 1", "y", "D/Filter");
        Map<String, DecomposedComponent> r = new LinkedHashMap<>(l);
        // Filter loses a step: different size, not a reorder. Transformer is identical.
        r.remove("D/Filter/Step 1");

        assertEquals(java.util.Set.of(), ComponentTreePanel.reorderedSubGroups(l, r));
    }

    @Test
    public void testReorderCheckIgnoresGroupsThatAreNotSubGroups() {
        // Two components of a top-level group swap contents: not a step reorder.
        Map<String, DecomposedComponent> l = new LinkedHashMap<>();
        put(l, "G/A", "A", "one", "G");
        put(l, "G/B", "B", "two", "G");
        Map<String, DecomposedComponent> r = new LinkedHashMap<>();
        put(r, "G/A", "A", "two", "G");
        put(r, "G/B", "B", "one", "G");

        assertEquals(java.util.Set.of(), ComponentTreePanel.reorderedSubGroups(l, r));
    }

    @Test
    public void testLayoutPutsTheTreeInTheCentreAndTheCheckBoxesBelow() {
        ComponentTreePanel panel = panel();
        BorderLayout layout = (BorderLayout) panel.getLayout();

        Component centre = layout.getLayoutComponent(BorderLayout.CENTER);
        assertTrue(String.valueOf(centre), centre instanceof JScrollPane);
        assertSame(findTree(panel), ((JScrollPane) centre).getViewport().getView());
        Component south = layout.getLayoutComponent(BorderLayout.SOUTH);
        assertNotNull(south);
        assertSame(south, findCheckBox(panel, "Show Changed Only").getParent());
        assertSame(south, findCheckBox(panel, "Show Labels").getParent());
        assertFalse(findCheckBox(panel, "Show Changed Only").isSelected());
        assertTrue(findCheckBox(panel, "Show Labels").isSelected());
    }

    @Test
    public void testTreeSettings() {
        JTree tree = findTree(panel());

        assertEquals(TreeSelectionModel.SINGLE_TREE_SELECTION, tree.getSelectionModel().getSelectionMode());
        assertFalse(tree.isRootVisible());
        assertTrue(tree.getShowsRootHandles());
    }

    @Test
    public void testTogglingLabelsRepaintsTheTree() {
        List<Component> repainted = new ArrayList<>();
        RepaintManager previous = RepaintManager.currentManager((Component) null);
        RepaintManager.setCurrentManager(new RepaintManager() {
            @Override
            public void addDirtyRegion(javax.swing.JComponent c, int x, int y, int w, int h) {
                repainted.add(c);
            }
        });
        try {
            ComponentTreePanel panel = panel();
            JTree tree = findTree(panel);
            repainted.clear();

            findCheckBox(panel, "Show Labels").doClick(0);

            assertTrue(repainted.toString(), repainted.contains(tree));
        } finally {
            RepaintManager.setCurrentManager(previous);
        }
    }

    @Test
    public void testSubGroupStepsOnlyInOneVersionAreListed() {
        Map<String, DecomposedComponent> l = new LinkedHashMap<>();
        put(l, "D/Configuration", "Configuration", "c", "D");
        put(l, "D/Transformer/Step 0", "Step 0: A", "a", "D/Transformer");
        put(l, "D/Transformer/Step 1", "Step 1: gone", "x", "D/Transformer");
        Map<String, DecomposedComponent> r = new LinkedHashMap<>(l);
        r.remove("D/Transformer/Step 1");
        put(r, "D/Transformer/Step 2", "Step 2: new", "y", "D/Transformer");

        assertEquals(List.of(
                "G D MODIFIED",
                "  L Configuration UNCHANGED",
                "  G Transformer MODIFIED",
                "    L Step 0: A UNCHANGED",
                "    L Step 1: gone LEFT_ONLY",
                "    L Step 2: new RIGHT_ONLY"), outline(new ComponentTreePanel(l, r, null, null)));
    }

    @Test
    public void testListenerSetWhileNothingIsSelectedHearsNothing() {
        ComponentTreePanel panel = new ComponentTreePanel(left(), left(), null, null);
        assertNull(selectedKey(panel));
        List<String> heard = new ArrayList<>();

        panel.setComponentSelectionListener(heard::add);

        assertEquals(List.of(), heard);
    }
}
