// SPDX-FileCopyrightText: Copyright 2026 Diridium Technologies Inc.
// SPDX-License-Identifier: MPL-2.0

package com.diridium;

import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.text.DecimalFormatSymbols;
import java.text.ParseException;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Date;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

import javax.swing.Box;
import javax.swing.ButtonGroup;
import javax.swing.JButton;
import javax.swing.JFormattedTextField;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JRadioButton;
import javax.swing.JSpinner;
import javax.swing.SpinnerNumberModel;
import javax.swing.SwingWorker;
import javax.swing.text.DefaultFormatter;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.mirth.connect.client.ui.PlatformUI;
import com.mirth.connect.client.ui.components.MirthDatePicker;

/**
 * The Channel History settings tab's Prune sub-tab: the same list as Snapshots, a rule (keep the newest N
 * revisions, or delete revisions older than a date) and a Prune button. A prune is first previewed: the server
 * counts the rows the rule removes, the user confirms the count, and only then are the rows deleted.
 */
public class PrunePanel extends JPanel {

    private static final Logger log = LoggerFactory.getLogger(PrunePanel.class);

    private final HistoryItemListPanel list;
    private final Runnable reloadLists;
    private JRadioButton radioKeep;
    private JRadioButton radioOlder;
    private JSpinner keepSpinner;
    private MirthDatePicker datePicker;
    // The default the date picker was last given, so a refresh can tell it from a date the user picked.
    private Date shownDefault;
    private JButton btnPrune;

    /**
     * @param reloadLists asks the settings tab to reload the lists of both the Snapshots and the Prune sub-tab
     * @param busy        told true when a preview or a prune request starts and false when it ends
     */
    public PrunePanel(Runnable reloadLists, Consumer<Boolean> busy) {
        this.reloadLists = reloadLists;
        setLayout(new BorderLayout());
        list = new HistoryItemListPanel(UiText.PRUNE_DESCRIPTION, this::updateButtonStates, busy);

        radioKeep = new JRadioButton("Keep the newest", true);
        radioOlder = new JRadioButton("Delete revisions older than");
        ButtonGroup group = new ButtonGroup();
        group.add(radioKeep);
        group.add(radioOlder);
        radioKeep.addActionListener(e -> updateButtonStates());
        radioOlder.addActionListener(e -> updateButtonStates());

        keepSpinner = createKeepSpinner();
        datePicker = new MirthDatePicker();
        // Typed text stays when it is not valid, so Prune can say so; the default reverts it on focus loss.
        datePicker.getEditor().setFocusLostBehavior(JFormattedTextField.COMMIT);
        resetDefaultDate();

        btnPrune = new JButton("Prune");
        btnPrune.setToolTipText("Delete the history rows the rule selects for each selected item.");
        btnPrune.setEnabled(false);
        btnPrune.addActionListener(e -> prune());

        // Both rules and the button on one row under the toolbar, as in the web: Prune acts on the chosen rule.
        JPanel rules = new JPanel(new FlowLayout(FlowLayout.LEFT));
        rules.add(radioKeep);
        rules.add(keepSpinner);
        rules.add(new JLabel("revisions"));
        rules.add(Box.createHorizontalStrut(12));
        rules.add(radioOlder);
        rules.add(datePicker);
        rules.add(Box.createHorizontalStrut(12));
        rules.add(btnPrune);

        list.setRowUnderToolbar(rules);
        add(list, BorderLayout.CENTER);
        updateButtonStates();
    }

    /**
     * The spinner for "Keep the newest N revisions": plain digits, always 0 to 9 whatever the default locale is, and
     * text that is not a valid value stays in the field, because the default editor puts the last valid value back
     * when the field loses focus.
     */
    static JSpinner createKeepSpinner() {
        JSpinner spinner = new JSpinner(new SpinnerNumberModel(PrunePlan.DEFAULT_KEEP, 1, Integer.MAX_VALUE, 1));
        JSpinner.NumberEditor editor = new JSpinner.NumberEditor(spinner, "#");
        // The pattern writes the default locale's digits; Prune reads the text as 0 to 9 only.
        editor.getFormat().setDecimalFormatSymbols(DecimalFormatSymbols.getInstance(Locale.ROOT));
        spinner.setEditor(editor);
        JFormattedTextField field = editor.getTextField();
        field.setValue(spinner.getValue());
        // Sized for a few digits; by default the field is as wide as the model's maximum.
        field.setColumns(4);
        field.setFocusLostBehavior(JFormattedTextField.COMMIT);
        // The editor refuses typed text outside 1 to the maximum; Prune reports it instead.
        ((DefaultFormatter) field.getFormatter()).setAllowsInvalid(true);
        return spinner;
    }

    /** Shows freshly loaded channels and code templates. */
    void setData(HistoryItemLoader.Loaded loaded) {
        list.setData(loaded);
    }

    /**
     * Moves the "older than" date to its default counted from today, as the web does when the sub-tab opens, unless
     * the user picked a date: a Refresh keeps that.
     */
    void resetDefaultDate() {
        if (shownDefault == null || shownDefault.equals(datePicker.getDate())) {
            shownDefault = toDate(PrunePlan.defaultDate(LocalDate.now()));
            datePicker.setDate(shownDefault);
        }
    }

    private static Date toDate(LocalDate date) {
        return Date.from(date.atStartOfDay(ZoneId.systemDefault()).toInstant());
    }

    private void updateButtonStates() {
        // The list may call this before the constructor has built the controls below it.
        if (btnPrune == null) {
            return;
        }
        boolean idle = !list.isRunning();
        radioKeep.setEnabled(idle);
        radioOlder.setEnabled(idle);
        keepSpinner.setEnabled(idle && radioKeep.isSelected());
        datePicker.setEnabled(idle && radioOlder.isSelected());
        btnPrune.setEnabled(idle && list.getSelectedCount() > 0);
    }

    /** The rule as chosen now, read from the text in the field; throws with the message when it is not usable. */
    private PrunePlan.Rule readRule() {
        if (radioKeep.isSelected()) {
            int keep = UiText.keepValue(((JSpinner.DefaultEditor) keepSpinner.getEditor()).getTextField().getText());
            keepSpinner.setValue(keep);
            return PrunePlan.keepRevisions(keep);
        }
        try {
            datePicker.commitEdit();
        } catch (ParseException e) {
            throw new IllegalArgumentException(PrunePlan.PICK_DATE, e);
        }
        Date date = datePicker.getDate();
        return PrunePlan.olderThan(date == null ? null
                : date.toInstant().atZone(ZoneId.systemDefault()).toLocalDate(), ZoneId.systemDefault());
    }

    /**
     * One request: a preview or a prune of one type. The server names a failed item by its ID, which is named from
     * the selected items of that type. A request that fails as a whole adds one failure line.
     */
    private static PruneResult send(ChannelHistoryServletInterface svc, boolean channels, boolean preview,
            List<String> ids, PrunePlan.Rule rule, List<HistoryItemInfo> selected) {
        PruneResult result = new PruneResult();
        if (ids.isEmpty()) {
            return result;
        }
        LinkedHashSet<String> set = new LinkedHashSet<>(ids);
        try {
            PruneResult response;
            if (channels) {
                response = preview ? svc.pruneChannelsPreview(set, rule.rule(), rule.keep(), rule.before())
                        : svc.pruneChannels(set, rule.rule(), rule.keep(), rule.before());
            } else {
                response = preview ? svc.pruneCodeTemplatesPreview(set, rule.rule(), rule.keep(), rule.before())
                        : svc.pruneCodeTemplates(set, rule.rule(), rule.keep(), rule.before());
            }
            response.setFailed(ItemLists.failuresNamed(response.getFailed(), selected,
                    channels ? DeletedItemInfo.TYPE_CHANNEL : DeletedItemInfo.TYPE_CODE_TEMPLATE));
            result.add(response);
        } catch (Exception e) {
            log.error("Prune request failed", e);
            result.getFailed().add(UiText.requestFailure(channels ? "Channels" : "Code templates",
                    UiText.describe(e)));
        }
        return result;
    }

    private void prune() {
        ChannelHistoryServletInterface svc = list.getServlet();
        if (svc == null) {
            return;
        }
        PrunePlan.Rule rule;
        try {
            rule = readRule();
        } catch (IllegalArgumentException e) {
            PlatformUI.MIRTH_FRAME.alertWarning(this, e.getMessage());
            return;
        }
        List<HistoryItemInfo> selected = list.getSelectedItems();
        List<String> channelIds = ItemLists.idsOfType(selected, DeletedItemInfo.TYPE_CHANNEL);
        List<String> codeTemplateIds = ItemLists.idsOfType(selected, DeletedItemInfo.TYPE_CODE_TEMPLATE);
        PrunePlan.Rule chosen = rule;
        list.setRunning(true, UiText.progress("Checking", channelIds.size() + codeTemplateIds.size()));

        // One request per type, first a preview that only counts.
        new SwingWorker<PruneResult[], Void>() {
            @Override
            protected PruneResult[] doInBackground() {
                return new PruneResult[] {
                        send(svc, true, true, channelIds, chosen, selected),
                        send(svc, false, true, codeTemplateIds, chosen, selected) };
            }

            @Override
            protected void done() {
                list.setRunning(false, null);
                try {
                    PruneResult[] preview = get();
                    PruneResult total = new PruneResult();
                    total.add(preview[0]);
                    total.add(preview[1]);
                    if (!total.getFailed().isEmpty()) {
                        ResultDialog.show(PrunePanel.this, PrunePlan.PREVIEW_FAILED, total.getFailed());
                    } else if (total.getRows() == 0) {
                        PlatformUI.MIRTH_FRAME.alertInformation(PrunePanel.this, PrunePlan.NOTHING_TO_PRUNE);
                    } else if (JOptionPane.showConfirmDialog(PrunePanel.this,
                            PrunePlan.confirmation(preview[0], preview[1]), "Confirm Prune",
                            JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE) == JOptionPane.YES_OPTION) {
                        runPrune(svc, PrunePlan.idsToPrune(channelIds, preview[0]),
                                PrunePlan.idsToPrune(codeTemplateIds, preview[1]), chosen, selected);
                    }
                } catch (Exception e) {
                    PlatformUI.MIRTH_FRAME.alertThrowable(PlatformUI.MIRTH_FRAME, e);
                }
            }
        }.execute();
    }

    /** The prune after the user confirmed, of the types whose preview counted rows (the others come in empty). */
    private void runPrune(ChannelHistoryServletInterface svc, List<String> channelIds, List<String> codeTemplateIds,
            PrunePlan.Rule rule, List<HistoryItemInfo> selected) {
        list.setRunning(true, UiText.progress("Pruning", channelIds.size() + codeTemplateIds.size()));
        new SwingWorker<PruneResult, Void>() {
            @Override
            protected PruneResult doInBackground() {
                PruneResult total = new PruneResult();
                total.add(send(svc, true, false, channelIds, rule, selected));
                total.add(send(svc, false, false, codeTemplateIds, rule, selected));
                return total;
            }

            @Override
            protected void done() {
                list.setRunning(false, null);
                try {
                    PruneResult total = get();
                    ResultDialog.show(PrunePanel.this, PrunePlan.result(total), total.getFailed());
                } catch (Exception e) {
                    PlatformUI.MIRTH_FRAME.alertThrowable(PlatformUI.MIRTH_FRAME, e);
                }
                reloadLists.run();
            }
        }.execute();
    }
}
