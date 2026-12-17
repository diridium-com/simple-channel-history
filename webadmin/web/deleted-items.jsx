/*
 * The "Deleted Items" sub-tab of the Channel History settings tab: the web port of
 * the Swing Deleted Items panel. Lists the final XML snapshots captured when a
 * channel or code template was deleted, with a Show filter (All / Channels /
 * Code Templates), a live name search, and per-selection actions: View XML,
 * Show Diff (two same-type items), Download XML, and Purge (one or several rows).
 */

import { makeApi, formatDateTime, TASKS } from './schi-core.js';
import {
    DELETED_ITEMS_DESCRIPTION, describeFailure, failureToast, purgedText, purgeManyRefused, purgeConfirmOne, purgeConfirmMany, purgeAlreadyGone,
    REFUSED_VIEW_SNAPSHOT, REFUSED_VIEW_SNAPSHOTS, REFUSED_DOWNLOAD_SNAPSHOT, REFUSED_PURGE_SNAPSHOT
} from './ui-text.js';
import { openView, openDiff } from './diff-window.js';
import { TYPE_CHANNEL, TYPE_CODE_TEMPLATE, useItemList } from './item-list.jsx';

export function createDeletedItemsPanel(platform) {
    const React = platform.React;
    const { toast, confirmDialog, saveFile, taskButton } = platform.ui;
    const api = makeApi(platform.api);

    const contentOf = (item) => item.type === TYPE_CHANNEL
        ? api.getDeletedChannelContent(item.id)
        : api.getDeletedCodeTemplateContent(item.id);

    // Channel and code template snapshots are numbered separately, both from 1, so a row is its type plus its number.
    const keyOf = (item) => `${item.type}:${item.id}`;

    return function DeletedItemsPanel({ setTasks, onBusy }) {
        const [purging, setPurging] = React.useState(false);
        const purgingRef = React.useRef(false);
        const list = useItemList(platform, api, {
            busy: purging,
            lists: (a) => [
                [TYPE_CHANNEL, 'Deleted channels', TASKS.VIEW_DELETED_CHANNELS, () => a.getDeletedChannels()],
                [TYPE_CODE_TEMPLATE, 'Deleted code templates', TASKS.VIEW_DELETED_CODE_TEMPLATES, () => a.getDeletedCodeTemplates()]
            ],
            normalize: (x, type) => ({ ...x, type }),
            key: keyOf,
            initialSort: { key: 'dateDeleted', dir: -1 },
            thenBy: []
        });
        const { load, visible, selected, selectedItems, sort, loading, errors, typeFilter, setTypeFilter, search, setSearch, onRowClick, toggleSort } = list;

        // Tells the tab to keep the sub-tab buttons disabled while a purge runs.
        React.useEffect(() => { onBusy(purging); }, [purging]);

        // Once, when the tab opens. load never changes, and depending on setTasks would reload the tab
        // whenever the host passed a new function. A refresh during a purge would drop the selection being worked on.
        React.useEffect(() => {
            load();
            setTasks('Deleted Items Tasks', [taskButton('Refresh', 'refresh', () => { if (!purgingRef.current) load(); })]);
        }, []);

        const one = selectedItems.length === 1 ? selectedItems[0] : null;
        const two = selectedItems.length === 2 ? selectedItems : null;
        const sameTypePair = two && two[0].type === two[1].type ? two : null;

        async function viewXml(item) {
            try {
                const xml = await contentOf(item);
                openView(platform, { title: `Deleted ${item.type} - ${item.name}`, xml, decompose: item.type === TYPE_CHANNEL });
            } catch (e) { toast(failureToast(e, REFUSED_VIEW_SNAPSHOT, 'Failed to load snapshot.'), 'error'); }
        }

        async function showDiff() {
            if (!sameTypePair) return;
            const [older, newer] = sameTypePair[0].dateDeleted <= sameTypePair[1].dateDeleted
                ? [sameTypePair[0], sameTypePair[1]] : [sameTypePair[1], sameTypePair[0]];
            try {
                const [oldXml, newXml] = await Promise.all([contentOf(older), contentOf(newer)]);
                openDiff(platform, {
                    title: `Deleted ${newer.type} Diff - ${newer.name}`,
                    oldLabel: `Old - ${older.name} (deleted ${formatDateTime(older.dateDeleted)})`,
                    newLabel: `New - ${newer.name} (deleted ${formatDateTime(newer.dateDeleted)})`,
                    oldXml, newXml,
                    decompose: older.type === TYPE_CHANNEL
                });
            } catch (e) { toast(failureToast(e, REFUSED_VIEW_SNAPSHOTS, 'Failed to load snapshots.'), 'error'); }
        }

        function downloadXml(item) {
            // The picker must open inside the click gesture; saveFile fetches after.
            saveFile(`${item.name}.xml`, 'application/xml', () => contentOf(item))
                .then(() => toast(`Saved ${item.name}.xml`, 'success'))
                .catch((e) => toast(failureToast(e, REFUSED_DOWNLOAD_SNAPSHOT, 'Download failed.'), 'error'));
        }

        async function purgeMany(chosen) {
            const ok = await confirmDialog('Confirm Purge', purgeConfirmMany(chosen.length), { danger: true, okLabel: 'Purge' });
            if (!ok) return;
            purgingRef.current = true;
            setPurging(true);
            try {
                // One request per type, with the snapshot row IDs.
                const jobs = [
                    [TYPE_CHANNEL, (ids) => api.purgeDeletedChannels(ids)],
                    [TYPE_CODE_TEMPLATE, (ids) => api.purgeDeletedCodeTemplates(ids)]
                ];
                const outcomes = [];
                for (const [type, send] of jobs) {
                    const ids = chosen.filter((i) => i.type === type).map((i) => i.id);
                    if (!ids.length) continue;
                    const outcome = {
                        label: type === TYPE_CHANNEL ? 'Channels' : 'Code templates', kind: type === TYPE_CHANNEL ? 'channel' : 'code template',
                        requested: ids.length, purged: 0, failure: null
                    };
                    try {
                        outcome.purged = Number(await send(ids)) || 0;
                    } catch (e) { outcome.failure = describeFailure(e); }
                    outcomes.push(outcome);
                }
                const purged = outcomes.reduce((n, o) => n + o.purged, 0);
                if (outcomes.some((o) => o.failure)) toast(purgeManyRefused(outcomes), 'error');
                else toast(purgedText(purged, chosen.length), purged < chosen.length ? 'info' : 'success');
            } finally {
                purgingRef.current = false;
                setPurging(false);
            }
            load();
        }

        async function purge(item) {
            const ok = await confirmDialog('Confirm Purge', purgeConfirmOne(item.name), { danger: true, okLabel: 'Purge' });
            if (!ok) return;
            purgingRef.current = true;
            setPurging(true);
            try {
                const res = item.type === TYPE_CHANNEL
                    ? await api.purgeDeletedChannel(item.id)
                    : await api.purgeDeletedCodeTemplate(item.id);
                // false: there was nothing to purge, so the snapshot was already gone.
                if (res === false || res === 'false') toast(purgeAlreadyGone(item.name), 'info');
                else toast(`Purged the snapshot for "${item.name}".`, 'success');
                load();
            } catch (e) {
                toast(failureToast(e, REFUSED_PURGE_SNAPSHOT, 'Purge failed.'), 'error');
            } finally {
                purgingRef.current = false;
                setPurging(false);
            }
        }

        const sortArrow = (key) => (sort.key === key ? (sort.dir > 0 ? ' ▲' : ' ▼') : '');
        // A plain function, not a component: a component defined here would be a new type on every
        // render, so React would remount the header cells each time.
        const th = (col, label, width) => (
            <th key={col} className="sortable" style={width ? { width } : null} onClick={() => toggleSort(col)}>{label}{sortArrow(col)}</th>
        );

        return (
            <div className="p-4" style={{ display: 'flex', flexDirection: 'column', gap: 10, height: '100%', minHeight: 0 }}>
                <div className="text-text-dim" style={{ fontSize: 12 }}>{DELETED_ITEMS_DESCRIPTION}</div>
                <div style={{ display: 'flex', gap: 12, alignItems: 'center' }}>
                    <label style={{ display: 'inline-flex', gap: 6, alignItems: 'center', fontSize: 12 }}>
                        Show:
                        <select value={typeFilter} onChange={(e) => setTypeFilter(e.target.value)}>
                            <option>All</option>
                            <option>Channels</option>
                            <option>Code Templates</option>
                        </select>
                    </label>
                    <label style={{ display: 'inline-flex', gap: 6, alignItems: 'center', fontSize: 12 }}>
                        Filter:
                        <input type="text" value={search}
                            onChange={(e) => setSearch(e.target.value)} style={{ width: 220 }} />
                    </label>
                    <div style={{ flex: 1 }} />
                    <span className="text-text-faint" style={{ fontSize: 12 }}>{visible.length} item(s)</span>
                </div>

                {errors.map((message) => (
                    <div key={message} style={{ color: 'var(--err)', fontSize: 12 }}>{message}</div>
                ))}

                {loading ? (
                    <div className="text-text-faint">Loading…</div>
                ) : (
                    <div style={{ flex: 1, minHeight: 0, overflow: 'auto', border: '1px solid var(--line)', borderRadius: 6 }}>
                        <table className="dt" style={{ width: '100%' }}>
                            <thead>
                                <tr>
                                    {th('type', 'Type', 120)}
                                    {th('name', 'Name')}
                                    {th('itemId', 'Item ID', 240)}
                                    {th('deletedBy', 'Deleted By', 130)}
                                    {th('dateDeleted', 'Date Deleted', 170)}
                                </tr>
                            </thead>
                            <tbody>
                                {visible.length === 0 ? (
                                    <tr><td colSpan={5} className="text-text-faint" style={{ padding: 12 }}>No deleted items.</td></tr>
                                ) : visible.map((item) => (
                                    <tr key={keyOf(item)} className={selected.has(keyOf(item)) ? 'selected' : ''}
                                        style={{ cursor: 'pointer' }}
                                        onClick={(e) => onRowClick(item, e)}
                                        onDoubleClick={() => { if (!purgingRef.current) viewXml(item); }}>
                                        <td>{item.type}</td>
                                        <td>{item.name}</td>
                                        <td className="mono" style={{ fontSize: 11 }}>{item.itemId}</td>
                                        <td>{item.deletedBy || ''}</td>
                                        <td>{formatDateTime(item.dateDeleted)}</td>
                                    </tr>
                                ))}
                            </tbody>
                        </table>
                    </div>
                )}

                <div style={{ display: 'flex', gap: 8, justifyContent: 'flex-end' }}>
                    <button className="btn" disabled={purging || !one} onClick={() => one && viewXml(one)}>View XML</button>
                    <button className="btn" disabled={purging || !sameTypePair} onClick={() => showDiff()}>Show Diff</button>
                    <button className="btn" disabled={purging || !one} onClick={() => one && downloadXml(one)}>Download XML</button>
                    <button className="btn btn-danger" disabled={purging || selectedItems.length === 0}
                        onClick={() => (one ? purge(one) : purgeMany(selectedItems))}>Purge</button>
                </div>
            </div>
        );
    };
}
