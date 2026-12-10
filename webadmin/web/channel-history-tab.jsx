/*
 * The "Channel History" settings tab: a Deleted Items, a Snapshots and a Prune sub-tab, each shown
 * only when the user's role allows something in it. The host names the tab's task group after its
 * label, so the label is also what the server registers permissions under.
 */

import { allows, TASKS, SETTINGS_TAB } from './schi-core.js';
import { createDeletedItemsPanel } from './deleted-items.jsx';
import { createSnapshotsPanel } from './snapshots.jsx';
import { createPrunePanel } from './prune.jsx';

export function registerChannelHistoryTab(platform) {
    const React = platform.React;
    const DeletedItems = createDeletedItemsPanel(platform);
    const Snapshots = createSnapshotsPanel(platform);
    const Prune = createPrunePanel(platform);

    function ChannelHistoryTab({ setTasks }) {
        const subTabs = [];
        if (allows(platform, TASKS.VIEW_DELETED_CHANNELS) || allows(platform, TASKS.VIEW_DELETED_CODE_TEMPLATES)) {
            subTabs.push({ id: 'deleted', label: 'Deleted Items', Panel: DeletedItems });
        }
        if (allows(platform, TASKS.SNAPSHOT_CHANNELS) || allows(platform, TASKS.SNAPSHOT_CODE_TEMPLATES)) {
            subTabs.push({ id: 'snapshots', label: 'Snapshots', Panel: Snapshots });
        }
        if (allows(platform, TASKS.PRUNE_HISTORY)) {
            subTabs.push({ id: 'prune', label: 'Prune', Panel: Prune });
        }
        const [active, setActive] = React.useState(subTabs.length ? subTabs[0].id : null);
        // True while the open sub-tab runs a snapshot, prune or purge. Switching would drop its failure list.
        const [busy, setBusy] = React.useState(false);

        if (!subTabs.length) {
            return <div className="p-4 text-text-dim">Your role has no access to the channel history settings.</div>;
        }
        const current = subTabs.find((t) => t.id === active) || subTabs[0];
        const Panel = current.Panel;

        return (
            <div style={{ display: 'flex', flexDirection: 'column', height: '100%', minHeight: 0 }}>
                <div style={{ display: 'flex', gap: 4, padding: '8px 16px 0', borderBottom: '1px solid var(--line)' }}>
                    {subTabs.map((t) => (
                        <button key={t.id} className="btn" disabled={busy} onClick={() => setActive(t.id)}
                            style={t.id === current.id ? { fontWeight: 600, borderBottom: '2px solid var(--accent, currentColor)' } : null}>
                            {t.label}
                        </button>
                    ))}
                </div>
                {/* Keyed by sub-tab so each one loads, and sets the task pane, when it is opened. */}
                <div style={{ flex: 1, minHeight: 0 }}>
                    <Panel key={current.id} setTasks={setTasks} onBusy={setBusy} />
                </div>
            </div>
        );
    }

    platform.registerSettingsPanel({ label: SETTINGS_TAB, component: ChannelHistoryTab });
}
