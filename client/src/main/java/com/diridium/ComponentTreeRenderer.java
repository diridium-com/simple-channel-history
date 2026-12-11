// SPDX-FileCopyrightText: Copyright 2025-2026 Diridium Technologies Inc.
// SPDX-License-Identifier: MPL-2.0

package com.diridium;

import java.awt.Color;
import java.awt.Component;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.util.function.BooleanSupplier;

import javax.swing.Icon;
import javax.swing.JTree;
import javax.swing.tree.DefaultMutableTreeNode;
import javax.swing.tree.DefaultTreeCellRenderer;

import com.diridium.ComponentTreePanel.ChangeType;
import com.diridium.ComponentTreePanel.ComponentNodeData;
import com.diridium.ComponentTreePanel.GroupNodeData;

/**
 * Draws the rows of ComponentTreePanel's tree: a coloured dot for each change type, changed rows bold in the
 * change's colour, and labels such as " (changed)" when the panel's Show Labels box is ticked.
 */
class ComponentTreeRenderer extends DefaultTreeCellRenderer {

    private static final Color COLOR_MODIFIED = new Color(200, 130, 0);
    private static final Color COLOR_LEFT_ONLY = new Color(200, 50, 50);
    private static final Color COLOR_RIGHT_ONLY = new Color(50, 140, 50);

    private static final int ICON_SIZE = 7;
    private static final Icon ICON_MODIFIED = createCircleIcon(COLOR_MODIFIED);
    private static final Icon ICON_LEFT_ONLY = createCircleIcon(COLOR_LEFT_ONLY);
    private static final Icon ICON_RIGHT_ONLY = createCircleIcon(COLOR_RIGHT_ONLY);
    private static final Icon ICON_UNCHANGED = createCircleIcon(Color.GRAY);

    private final BooleanSupplier showLabels;

    /** @param showLabels whether rows show their change label; read for every row */
    ComponentTreeRenderer(BooleanSupplier showLabels) {
        this.showLabels = showLabels;
    }

    @Override
    public Component getTreeCellRendererComponent(JTree tree, Object value,
            boolean sel, boolean expanded, boolean leaf, int row, boolean hasFocus) {
        super.getTreeCellRendererComponent(tree, value, sel, expanded, leaf, row, hasFocus);
        // The tree reuses this renderer for every row, and super doesn't reset the font: start each row in
        // the tree's font, or an unchanged row drawn after a changed one stays bold.
        setFont(tree.getFont());

        boolean labels = showLabels.getAsBoolean();

        if (value instanceof DefaultMutableTreeNode treeNode) {
            Object userObj = treeNode.getUserObject();
            if (userObj instanceof ComponentNodeData data) {
                if (labels) {
                    setText(data.toStringWithLabel());
                }
                setIcon(iconForChangeType(data.changeType));
                Color color = colorForChangeType(data.changeType);
                if (color != null) {
                    setForeground(color);
                    setFont(getFont().deriveFont(Font.BOLD));
                }
            } else if (userObj instanceof GroupNodeData data) {
                if (labels) {
                    setText(data.toStringWithLabel());
                }
                setIcon(iconForChangeType(data.changeType));
                Color groupColor = colorForChangeType(data.changeType);
                if (groupColor != null) {
                    setForeground(groupColor);
                    setFont(getFont().deriveFont(Font.BOLD));
                }
            }
        }
        return this;
    }

    private static Color colorForChangeType(ChangeType ct) {
        return switch (ct) {
            case MODIFIED -> COLOR_MODIFIED;
            case LEFT_ONLY -> COLOR_LEFT_ONLY;
            case RIGHT_ONLY -> COLOR_RIGHT_ONLY;
            default -> null;
        };
    }

    private static Icon iconForChangeType(ChangeType ct) {
        return switch (ct) {
            case MODIFIED -> ICON_MODIFIED;
            case LEFT_ONLY -> ICON_LEFT_ONLY;
            case RIGHT_ONLY -> ICON_RIGHT_ONLY;
            default -> ICON_UNCHANGED;
        };
    }

    private static Icon createCircleIcon(Color color) {
        return new Icon() {
            @Override
            public void paintIcon(Component c, Graphics g, int x, int y) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(color);
                g2.fillOval(x, y, ICON_SIZE, ICON_SIZE);
                g2.dispose();
            }

            @Override
            public int getIconWidth() { return ICON_SIZE; }

            @Override
            public int getIconHeight() { return ICON_SIZE; }
        };
    }
}
