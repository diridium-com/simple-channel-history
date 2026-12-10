/*
 * The "Snapshots" sub-tab of the Channel History settings tab. Lists the current channels and code
 * templates with the date of their newest history row, and writes a history row for the selected
 * ones: one request per type, as the server copies in the database and splits a long list itself.
 */

import { makeApi, describeFailure } from './schi-core.js';
import {
    TYPE_CHANNEL, TYPE_CODE_TEMPLATE, nameResolver, useItemList, ItemListControls, ItemListErrors, ItemListTable
} from './item-list.jsx';

export function createSnapshotsPanel(platform) {
    const React = platform.React;
    const { toast, taskButton } = platform.ui;
    const api = makeApi(platform.api);

    return function SnapshotsPanel({ setTasks, onBusy }) {
        const [includeUnchanged, setIncludeUnchanged] = React.useState(false);
        const [progress, setProgress] = React.useState(null);   // text while a snapshot runs
        const [outcome, setOutcome] = React.useState(null);     // { text, failed: [] } after a run
        const running = progress !== null;
        const runningRef = React.useRef(false);
        const list = useItemList(platform, api, { busy: running, noPermission: "You don't have permission to snapshot channels or code templates." });
        const { load, selectedItems } = list;

        // Tells the tab to keep the sub-tab buttons disabled while a snapshot runs.
        React.useEffect(() => { onBusy(running); }, [running]);

        // Once, when the sub-tab opens. A refresh during a run would drop the selection being worked on.
        React.useEffect(() => {
            load();
            setTasks('Snapshot Tasks', [taskButton('Refresh', 'refresh', () => { if (!runningRef.current) load(); })]);
        }, []);

        async function runSnapshot() {
            // Channels first, then code templates, in the order shown.
            const chosen = selectedItems;
            const jobs = [
                [TYPE_CHANNEL, 'Channels', (ids) => api.snapshotChannels(ids, includeUnchanged)],
                [TYPE_CODE_TEMPLATE, 'Code templates', (ids) => api.snapshotCodeTemplates(ids, includeUnchanged)]
            ];
            const total = chosen.length;
            if (!total) return;
            const withName = nameResolver(chosen);
            runningRef.current = true;
            setOutcome(null);
            let snapshotted = 0, unchanged = 0;
            const failed = [];
            setProgress(`Snapshotting ${total} items...`);
            for (const [type, label, send] of jobs) {
                const ids = chosen.filter((i) => i.type === type).map((i) => i.itemId);
                if (!ids.length) continue;
                try {
                    const r = await send(ids);
                    snapshotted += r.snapshotted;
                    unchanged += r.unchanged;
                    failed.push(...r.failed.map(withName));
                } catch (e) {
                    failed.push(`${label}: ${describeFailure(e)}`);
                }
            }
            const text = includeUnchanged ? `${snapshotted} snapshotted.` : `${snapshotted} snapshotted, ${unchanged} already up to date.`;
            setOutcome({ text, failed });
            runningRef.current = false;
            setProgress(null);
            if (failed.length) toast(`${text} ${failed.length} failed.`, 'error');
            else toast(text, 'success');
            load();
        }

        return (
            <div className="p-4" style={{ display: 'flex', flexDirection: 'column', gap: 10, height: '100%', minHeight: 0 }}>
                <div className="text-text-dim" style={{ fontSize: 12 }}>
                    Channels and code templates with the date of each one's newest history row. Select items and
                    click Snapshot to write a history row for each as it is now; an item unchanged since its newest
                    row is skipped unless Include unchanged items is ticked.
                </div>
                <ItemListControls platform={platform} list={list} busy={running}>
                    <label style={{ display: 'inline-flex', gap: 6, alignItems: 'center', fontSize: 12 }}>
                        <input type="checkbox" checked={includeUnchanged} disabled={running}
                            onChange={(e) => setIncludeUnchanged(e.target.checked)} />
                        Include unchanged items
                    </label>
                    <button className="btn" disabled={running || selectedItems.length === 0} onClick={runSnapshot}>Snapshot</button>
                </ItemListControls>

                <ItemListErrors platform={platform} list={list} />
                {progress !== null && <div style={{ fontSize: 12 }}>{progress}</div>}
                {outcome && (
                    <div style={{ fontSize: 12 }}>
                        <div>{outcome.text}</div>
                        {outcome.failed.length > 0 && (
                            <div style={{ color: 'var(--err)' }}>
                                Failed:
                                {outcome.failed.map((f, i) => <div key={i}>{f}</div>)}
                            </div>
                        )}
                    </div>
                )}

                <ItemListTable platform={platform} list={list} />
            </div>
        );
    };
}
