// SPDX-FileCopyrightText: Copyright 2025-2026 Diridium Technologies Inc.
// SPDX-License-Identifier: MPL-2.0

package com.diridium;

import com.mirth.connect.client.ui.AbstractSettingsPanel;
import com.mirth.connect.plugins.SettingsPanelPlugin;

/**
 * Settings panel plugin that adds the "Channel History" tab, with its Deleted Items, Snapshots and Prune sub-tabs,
 * to the Administrator Settings area.
 */
public class ChannelHistorySettingsPanelPlugin extends SettingsPanelPlugin {

    public ChannelHistorySettingsPanelPlugin(String name) {
        super(ChannelHistoryServletInterface.PLUGIN_NAME);
    }

    @Override
    public String getPluginPointName() {
        return ChannelHistoryTasks.SETTINGS_TAB;
    }

    @Override
    public AbstractSettingsPanel getSettingsPanel() {
        // The tab name is also its task group's name, which ChannelHistoryTasks registers with a permission.
        return new ChannelHistorySettingsPanel(ChannelHistoryTasks.SETTINGS_TAB);
    }

    @Override
    public void start() {
    }

    @Override
    public void stop() {
    }

    @Override
    public void reset() {
    }
}
