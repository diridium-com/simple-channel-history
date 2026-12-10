// Run from webadmin/: node --test test/prune-text.test.mjs
// Dates are built with the local-time Date constructor, as the code under test does, so the results
// do not depend on the machine's time zone.
import test from 'node:test';
import assert from 'node:assert/strict';
import {
    NOTHING_TO_PRUNE, defaultPruneDate, startOfDayMillis, pruneRuleFrom, confirmPruneText, prunedText
} from '../web/prune-text.js';

test('defaultPruneDate is 90 days back by default', () => {
    assert.equal(defaultPruneDate(new Date(2026, 11, 10)), '2026-09-11');
});

test('defaultPruneDate crosses a year and a leap day', () => {
    assert.equal(defaultPruneDate(new Date(2026, 0, 10), 10), '2025-12-31');
    assert.equal(defaultPruneDate(new Date(2024, 2, 1), 1), '2024-02-29');
    assert.equal(defaultPruneDate(new Date(2026, 2, 1), 1), '2026-02-28');
});

test('startOfDayMillis is local midnight of a real date', () => {
    assert.equal(startOfDayMillis('2026-09-11'), new Date(2026, 8, 11).getTime());
    assert.equal(startOfDayMillis('2024-02-29'), new Date(2024, 1, 29).getTime());
});

test('startOfDayMillis rejects text that is not a date', () => {
    for (const bad of ['', null, undefined, 'abc', '2026-9-1', '2026/09/11', '2026-09-11x', ' 2026-09-11', '2026-13-01', '2026-00-10', '2026-01-00', '2026-04-31']) {
        assert.equal(startOfDayMillis(bad), null, String(bad));
    }
});

test('startOfDayMillis rejects Feb 30 and Feb 29 of a non-leap year', () => {
    assert.equal(startOfDayMillis('2026-02-30'), null);
    assert.equal(startOfDayMillis('2026-02-29'), null);
    assert.equal(startOfDayMillis('1900-02-29'), null);
});

test('startOfDayMillis rejects years before 1970', () => {
    assert.equal(startOfDayMillis('1969-12-31'), null);
    assert.equal(startOfDayMillis('1900-01-01'), null);
    assert.equal(startOfDayMillis('1970-01-02') > 0, true);
});

test('startOfDayMillis rejects years 0 to 99, which Date maps to 1900 to 1999', () => {
    assert.equal(startOfDayMillis('0050-06-15'), null);
    assert.equal(startOfDayMillis('0000-01-01'), null);
    assert.equal(startOfDayMillis('0099-12-31'), null);
});

test('pruneRuleFrom keepRevisions', () => {
    assert.deepEqual(pruneRuleFrom('keepRevisions', '10', ''), { kind: 'keepRevisions', keep: 10 });
    assert.deepEqual(pruneRuleFrom('keepRevisions', ' 1 ', ''), { kind: 'keepRevisions', keep: 1 });
    for (const bad of ['0', '', '-3', '1.5', 'abc', '1e3', '99999999999999999999']) {
        assert.equal(pruneRuleFrom('keepRevisions', bad, ''), null, bad);
    }
});

test('pruneRuleFrom keepRevisions stops at the largest number the server takes', () => {
    assert.deepEqual(pruneRuleFrom('keepRevisions', '2147483647', ''), { kind: 'keepRevisions', keep: 2147483647 });
    assert.equal(pruneRuleFrom('keepRevisions', '2147483648', ''), null);
    assert.equal(pruneRuleFrom('keepRevisions', '3000000000', ''), null);
});

test('pruneRuleFrom olderThan', () => {
    assert.deepEqual(pruneRuleFrom('olderThan', '1', '2026-09-11'), { kind: 'olderThan', before: new Date(2026, 8, 11).getTime() });
    assert.equal(pruneRuleFrom('olderThan', '1', '2026-02-30'), null);
    assert.equal(pruneRuleFrom('olderThan', '1', ''), null);
});

test('confirmPruneText, singular and plural', () => {
    assert.equal(confirmPruneText({ channels: { rows: 1, items: 1 }, codeTemplates: null }),
        'Delete 1 history row from 1 channel? This cannot be undone.');
    assert.equal(confirmPruneText({ channels: { rows: 5, items: 2 }, codeTemplates: { rows: 3, items: 1 } }),
        'Delete 8 history rows from 2 channels and 1 code template? This cannot be undone.');
    assert.equal(confirmPruneText({ channels: null, codeTemplates: { rows: 4, items: 3 } }),
        'Delete 4 history rows from 3 code templates? This cannot be undone.');
});

test('confirmPruneText leaves out a type with no rows, and the whole "from" part when there are no items', () => {
    assert.equal(confirmPruneText({ channels: { rows: 0, items: 7 }, codeTemplates: { rows: 2, items: 1 } }),
        'Delete 2 history rows from 1 code template? This cannot be undone.');
    assert.equal(confirmPruneText({ channels: null, codeTemplates: null }),
        'Delete 0 history rows? This cannot be undone.');
});

test('prunedText and the nothing-to-prune text', () => {
    assert.equal(prunedText(0), '0 history rows deleted.');
    assert.equal(prunedText(1), '1 history row deleted.');
    assert.equal(prunedText(12), '12 history rows deleted.');
    assert.equal(NOTHING_TO_PRUNE, 'Nothing to prune: the selected items have no rows the rule removes.');
});
