// SPDX-FileCopyrightText: Copyright 2025-2026 Diridium Technologies Inc.
// SPDX-License-Identifier: MPL-2.0

package com.diridium;

import java.awt.Component;
import java.awt.Container;

import javax.swing.JCheckBox;
import javax.swing.JTree;

/** Finds the parts of a ComponentTreePanel for the tests. */
final class ComponentTreePanelTestSupport {

    private ComponentTreePanelTestSupport() {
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
}
