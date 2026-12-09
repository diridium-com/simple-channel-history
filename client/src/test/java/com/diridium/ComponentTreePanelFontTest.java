// SPDX-FileCopyrightText: Copyright 2026 Diridium Technologies Inc.
// SPDX-License-Identifier: MPL-2.0

package com.diridium;

import static org.junit.Assert.*;

import java.awt.Component;
import java.awt.Container;
import java.util.LinkedHashMap;
import java.util.Map;

import javax.swing.JLabel;
import javax.swing.JTree;
import javax.swing.tree.DefaultMutableTreeNode;
import javax.swing.tree.TreeCellRenderer;

import org.junit.Test;

/**
 * The tree reuses one renderer for every row, so a font set for one row stays for the next unless the renderer sets
 * it again. Changed rows are bold; an unchanged row drawn after one must not be.
 */
public class ComponentTreePanelFontTest {

    private static ComponentTreePanel panel(boolean withChange) {
        Map<String, DecomposedComponent> left = new LinkedHashMap<>();
        left.put("G/a", new DecomposedComponent("G/a", "a", "1", "G"));
        Map<String, DecomposedComponent> right = new LinkedHashMap<>(left);
        if (withChange) {
            right.put("G/a", new DecomposedComponent("G/a", "a", "2", "G"));
        }
        return new ComponentTreePanel(left, right, null, null);
    }

    private static JTree findTree(Container container) {
        for (Component child : container.getComponents()) {
            if (child instanceof JTree tree) {
                return tree;
            }
            if (child instanceof Container inner) {
                JTree found = findTree(inner);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    private static JLabel render(JTree tree, Object userObject) {
        TreeCellRenderer renderer = tree.getCellRenderer();
        return (JLabel) renderer.getTreeCellRendererComponent(tree, new DefaultMutableTreeNode(userObject),
                false, false, true, 0, false);
    }

    @Test
    public void testUnchangedRowAfterAChangedRowIsNotBold() {
        JTree tree = findTree(panel(false));
        Object[][] rows = {
            { new ComponentTreePanel.ComponentNodeData("k", "Changed", ComponentTreePanel.ChangeType.MODIFIED),
              new ComponentTreePanel.ComponentNodeData("k", "Unchanged", ComponentTreePanel.ChangeType.UNCHANGED) },
            { new ComponentTreePanel.GroupNodeData("Changed", ComponentTreePanel.ChangeType.MODIFIED),
              new ComponentTreePanel.GroupNodeData("Unchanged", ComponentTreePanel.ChangeType.UNCHANGED) },
        };
        for (Object[] pair : rows) {
            assertTrue("changed row is bold", render(tree, pair[0]).getFont().isBold());
            assertEquals("unchanged row after it", tree.getFont(), render(tree, pair[1]).getFont());
        }
    }

    @Test
    public void testUnchangedRowIsNotBoldInAPanelWithChanges() {
        // Building a panel with a change already draws its changed rows with the shared renderer.
        JTree tree = findTree(panel(true));
        JLabel label = render(tree, new ComponentTreePanel.ComponentNodeData("k", "Unchanged", ComponentTreePanel.ChangeType.UNCHANGED));
        assertEquals(tree.getFont(), label.getFont());
    }
}
