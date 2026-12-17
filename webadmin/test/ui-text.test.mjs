// Run from webadmin/: node --test test/ui-text.test.mjs
// Checks the web administrator's texts against ui-text.json, which the Swing Administrator's tests check too.
import test from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import * as T from '../web/ui-text.js';
import { compareNames } from '../web/list-logic.js';

const fixture = JSON.parse(readFileSync(new URL('./ui-text.json', import.meta.url), 'utf8'));

const CONSTANTS = {
    nothingToPrune: T.NOTHING_TO_PRUNE,
    previewFailed: T.PREVIEW_FAILED,
    noAccess: T.NO_ACCESS,
    keepAtLeastOne: T.KEEP_AT_LEAST_ONE,
    keepAtMost: T.KEEP_AT_MOST,
    pickDate: T.PICK_DATE,
    pickDateAfter1970: T.PICK_DATE_AFTER_1970,
    historyRowsTip: T.HISTORY_ROWS_TIP,
    revisionsTip: T.REVISIONS_TIP,
    deletedItemsDescription: T.DELETED_ITEMS_DESCRIPTION,
    snapshotsDescription: T.SNAPSHOTS_DESCRIPTION,
    pruneDescription: T.PRUNE_DESCRIPTION,
    refusedViewSnapshots: T.REFUSED_VIEW_SNAPSHOTS,
    refusedViewSnapshot: T.REFUSED_VIEW_SNAPSHOT,
    refusedDownloadSnapshot: T.REFUSED_DOWNLOAD_SNAPSHOT,
    refusedPurgeSnapshot: T.REFUSED_PURGE_SNAPSHOT,
    refusedViewChannelHistory: T.REFUSED_VIEW_CHANNEL_HISTORY,
    refusedViewCodeTemplateHistory: T.REFUSED_VIEW_CODE_TEMPLATE_HISTORY,
    refusedRevertChannel: T.REFUSED_REVERT_CHANNEL,
    refusedRevertCodeTemplate: T.REFUSED_REVERT_CODE_TEMPLATE,
    refusedPruneChannelHistory: T.REFUSED_PRUNE_CHANNEL_HISTORY,
    refusedPruneCodeTemplateHistory: T.REFUSED_PRUNE_CODE_TEMPLATE_HISTORY,
    noListPermission: T.NO_LIST_PERMISSION
};

// Each case category: the web function that turns a case's inputs into its text.
const CASES = {
    keepProblem: (c) => T.keepProblem(c.keepText),
    nameOrder: (c) => [...c.names].sort(compareNames),
    pruneConfirmation: (c) => T.confirmPruneText({ channels: c.channels, codeTemplates: c.codeTemplates }),
    pruneResult: (c) => T.prunedText(c.rows),
    snapshotSummary: (c) => T.snapshotSummary(c.snapshotted, c.unchanged, c.includeUnchanged),
    progress: (c) => T.progressText(c.verb, c.items),
    purgeConfirmOne: (c) => T.purgeConfirmOne(c.name),
    purgeConfirmMany: (c) => T.purgeConfirmMany(c.count),
    purgePartly: (c) => T.purgedText(c.purged, c.requested),
    purgeAlreadyGone: (c) => T.purgeAlreadyGone(c.name),
    purgeManyRefused: (c) => T.purgeManyRefused(c.outcomes),
    requestFailure: (c) => T.requestFailure(c.what, c.reason),
    listLoadFailure: (c) => T.listLoadFailure(c.what, c.reason),
    singlePruneConfirm: (c) => T.singlePruneConfirm(c.rows, c.revision),
    singlePruneResult: (c) => T.singlePruneResult(c.rows),
    selectionCount: (c) => T.selectionCount(c.selected, c.shown)
};

test('the fixture has every category the web implementation covers, and no other', () => {
    const expected = ['about', 'constants', ...Object.keys(CASES)].sort();
    assert.deepEqual(Object.keys(fixture).sort(), expected);
    assert.deepEqual(Object.keys(fixture.constants).sort(), Object.keys(CONSTANTS).sort());
});

for (const [name, text] of Object.entries(CONSTANTS)) {
    test(`constant ${name}`, () => {
        assert.equal(typeof fixture.constants[name], 'string', 'missing in the fixture');
        assert.equal(text, fixture.constants[name]);
    });
}

for (const [category, run] of Object.entries(CASES)) {
    test(`case category ${category}`, () => {
        const cases = fixture[category];
        assert.ok(Array.isArray(cases) && cases.length > 0, 'no cases');
        cases.forEach((c, i) => {
            assert.ok('expected' in c, `case ${i} has no expected`);
            assert.deepEqual(run(c), c.expected, `case ${i}`);
        });
    });
}

test('describeFailure gives the lowercase reason the fixture uses for a refused request', () => {
    assert.equal(T.describeFailure({ status: 403, message: 'Forbidden' }), 'you are not authorized.');
    const refused = T.describeFailure({ status: 403 });
    const requestCase = fixture.requestFailure.find((c) => c.reason === 'you are not authorized.');
    const listCase = fixture.listLoadFailure.find((c) => c.reason === 'you are not authorized.');
    assert.equal(T.requestFailure(requestCase.what, refused), requestCase.expected);
    assert.equal(T.listLoadFailure(listCase.what, refused), listCase.expected);
});

test('describeFailure: anything else as its message', () => {
    assert.equal(T.describeFailure({ status: 500, message: 'Server error' }), 'Server error');
    assert.equal(T.describeFailure(new Error('network down')), 'network down');
    assert.equal(T.describeFailure(new Error('')), 'Error');
    assert.equal(T.describeFailure(new TypeError('')), 'TypeError');
    assert.equal(T.describeFailure(new Error('  \t\n ')), 'Error', 'a blank message is no message');
    assert.equal(T.describeFailure(new TypeError(' ')), 'TypeError');
    assert.equal(T.describeFailure(new Error('\u00A0x')), '\u00A0x');
    assert.equal(T.describeFailure({}), 'Error');
    assert.equal(T.describeFailure(undefined), 'Error');
});

test('requestFailure capitalizes the reason and ends it with a full stop', () => {
    assert.equal(T.requestFailure('Channels', 'network down'), 'Channels: Network down.');
    assert.equal(T.requestFailure('Channels', 'Server said no!'), 'Channels: Server said no!');
});

test('purgedText when every snapshot was purged', () => {
    assert.equal(T.purgedText(3, 3), 'Purged 3 snapshots.');
    assert.equal(T.purgedText(0, 2), '0 of 2 snapshots purged. The others were already purged.');
});

test('purgeManyRefused when the channel request failed and the code template request went through', () => {
    assert.equal(T.purgeManyRefused([
        { label: 'Channels', kind: 'channel', requested: 2, purged: 0, failure: 'network down' },
        { label: 'Code templates', kind: 'code template', requested: 1, purged: 1, failure: null }
    ]), '1 code template snapshot purged. Channels: Network down.');
});

test('purgeManyRefused puts the failures after the successes, each in the order asked', () => {
    assert.equal(T.purgeManyRefused([
        { label: 'Channels', kind: 'channel', requested: 1, purged: 0, failure: 'network down' },
        { label: 'Code templates', kind: 'code template', requested: 1, purged: 1, failure: null },
        { label: 'Other', kind: 'other', requested: 1, purged: 0, failure: 'broke' }
    ]), '1 code template snapshot purged. Channels: Network down. Other: Broke.');
});

test('failureToast: the sentence for a refused request, else the message, else the fallback', () => {
    assert.equal(T.failureToast({ status: 403, message: 'Forbidden' }, 'No.', 'Failed.'), 'No.');
    assert.equal(T.failureToast({ status: 500, message: 'Server error' }, 'No.', 'Failed.'), 'Server error');
    assert.equal(T.failureToast(new Error(''), 'No.', 'Failed.'), 'Failed.');
    assert.equal(T.failureToast(new Error('  \t '), 'No.', 'Failed.'), 'Failed.', 'a blank message is no message');
});

test('asSentence ends a part with a full stop unless it already has closing punctuation', () => {
    assert.equal(T.asSentence('Channels: You are not authorized'), 'Channels: You are not authorized.');
    assert.equal(T.asSentence('Channels: You are not authorized.'), 'Channels: You are not authorized.');
    assert.equal(T.asSentence('Really?'), 'Really?');
    assert.equal(T.asSentence('Stop!'), 'Stop!');
});

test('progressText counts items in the right form', () => {
    assert.equal(T.progressText('Checking', 0), 'Checking 0 items...');
});

test('confirmPruneText with nothing to delete from', () => {
    assert.equal(T.confirmPruneText({ channels: null, codeTemplates: null }), 'Delete 0 history rows?\nThis cannot be undone.');
    assert.equal(T.confirmPruneText({ channels: { rows: 0, items: 7 }, codeTemplates: { rows: 2, items: 1 } }),
        'Delete 2 history rows from 1 code template?\nThis cannot be undone.');
});

test('every confirmation ends with its own line, and none says "This action"', () => {
    for (const text of [T.confirmPruneText({ channels: { rows: 1, items: 1 } }), T.purgeConfirmOne('x'), T.purgeConfirmMany(2), T.singlePruneConfirm(1, 'Rev 1')]) {
        assert.ok(text.endsWith('\nThis cannot be undone.'), text);
        assert.ok(!text.includes('This action'), text);
    }
});

test('javaTrim strips only characters up to U+0020, as Java String.trim does', () => {
    assert.equal(T.javaTrim(' \t\n\u0001 ab c \u0000'), 'ab c');
    assert.equal(T.javaTrim('\u00A0ab\u00A0'), '\u00A0ab\u00A0');
    assert.equal(T.javaTrim('\u2003x\uFEFF'), '\u2003x\uFEFF');
    assert.equal(T.javaTrim('   '), '');
    assert.equal(T.javaTrim(''), '');
});

test('keepProblem keeps non-breaking spaces, so they make the text unusable', () => {
    assert.equal(T.keepProblem('\u00A05\u00A0'), T.KEEP_AT_LEAST_ONE);
    assert.equal(T.keepProblem('\u000B5\u0001'), null);
});
