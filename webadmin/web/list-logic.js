/*
 * The pure parts of the item lists: their order, and which history rows a prune of one row removes.
 * No React and no platform, so they can run on their own.
 */

// A code point in upper or lower case as Java's Character.toUpperCase(int) and toLowerCase(int) map it: one
// code point to one. A JS mapping that gives several code points has no such mapping in Java, so the code point
// stays, except U+0130 (capital I with dot), which Java lowers to 'i'.
const simple = (cp, map) => {
    const mapped = map(String.fromCodePoint(cp));
    const first = mapped.codePointAt(0);
    return mapped.length === String.fromCodePoint(first).length ? first : cp;
};
const upper = (cp) => simple(cp, (s) => s.toUpperCase());
const lower = (cp) => (cp === 0x130 ? 0x69 : simple(cp, (s) => s.toLowerCase()));

// Names ordered as Java 17+'s String.CASE_INSENSITIVE_ORDER does, as the Swing Administrator orders them:
// code point by code point, each compared as it is and then in upper and in lower case, then by length.
export function compareNames(a, b) {
    const x = Array.from(a, (ch) => ch.codePointAt(0));
    const y = Array.from(b, (ch) => ch.codePointAt(0));
    const n = Math.min(x.length, y.length);
    for (let i = 0; i < n; i++) {
        let c1 = x[i], c2 = y[i];
        if (c1 === c2) continue;
        c1 = upper(c1); c2 = upper(c2);
        if (c1 === c2) continue;
        c1 = lower(c1); c2 = lower(c2);
        if (c1 !== c2) return c1 - c2;
    }
    return a.length - b.length;
}

// The rows sorted by the column 'key' (dir 1 up, -1 down). Rows equal in it follow the order of the columns
// in 'thenBy', ascending. Numbers sort as numbers, so a date of 0 ("None", no history row) is the oldest.
export function sortItems(list, key, dir, thenBy = []) {
    const compare = (col, a, b) => {
        const va = a[col] ?? '', vb = b[col] ?? '';
        if (va === vb) return 0;
        if (typeof va === 'number' && typeof vb === 'number') return va - vb;
        return col === 'name' ? compareNames(String(va), String(vb)) : String(va).localeCompare(String(vb));
    };
    return [...list].sort((a, b) => {
        const first = compare(key, a, b) * dir;
        if (first !== 0) return first;
        for (const col of thenBy) {
            const next = compare(col, a, b);
            if (next !== 0) return next;
        }
        return 0;
    });
}

// The selection after a click on the row 'key' (additive: ctrl or cmd held). 'listed' holds the keys of the
// rows the list shows. Selected rows the filter hides are dropped, as in the Swing Administrator.
export function selectionAfterClick(selected, listed, key, additive) {
    if (!additive) return new Set([key]);
    const next = new Set(listed.filter((k) => selected.has(k)));
    if (next.has(key)) next.delete(key); else next.add(key);
    return next;
}

// The history rows a prune of 'row' deletes: the server deletes the rows with a lower history ID (hash).
export function rowsOlderThan(rows, row) {
    return rows.filter((r) => Number(r.hash) < Number(row.hash));
}
