/*
 * The server names an item that no longer exists by its ID; this shows its name instead. No React,
 * so it can run on its own.
 */

// Channel and code template IDs are separate spaces, so a request's failure lines are resolved with the names of
// the chosen items of that request's type only. An item with no name keeps its ID, as in the Swing Administrator.
export function nameResolver(chosen, type) {
    const nameById = new Map(chosen.filter((i) => i.type === type).map((i) => [i.itemId, i.name]));
    return (f) => {
        const colon = String(f).indexOf(':');
        const name = colon > 0 ? nameById.get(String(f).slice(0, colon)) : undefined;
        return name != null ? name + String(f).slice(colon) : String(f);
    };
}
