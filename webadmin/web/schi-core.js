/*
 * Framework-agnostic core for the Simple Channel History web UI: the REST client
 * bindings, time formatting, and the channel-XML decomposition + change detection
 * ported 1:1 from the Swing client's ChannelXmlDecomposer / ComponentTreePanel.
 *
 * No DOM/React here — just data. The diff/history/deleted-items UI modules build
 * on top of this. The engine plugin serves raw Channel/CodeTemplate XML per
 * revision (diff/decompose is entirely client-side, exactly as in Swing).
 */

const EXT = '/extensions/simple-channel-history';

/* ---- REST client (the plugin servlet's endpoints) -------------------------------- */

export function makeApi(api) {
    // Prune and purge results go through the host's normal parsing, which unwraps the engine's
    // {"int":2} and {"boolean":false} to plain values. Raw text would be the JSON itself.
    // Lists come back XStream-wrapped; asList unwraps { list: { <FQCN>: [...] } }. The engine always
    // uses the full class name.
    const list = (v) => api.asList(v, 'com.diridium.RevisionInfo');
    const dlist = (v) => api.asList(v, 'com.diridium.DeletedItemInfo');
    const ilist = (v) => api.asList(v, 'com.diridium.HistoryItemInfo');
    // Sends the IDs as XML, <set><string>ID</string>...</set>: post() sends a string body as is, with
    // the contentType given (its default is application/json). No time limit, as the web client's own
    // deploy has none: a snapshot of a large engine runs until the engine finishes it.
    const snapshot = async (path, ids, includeUnchanged) => normalizeSnapshotResult(await api.post(`${EXT}/${path}`,
        idSetXml(ids), { params: { includeUnchanged: includeUnchanged ? 'true' : 'false' }, contentType: 'application/xml', timeoutMs: null }));
    // A prune sends the rule as query parameters, and 'keep' or 'before' only for the rule that uses it.
    const prune = async (path, ids, rule) => normalizePruneResult(await api.post(`${EXT}/${path}`, idSetXml(ids),
        { params: pruneParams(rule), contentType: 'application/xml', timeoutMs: null }));
    return {
        // Channels
        getHistory: async (channelId) => list(await api.get(`${EXT}/history`, { channelId })),
        getContent: (channelId, revision) => api.getXml(`${EXT}/content`, { channelId, revision }),
        revertChannel: (channelId, revision) => api.post(`${EXT}/revertChannel`, null, { params: { channelId, revision } }),
        pruneChannelHistory: (channelId, revision) => api.post(`${EXT}/pruneChannelHistory`, null, { params: { channelId, revision } }),
        // Code templates
        getCodeTemplateHistory: async (codeTemplateId) => list(await api.get(`${EXT}/codeTemplateHistory`, { codeTemplateId })),
        getCodeTemplateContent: (codeTemplateId, revision) => api.getXml(`${EXT}/codeTemplateContent`, { codeTemplateId, revision }),
        revertCodeTemplate: (codeTemplateId, revision) => api.post(`${EXT}/revertCodeTemplate`, null, { params: { codeTemplateId, revision } }),
        pruneCodeTemplateHistory: (codeTemplateId, revision) => api.post(`${EXT}/pruneCodeTemplateHistory`, null, { params: { codeTemplateId, revision } }),
        // Deleted channels
        getDeletedChannels: async () => dlist(await api.get(`${EXT}/deletedChannels`)),
        getDeletedChannelContent: (id) => api.getXml(`${EXT}/deletedChannelContent`, { id }),
        purgeDeletedChannel: (id) => api.post(`${EXT}/purgeDeletedChannel`, null, { params: { id } }),
        // Deleted code templates
        getDeletedCodeTemplates: async () => dlist(await api.get(`${EXT}/deletedCodeTemplates`)),
        getDeletedCodeTemplateContent: (id) => api.getXml(`${EXT}/deletedCodeTemplateContent`, { id }),
        purgeDeletedCodeTemplate: (id) => api.post(`${EXT}/purgeDeletedCodeTemplate`, null, { params: { id } }),
        // Snapshots
        getChannelSnapshotList: async () => ilist(await api.get(`${EXT}/channelSnapshotList`)),
        getCodeTemplateSnapshotList: async () => ilist(await api.get(`${EXT}/codeTemplateSnapshotList`)),
        snapshotChannels: (ids, includeUnchanged) => snapshot('snapshotChannels', ids, includeUnchanged),
        snapshotCodeTemplates: (ids, includeUnchanged) => snapshot('snapshotCodeTemplates', ids, includeUnchanged),
        // Prune: rule is 'keepRevisions' (with keep) or 'olderThan' (with before, in milliseconds since 1970).
        pruneChannelsPreview: (ids, rule) => prune('pruneChannelsPreview', ids, rule),
        pruneChannels: (ids, rule) => prune('pruneChannels', ids, rule),
        pruneCodeTemplatesPreview: (ids, rule) => prune('pruneCodeTemplatesPreview', ids, rule),
        pruneCodeTemplates: (ids, rule) => prune('pruneCodeTemplates', ids, rule),
        // Purging several deleted items: the snapshot row IDs, answered with the number purged.
        purgeDeletedChannels: (ids) => api.post(`${EXT}/purgeDeletedChannels`, idSetXml(ids, 'long'), { contentType: 'application/xml' }),
        purgeDeletedCodeTemplates: (ids) => api.post(`${EXT}/purgeDeletedCodeTemplates`, idSetXml(ids, 'long'), { contentType: 'application/xml' })
    };
}

function xmlEscape(s) {
    return String(s).replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;').replace(/"/g, '&quot;').replace(/'/g, '&apos;');
}

// The element is <string> for channel and code template IDs, <long> for deleted-item row IDs.
export function idSetXml(ids, element = 'string') {
    return `<set>${[...ids].map((id) => `<${element}>${xmlEscape(id)}</${element}>`).join('')}</set>`;
}

// rule is { kind: 'keepRevisions', keep: 10 } or { kind: 'olderThan', before: <ms since 1970> }.
export function pruneParams(rule) {
    return rule.kind === 'keepRevisions' ? { rule: 'keepRevisions', keep: String(rule.keep) }
        : { rule: 'olderThan', before: String(rule.before) };
}

// Same shapes as normalizeSnapshotResult handles. Returns { rows, items, failed: [] }.
export function normalizePruneResult(raw) {
    let r = raw;
    if (r && typeof r === 'object' && r['com.diridium.PruneResult']) r = r['com.diridium.PruneResult'];
    r = r || {};
    let failed = r.failed;
    if (failed && typeof failed === 'object' && !Array.isArray(failed)) failed = failed.string;
    if (failed == null || failed === '') failed = [];
    else if (!Array.isArray(failed)) failed = [failed];
    return { rows: Number(r.rows) || 0, items: Number(r.items) || 0, failed: failed.map(String) };
}

// A request that failed as a whole, as one short reason: a refused permission (HTTP 403) in words,
// anything else as its message.
export function describeFailure(e) {
    if (e && e.status === 403) return 'You are not authorized.';
    return (e && e.message) || 'unknown error';
}

// The text with a full stop at the end if it has no closing punctuation, so joined parts read as sentences.
export function asSentence(text) {
    return /[.!?]$/.test(text) ? text : `${text}.`;
}

// The toast after purging several deleted items: purged of requested.
export function purgedText(purged, requested) {
    return purged < requested
        ? `${purged} of ${requested} snapshots purged. The others were already purged.`
        : `Purged ${purged} snapshots.`;
}

// One row of the Snapshots and Prune lists, from the engine's JSON, where numbers arrive as text: the date and the two
// history counts become numbers, so they sort as numbers.
export function listItem(raw, type) {
    return {
        ...raw, type,
        lastHistoryDate: Number(raw.lastHistoryDate) || 0,
        historyRows: Number(raw.historyRows) || 0,
        revisions: Number(raw.revisions) || 0
    };
}

// The header tooltips of the two counts, as in the Swing Administrator.
export const HISTORY_ROWS_TIP = "How many rows this item's history has, snapshots included. A prune lowers this count.";
export const REVISIONS_TIP = "How many different revision numbers this item's history has. \"Keep the newest N revisions\" "
    + 'counts these. A snapshot of an unchanged item adds a row and leaves this count the same.';

// The progress line while a request runs: "Snapshotting 1 item...", "Pruning 12 items...".
export function progressText(verb, items) {
    return `${verb} ${items} ${items === 1 ? 'item' : 'items'}...`;
}

// The engine's JSON for a SnapshotResult may arrive wrapped in its class name, and its failed list as
// an array, a bare string (one element), or { string: [...] | "..." }. Returns { snapshotted, unchanged, failed: [] }.
export function normalizeSnapshotResult(raw) {
    let r = raw;
    if (r && typeof r === 'object' && r['com.diridium.SnapshotResult']) r = r['com.diridium.SnapshotResult'];
    r = r || {};
    let failed = r.failed;
    if (failed && typeof failed === 'object' && !Array.isArray(failed)) failed = failed.string;
    if (failed == null || failed === '') failed = [];
    else if (!Array.isArray(failed)) failed = [failed];
    return { snapshotted: Number(r.snapshotted) || 0, unchanged: Number(r.unchanged) || 0, failed: failed.map(String) };
}

/* ---- what the user's role allows (ChannelHistoryTasks, 1:1) ---------------- */

// The plugin's task names, which the server registers with the engine permissions they need. With
// Role-Based Access Control the host's checkTask resolves them, so the UI hides actions the server
// would refuse. Without it every task is allowed. The server checks the permissions either way.
export const TASK_GROUP = 'Simple Channel History';
export const TASKS = {
    REVERT_CHANNEL: 'doRevertChannel',
    PRUNE_CHANNEL_HISTORY: 'doPruneChannelHistory',
    VIEW_DELETED_CHANNELS: 'doViewDeletedChannels',
    REVERT_CODE_TEMPLATE: 'doRevertCodeTemplate',
    PRUNE_CODE_TEMPLATE_HISTORY: 'doPruneCodeTemplateHistory',
    VIEW_DELETED_CODE_TEMPLATES: 'doViewDeletedCodeTemplates',
    SNAPSHOT_CHANNELS: 'doSnapshotChannels',
    SNAPSHOT_CODE_TEMPLATES: 'doSnapshotCodeTemplates',
    PRUNE_HISTORY: 'doPruneHistory'
};
// The settings tab, holding the Deleted Items, Snapshots and Prune sub-tabs. The host names its task group
// after it, settings_<tab>.
export const SETTINGS_TAB = 'Channel History';

export function allows(platform, task) {
    if (typeof platform.checkTask !== 'function') return true;
    return platform.checkTask(TASK_GROUP, task) !== false;
}

/* ---- time formatting (RevisionInfoTableModel.formatTime, 1:1) -------------- */

function pad(n) { return String(n).padStart(2, '0'); }

export function formatDateTime(ms) {
    const d = new Date(Number(ms) || 0);
    return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())} `
        + `${pad(d.getHours())}:${pad(d.getMinutes())}:${pad(d.getSeconds())}`;
}

export function formatRevisionTime(ms) {
    const t = Number(ms) || 0;
    const elapsed = Date.now() - t;
    if (elapsed < 0) return formatDateTime(t);
    const seconds = Math.floor(elapsed / 1000);
    const minutes = Math.floor(seconds / 60);
    if (minutes >= 60) return formatDateTime(t);
    if (minutes > 0) return `${minutes} ${minutes === 1 ? 'minute' : 'minutes'} ago`;
    return `${seconds} ${seconds === 1 ? 'second' : 'seconds'} ago`;
}

/* ---- change types + colors (ComponentTreePanel) ---------------------------- */

export const CHANGE = { UNCHANGED: 'UNCHANGED', MODIFIED: 'MODIFIED', LEFT_ONLY: 'LEFT_ONLY', RIGHT_ONLY: 'RIGHT_ONLY' };

// Same RGB the Swing tree uses for the 7px change dots / bold labels.
export const CHANGE_COLOR = {
    MODIFIED: 'rgb(200,130,0)',
    LEFT_ONLY: 'rgb(200,50,50)',
    RIGHT_ONLY: 'rgb(50,140,50)',
    UNCHANGED: 'gray'
};
export const CHANGE_LABEL = { LEFT_ONLY: ' (removed)', RIGHT_ONLY: ' (added)', MODIFIED: ' (changed)', UNCHANGED: '' };

/* ---- channel XML decomposition (ChannelXmlDecomposer, 1:1) ----------------- */

function directChildren(el, name) {
    const out = [];
    for (const n of el.childNodes) if (n.nodeType === 1 && (name == null || n.tagName === name)) out.push(n);
    return out;
}
function directChild(el, name) { return directChildren(el, name)[0] || null; }
function directChildText(el, name) { const c = directChild(el, name); return c ? c.textContent : null; }

function stepTypeName(tag) {
    const i = tag.lastIndexOf('.');
    return (i >= 0 && i < tag.length - 1) ? tag.substring(i + 1) : tag;
}

function escText(s) { return String(s).replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;'); }
function escAttr(s) { return escText(s).replace(/"/g, '&quot;'); }

// Pretty-print a DOM element with 2-space indentation. Both diff sides go through
// this same serializer, so equal sub-trees produce equal strings (which is all the
// change detection needs); it need not be byte-identical to the engine's output.
function prettyNode(el, indent = '') {
    const attrs = [...el.attributes].map((a) => ` ${a.name}="${escAttr(a.value)}"`).join('');
    const kids = directChildren(el);
    if (kids.length === 0) {
        const text = el.textContent;
        if (text == null || text.trim() === '') return `${indent}<${el.tagName}${attrs}/>`;
        return `${indent}<${el.tagName}${attrs}>${escText(text)}</${el.tagName}>`;
    }
    const inner = kids.map((k) => prettyNode(k, indent + '  ')).join('\n');
    return `${indent}<${el.tagName}${attrs}>\n${inner}\n${indent}</${el.tagName}>`;
}

function put(components, key, displayName, content, parentGroup) {
    components.set(key, { key, displayName, content, parentGroup });
}

function extractSteps(components, connectorEl, connectorGroup, elementName, displayName) {
    const sub = directChild(connectorEl, elementName);
    if (!sub) return;
    const elements = directChild(sub, 'elements');
    if (!elements) return;
    const steps = directChildren(elements);
    if (!steps.length) return;
    const subGroupKey = `${connectorGroup}/${displayName}`;
    steps.forEach((step, i) => {
        const seqText = directChildText(step, 'sequenceNumber');
        const seq = seqText != null ? seqText : String(i);
        let name = directChildText(step, 'name');
        if (!name) name = stepTypeName(step.tagName);
        put(components, `${subGroupKey}/Step ${seq}`, `Step ${seq}: ${name}`, prettyNode(step), subGroupKey);
        elements.removeChild(step);
    });
}

function extractConnector(components, connectorEl, group) {
    const props = directChild(connectorEl, 'properties');
    if (props) {
        const script = directChild(props, 'script');
        if (script) { put(components, `${group}/Script`, 'Script', script.textContent, group); props.removeChild(script); }
        const pluginProps = directChild(props, 'pluginProperties');
        if (pluginProps) {
            for (const plugin of directChildren(pluginProps)) {
                const pname = stepTypeName(plugin.tagName);
                put(components, `${group}/Plugin: ${pname}`, `Plugin: ${pname}`, prettyNode(plugin), group);
            }
            for (const plugin of directChildren(pluginProps)) pluginProps.removeChild(plugin);
        }
    }
    extractSteps(components, connectorEl, group, 'filter', 'Filter');
    extractSteps(components, connectorEl, group, 'transformer', 'Transformer');
    extractSteps(components, connectorEl, group, 'responseTransformer', 'Response Transformer');
}

/* Returns { components: Map<key, comp>, groupDisplayNames: Map<group,name> } or
   throws on unparseable XML (callers fall back to a raw diff, like Swing). */
export function decomposeChannel(channelXml) {
    const doc = new DOMParser().parseFromString(channelXml, 'text/xml');
    if (doc.querySelector('parsererror') || !doc.documentElement) throw new Error('unparseable channel XML');
    const root = doc.documentElement;
    const components = new Map();
    const groupDisplayNames = new Map();

    // Channel-level scripts
    for (const [tag, name] of [['preprocessingScript', 'Preprocessing Script'], ['postprocessingScript', 'Postprocessing Script'],
        ['deployScript', 'Deploy Script'], ['undeployScript', 'Undeploy Script']]) {
        const node = directChild(root, tag);
        if (node) { put(components, `Channel Scripts/${name}`, name, node.textContent, 'Channel Scripts'); root.removeChild(node); }
    }

    // Source connector
    const source = directChild(root, 'sourceConnector');
    if (source) {
        extractConnector(components, source, 'Source Connector');
        put(components, 'Source Connector/Configuration', 'Configuration', prettyNode(source), 'Source Connector');
        root.removeChild(source);
    }

    // Destination connectors
    const destWrapper = directChild(root, 'destinationConnectors');
    const destOrder = [];
    if (destWrapper) {
        const connectors = directChildren(destWrapper, 'connector');
        connectors.forEach((connector, i) => {
            const connName = directChildText(connector, 'name');
            const metaDataId = directChildText(connector, 'metaDataId');
            const group = `Destination [${metaDataId}]`;
            groupDisplayNames.set(group, `Destination: ${connName} [${metaDataId}]`);
            destOrder.push(`${i + 1}. ${connName} [${metaDataId}]`);
            extractConnector(components, connector, group);
        });
        for (const connector of connectors) {
            const metaDataId = directChildText(connector, 'metaDataId');
            const group = `Destination [${metaDataId}]`;
            put(components, `${group}/Configuration`, 'Configuration', prettyNode(connector), group);
        }
        root.removeChild(destWrapper);
    }

    // Channel Properties = the remainder; ordered first, then Destination Order, then the rest.
    const ordered = new Map();
    put(ordered, 'Channel Properties', 'Channel Properties', prettyNode(root), 'Channel Properties');
    if (destOrder.length) put(ordered, 'Destination Order', 'Destination Order', destOrder.join('\n'), 'Destination Order');
    for (const [k, v] of components) ordered.set(k, v);
    return { components: ordered, groupDisplayNames };
}

/* ---- change detection + tree build (ComponentTreePanel, 1:1) --------------- */

export function computeChangeTypes(left, right) {
    const types = new Map();
    const all = new Set([...left.keys(), ...right.keys()]);
    for (const key of all) {
        const l = left.get(key);
        const r = right.get(key);
        if (!l) types.set(key, CHANGE.RIGHT_ONLY);
        else if (!r) types.set(key, CHANGE.LEFT_ONLY);
        else if (l.content !== r.content) types.set(key, CHANGE.MODIFIED);
        else types.set(key, CHANGE.UNCHANGED);
    }
    return types;
}

const POSITIONAL_RE = /<sequenceNumber>\d+<\/sequenceNumber>|<operator>[^<]*<\/operator>/g;
function stripPositional(content) { return content.replace(POSITIONAL_RE, '').replace(/\s+/g, ' ').trim(); }

export function computeReorderedSubGroups(left, right) {
    const result = new Set();
    const bucket = (map) => {
        const m = new Map();
        for (const comp of map.values()) {
            if (comp.parentGroup.includes('/')) {
                if (!m.has(comp.parentGroup)) m.set(comp.parentGroup, []);
                m.get(comp.parentGroup).push(stripPositional(comp.content));
            }
        }
        return m;
    };
    const leftSub = bucket(left);
    const rightSub = bucket(right);
    for (const [sub, leftContents] of leftSub) {
        const rightContents = rightSub.get(sub);
        if (!rightContents || leftContents.length !== rightContents.length) continue;
        if (JSON.stringify(leftContents) === JSON.stringify(rightContents)) continue;
        const ls = [...leftContents].sort();
        const rs = [...rightContents].sort();
        if (JSON.stringify(ls) === JSON.stringify(rs)) result.add(sub);
    }
    return result;
}

function groupChangeType(changeTypes, keys) {
    let hasLeft = false, hasRight = false, hasMod = false, hasUnch = false;
    for (const key of keys) {
        switch (changeTypes.get(key) || CHANGE.UNCHANGED) {
            case CHANGE.LEFT_ONLY: hasLeft = true; break;
            case CHANGE.RIGHT_ONLY: hasRight = true; break;
            case CHANGE.MODIFIED: hasMod = true; break;
            default: hasUnch = true;
        }
    }
    if (hasLeft && !hasRight && !hasMod && !hasUnch) return CHANGE.LEFT_ONLY;
    if (hasRight && !hasLeft && !hasMod && !hasUnch) return CHANGE.RIGHT_ONLY;
    if (hasMod || hasLeft || hasRight) return CHANGE.MODIFIED;
    return CHANGE.UNCHANGED;
}

/* Builds the render tree (array of group nodes) honoring the Show-Changed-Only
   filter, sub-group nesting, and "(steps reordered)" labelling. Also returns the
   key of the first changed component (for auto-selection). */
export function buildTree(left, right, groupDisplayNames, changeTypes, reordered, { changedOnly = false } = {}) {
    const allKeys = [...new Set([...left.keys(), ...right.keys()])];

    // Group keys by parentGroup, preserving insertion order.
    const groups = new Map();
    for (const key of allKeys) {
        const comp = left.get(key) || right.get(key);
        if (!groups.has(comp.parentGroup)) groups.set(comp.parentGroup, []);
        groups.get(comp.parentGroup).push(key);
    }

    // Top-level vs sub-groups: a group is a sub-group if it starts with another group + "/".
    const groupNames = [...groups.keys()];
    const subGroupSet = new Set();
    const topToSub = new Map();
    for (const g of groupNames) for (const other of groupNames) {
        if (other !== g && g.startsWith(other + '/')) {
            subGroupSet.add(g);
            if (!topToSub.has(other)) topToSub.set(other, []);
            topToSub.get(other).push(g);
        }
    }

    const compNode = (key) => {
        const comp = left.get(key) || right.get(key);
        return { type: 'component', key, label: comp.displayName, changeType: changeTypes.get(key) || CHANGE.UNCHANGED };
    };

    const tree = [];
    let firstChanged = null;
    for (const groupName of groupNames) {
        if (subGroupSet.has(groupName)) continue;
        const subGroups = topToSub.get(groupName) || [];
        const allForGroup = [...(groups.get(groupName) || [])];
        for (const sg of subGroups) allForGroup.push(...(groups.get(sg) || []));
        const gType = groupChangeType(changeTypes, allForGroup);
        if (changedOnly && gType === CHANGE.UNCHANGED) continue;

        const children = [];
        for (const key of (groups.get(groupName) || [])) {
            const ct = changeTypes.get(key) || CHANGE.UNCHANGED;
            if (changedOnly && ct === CHANGE.UNCHANGED) continue;
            const node = compNode(key);
            children.push(node);
            if (!firstChanged && ct !== CHANGE.UNCHANGED) firstChanged = key;
        }
        for (const sg of subGroups) {
            const subKeys = groups.get(sg) || [];
            const sgType = groupChangeType(changeTypes, subKeys);
            if (changedOnly && sgType === CHANGE.UNCHANGED) continue;
            let subLabel = sg.substring(groupName.length + 1);
            if (reordered.has(sg)) subLabel += ' (steps reordered)';
            const subChildren = [];
            for (const key of subKeys) {
                const ct = changeTypes.get(key) || CHANGE.UNCHANGED;
                if (changedOnly && ct === CHANGE.UNCHANGED) continue;
                const node = compNode(key);
                subChildren.push(node);
                if (!firstChanged && ct !== CHANGE.UNCHANGED) firstChanged = key;
            }
            if (subChildren.length) children.push({ type: 'group', label: subLabel, changeType: sgType, children: subChildren });
        }
        if (children.length) tree.push({ type: 'group', label: groupDisplayNames.get(groupName) || groupName, changeType: gType, children });
    }
    return { tree, firstChanged };
}

export function countChanges(changeTypes) {
    let changed = 0;
    for (const t of changeTypes.values()) if (t !== CHANGE.UNCHANGED) changed++;
    return { changed, total: changeTypes.size };
}
