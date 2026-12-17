// Run from webadmin/: node --test test/prune-text.test.mjs
// Dates are built with the local-time Date constructor, as the code under test does, so the results
// do not depend on the machine's time zone.
import test from 'node:test';
import assert from 'node:assert/strict';
import { defaultPruneDate, startOfDayMillis, pruneRuleFrom, pruneRuleProblem } from '../web/prune-text.js';
import { MAX_KEEP } from '../web/ui-text.js';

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

test('pruneRuleProblem is null for a valid rule', () => {
    assert.equal(pruneRuleProblem('keepRevisions', '10', ''), null);
    assert.equal(pruneRuleProblem('olderThan', '', '2026-09-11'), null);
});

test('pruneRuleProblem for a keep that is missing, not a number or below 1', () => {
    for (const bad of ['', ' ', 'abc', '0', '-3', '1.5']) {
        assert.equal(pruneRuleProblem('keepRevisions', bad, ''), 'Keep at least 1 revision.', bad);
    }
});

test('pruneRuleProblem for a keep above the largest number the server takes', () => {
    assert.equal(pruneRuleProblem('keepRevisions', String(MAX_KEEP), ''), null);
    assert.equal(pruneRuleProblem('keepRevisions', String(MAX_KEEP + 1), ''), `Keep at most ${MAX_KEEP} revisions.`);
});

test('pruneRuleProblem for a missing date, and for one not after 1970', () => {
    for (const bad of ['', null, undefined, 'abc', '2026-02-30']) {
        assert.equal(pruneRuleProblem('olderThan', '10', bad), 'Pick a date.', String(bad));
    }
    for (const bad of ['1969-12-31', '1900-01-01', '0050-06-15']) {
        assert.equal(pruneRuleProblem('olderThan', '10', bad), 'Pick a date after January 1, 1970.', bad);
    }
});
