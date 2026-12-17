// SPDX-FileCopyrightText: Copyright 2026 Diridium Technologies Inc.
// SPDX-License-Identifier: MPL-2.0

package com.diridium;

import java.awt.event.InputEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;

import javax.swing.RowSorter;
import javax.swing.SwingUtilities;
import javax.swing.table.TableModel;

import org.jdesktop.swingx.JXTable;

/**
 * The selected items of a list that a filter narrows. A filter change keeps the keys of what the user selected,
 * hidden rows included, so the rows are selected again when they are listed again. A click, Select All or Select
 * None replaces the keys with what is selected among the listed rows, and a reload clears them. Only the rows
 * listed can be acted on.
 *
 * @param <T> the item
 * @param <K> what identifies an item across reloads
 */
final class KeptSelection<T, K> {

    private final Function<T, K> key;
    private final Set<K> kept = new HashSet<>();
    private boolean restoring;

    KeptSelection(Function<T, K> key) {
        this.key = key;
    }

    /** True while {@link #show} changes the table, so its selection events are not the user's. */
    boolean isRestoring() {
        return restoring;
    }

    /**
     * What the user selected among the listed items: it replaces the kept keys, so hidden rows are dropped. An event
     * that leaves the listed selection as it was, such as the table re-selecting the same rows after a sort,
     * changes nothing.
     */
    void remember(List<T> listed, List<T> selected) {
        Set<K> chosen = new HashSet<>();
        for (T item : selected) {
            chosen.add(key.apply(item));
        }
        Set<K> keptListed = new HashSet<>();
        for (T item : listed) {
            if (kept.contains(key.apply(item))) {
                keptListed.add(key.apply(item));
            }
        }
        if (!chosen.equals(keptListed)) {
            replace(selected);
        }
    }

    /** Keeps exactly these items' keys: Select All and Select None, whether or not the table's selection changed. */
    void replace(List<T> selected) {
        kept.clear();
        for (T item : selected) {
            kept.add(key.apply(item));
        }
    }

    /** Forgets every key, when new data is loaded. */
    void clear() {
        kept.clear();
    }

    /** The positions in the listed items of those whose keys are kept. */
    List<Integer> positionsToSelect(List<T> listed) {
        List<Integer> positions = new ArrayList<>();
        for (int i = 0; i < listed.size(); i++) {
            if (kept.contains(key.apply(listed.get(i)))) {
                positions.add(i);
            }
        }
        return positions;
    }

    /**
     * Makes a plain left click (no Ctrl, Shift or Meta) on a row of the table replace the kept keys with what is
     * selected among the listed rows, even when the click changes no row, such as a click on the only selected row.
     */
    void replaceOnPlainClick(JXTable table, Supplier<List<T>> selectedListed) {
        table.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseReleased(MouseEvent e) {
                int extended = InputEvent.CTRL_DOWN_MASK | InputEvent.SHIFT_DOWN_MASK | InputEvent.META_DOWN_MASK;
                if (table.isEnabled() && SwingUtilities.isLeftMouseButton(e) && (e.getModifiersEx() & extended) == 0
                        && table.rowAtPoint(e.getPoint()) >= 0) {
                    replace(selectedListed.get());
                }
            }
        });
    }

    /**
     * Puts the model in the table, applies the column decorations that setModel drops, brings back the sort the
     * user had, then selects the rows of the listed items whose keys are kept.
     */
    void show(JXTable table, TableModel model, List<T> listed, Consumer<JXTable> decorations) {
        restoring = true;
        try {
            List<? extends RowSorter.SortKey> sortKeys = table.getRowSorter() == null ? null
                    : new ArrayList<>(table.getRowSorter().getSortKeys());
            table.setModel(model);
            decorations.accept(table);
            if (sortKeys != null && !sortKeys.isEmpty()) {
                table.getRowSorter().setSortKeys(sortKeys);
            }
            table.clearSelection();
            for (int position : positionsToSelect(listed)) {
                int row = table.convertRowIndexToView(position);
                if (row >= 0) {
                    table.addRowSelectionInterval(row, row);
                }
            }
        } finally {
            restoring = false;
        }
    }
}
