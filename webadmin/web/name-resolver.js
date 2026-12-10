/*
 * The server names an item that no longer exists by its ID; this shows its name instead. No React,
 * so it can run on its own.
 */

export function nameResolver(chosen) {
    const nameById = new Map(chosen.map((i) => [i.itemId, i.name]));
    return (f) => {
        const colon = String(f).indexOf(':');
        const name = colon > 0 ? nameById.get(String(f).slice(0, colon)) : undefined;
        return name !== undefined ? name + String(f).slice(colon) : String(f);
    };
}
