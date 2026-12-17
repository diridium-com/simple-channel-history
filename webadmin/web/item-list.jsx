/*
 * The list of current channels and code templates shared by the Snapshots and Prune sub-tabs:
 * the loading, the Show and Filter controls, Select All / Select None, row selection and the table
 * with the date of each item's newest history row. A panel adds its own controls and actions.
 * The loading, filtering, sorting and selection (useItemList) also serve the Deleted Items sub-tab.
 */

import { formatDateTime, allows, listItem, TASKS } from './schi-core.js';
import { describeFailure, javaTrim, listLoadFailure, selectionCount, HISTORY_ROWS_TIP, REVISIONS_TIP } from './ui-text.js';
import { sortItems, selectionAfterClick } from './list-logic.js';

export const TYPE_CHANNEL = 'Channel';
export const TYPE_CODE_TEMPLATE = 'Code Template';

// Channel and code template IDs are separate spaces, so a row is its type plus its ID.
const keyOf = (item) => `${item.type}:${item.itemId}`;

export { nameResolver } from './name-resolver.js';

// The lists of the Snapshots and Prune sub-tabs: type, label, the task that allows it, the request.
const itemLists = (api) => [
    [TYPE_CHANNEL, 'Channels', TASKS.SNAPSHOT_CHANNELS, () => api.getChannelSnapshotList()],
    [TYPE_CODE_TEMPLATE, 'Code templates', TASKS.SNAPSHOT_CODE_TEMPLATES, () => api.getCodeTemplateSnapshotList()]
];

// busy: true while the panel's action runs, which freezes the selection. noPermission: the text shown
// when the role covers none of the lists, none when it can't happen. The options below default to the
// Snapshots and Prune lists: lists(api) gives [type, label, task, request] for each list, normalize
// turns a row into an item, key identifies a row, initialSort is { key, dir }, and thenBy the columns
// that order rows equal in the sorted one.
export function useItemList(platform, api, {
    busy, noPermission, lists: listsOf = itemLists, normalize = listItem, key: keyFn = keyOf,
    initialSort = { key: 'type', dir: 1 }, thenBy = ['type', 'name']
}) {
    const React = platform.React;
    const [items, setItems] = React.useState([]);
    const [loading, setLoading] = React.useState(true);
    const [errors, setErrors] = React.useState([]);
    const [typeFilter, setTypeFilter] = React.useState('All');
    const [search, setSearch] = React.useState('');
    const [selected, setSelected] = React.useState(() => new Set());
    const [sort, setSort] = React.useState(initialSort);
    // Counts the loads started, so a load that finishes after a newer one started is dropped.
    const generation = React.useRef(0);

    const load = React.useCallback(async () => {
        const mine = ++generation.current;
        setLoading(true);
        // Each list loads on its own, and only when the role allows it: a user may be allowed one and
        // refused the other, and a list the role doesn't cover isn't requested at all.
        const lists = listsOf(api).filter(([, , task]) => allows(platform, task));
        const results = await Promise.allSettled(lists.map(([, , , request]) => request()));
        if (mine !== generation.current) return;
        const merged = [];
        const failed = lists.length || !noPermission ? [] : [noPermission];
        results.forEach((result, i) => {
            const [type, label] = lists[i];
            if (result.status === 'fulfilled') merged.push(...result.value.map((x) => normalize(x, type)));
            else failed.push(listLoadFailure(label, describeFailure(result.reason)));
        });
        setItems(merged);
        setErrors(failed);
        setSelected(new Set());
        setLoading(false);
    }, []);

    const visible = React.useMemo(() => {
        let list = items;
        if (typeFilter === 'Channels') list = list.filter((i) => i.type === TYPE_CHANNEL);
        else if (typeFilter === 'Code Templates') list = list.filter((i) => i.type === TYPE_CODE_TEMPLATE);
        const q = javaTrim(search).toLowerCase();
        if (q) list = list.filter((i) => String(i.name || '').toLowerCase().includes(q));
        return sortItems(list, sort.key, sort.dir, thenBy);
    }, [items, typeFilter, search, sort]);

    const onRowClick = (item, e) => {
        if (busy) return;
        const key = keyFn(item);
        setSelected((prev) => selectionAfterClick(prev, visible.map(keyFn), key, e.metaKey || e.ctrlKey));
    };

    // Only the selected rows the filter shows are acted on and counted, and none while the list reloads: the rows
    // are hidden then, so an action would act on rows the user can't see.
    const selectedItems = React.useMemo(() => (loading ? [] : visible.filter((i) => selected.has(keyFn(i)))),
        [loading, visible, selected]);

    return {
        items, loading, errors, typeFilter, setTypeFilter, search, setSearch, selected, selectedItems, sort, visible, load, onRowClick,
        keyOf: keyFn,
        selectAll: () => setSelected(new Set(visible.map(keyFn))),
        selectNone: () => setSelected(new Set()),
        toggleSort: (key) => setSort((s) => (s.key === key ? { key, dir: -s.dir } : { key, dir: 1 }))
    };
}

// Show, Filter, Select All and Select None, then the panel's own controls (children), then the count.
export function ItemListControls({ platform, list, busy, children }) {
    const React = platform.React;
    return (
        <div style={{ display: 'flex', gap: 12, alignItems: 'center', flexWrap: 'wrap' }}>
            <label style={{ display: 'inline-flex', gap: 6, alignItems: 'center', fontSize: 12 }}>
                Show:
                <select value={list.typeFilter} disabled={busy} onChange={(e) => list.setTypeFilter(e.target.value)}>
                    <option>All</option>
                    <option>Channels</option>
                    <option>Code Templates</option>
                </select>
            </label>
            <label style={{ display: 'inline-flex', gap: 6, alignItems: 'center', fontSize: 12 }}>
                Filter:
                <input type="text" value={list.search} disabled={busy}
                    onChange={(e) => list.setSearch(e.target.value)} style={{ width: 220 }} />
            </label>
            <button className="btn" disabled={busy} onClick={list.selectAll}>Select All</button>
            <button className="btn" disabled={busy} onClick={list.selectNone}>Select None</button>
            {children}
            <div style={{ flex: 1 }} />
            <span className="text-text-faint" style={{ fontSize: 12 }}>{selectionCount(list.selectedItems.length, list.visible.length)}</span>
        </div>
    );
}

export function ItemListErrors({ platform, list }) {
    const React = platform.React;
    return list.errors.map((message) => (
        <div key={message} style={{ color: 'var(--err)', fontSize: 12 }}>{message}</div>
    ));
}

export function ItemListTable({ platform, list }) {
    const React = platform.React;
    if (list.loading) return <div className="text-text-faint">Loading…</div>;
    const sortArrow = (key) => (list.sort.key === key ? (list.sort.dir > 0 ? ' ▲' : ' ▼') : '');
    // A plain function, not a component, so the header cells are not remounted on every render.
    const th = (col, label, width, title) => (
        <th key={col} className="sortable" style={width ? { width } : null} title={title}
            onClick={() => list.toggleSort(col)}>{label}{sortArrow(col)}</th>
    );
    return (
        <div style={{ flex: 1, minHeight: 0, overflow: 'auto', border: '1px solid var(--line)', borderRadius: 6 }}>
            <table className="dt" style={{ width: '100%' }}>
                <thead>
                    <tr>
                        {th('type', 'Type', 120)}
                        {th('name', 'Name')}
                        {th('library', 'Library', 200)}
                        {th('lastHistoryDate', 'Last history row', 170)}
                        {th('historyRows', 'History rows', 110, HISTORY_ROWS_TIP)}
                        {th('revisions', 'Revisions', 100, REVISIONS_TIP)}
                    </tr>
                </thead>
                <tbody>
                    {list.visible.length === 0 ? (
                        <tr><td colSpan={6} className="text-text-faint" style={{ padding: 12 }}>No items.</td></tr>
                    ) : list.visible.map((item) => (
                        <tr key={list.keyOf(item)} className={list.selected.has(list.keyOf(item)) ? 'selected' : ''}
                            style={{ cursor: 'pointer' }} onClick={(e) => list.onRowClick(item, e)}>
                            <td>{item.type}</td>
                            <td>{item.name}</td>
                            <td>{item.library || ''}</td>
                            <td>{item.lastHistoryDate > 0 ? formatDateTime(item.lastHistoryDate) : 'None'}</td>
                            <td style={{ textAlign: 'right' }}>{item.historyRows}</td>
                            <td style={{ textAlign: 'right' }}>{item.revisions}</td>
                        </tr>
                    ))}
                </tbody>
            </table>
        </div>
    );
}
