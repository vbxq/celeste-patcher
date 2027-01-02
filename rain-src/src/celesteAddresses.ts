// Discord's own pages and help articles, as this site answers them (the web client has the same table: src/patcher/patches/words.rs of ug2-client).
// Only for the addresses the app itself makes: what somebody wrote in a message leads where they said.
export function ours(address: string, site = "celeste.gg"): string {
    const letter = /^mailto:([a-z]+)@discord(?:app)?\.com$/i.exec(address);
    if (letter) return `mailto:${LETTERS[letter[1]] ?? "contact"}@celeste.gg`;
    const [, host, path = ""] = /^(?:https?:)?\/\/([a-z0-9.-]+)\/?(.*)$/i.exec(address) ?? [];
    if (!host) return address;
    const at = (page: string) => `https://${site}${page}`;
    if (/^((creator-)?support|support-(dev|apps))\.discord\.com$/.test(host)) {
        return at(path.includes("4410339366295") ? "/terms" : `/help/${path}`.replace(/\/+$/, ""));
    }
    if (/^(dis\.gd|feedback\.discord\.com|discordmerch\.com)$/.test(host) || /^(twitter|x)\.com$/.test(host) && /^discord/i.test(path)) return at("/help");
    if (host === "docs.discord.com") return at("/developers");
    if (host === "discordstatus.com") return "https://status.celeste.gg";
    if (!/^(www\.|ptb\.|canary\.)?discord\.com$/.test(host) && host !== site) return address;
    switch (path.split(/[/?#]/)[0]) {
        case "terms": return at("/terms");
        case "privacy": return at("/privacy");
        case "guidelines": return at("/guidelines");
        case "developers": return at("/developers");
        case "download": return at("/download");
        case "accessibility": case "acknowledgements": case "blog": case "branding": case "careers": case "category": case "community": case "company":
        case "creator-portal": case "creators": case "feature": case "moderation": case "newsroom": case "partners":
        case "safety": case "safety-wellbeing": case "safetycenter": case "servershop": case "snowsgiving": case "stages": case "streamkit":
            return at("/help");
    }
    return address;
}

// who reads the letters, by what Discord's own address is for
const LETTERS: Record<string, string> = { lawenforcement: "legal", privacy: "privacy", security: "security", appeals: "appeals" };

const renamed = new WeakSet<object>();

/** the addresses a module of constants holds, by itself or in a table of its own */
function renameConstants(exports: any, site: string) {
    for (const held of [exports, ...Object.values(exports)]) {
        if (!held || typeof held !== "object" || renamed.has(held)) continue;
        renamed.add(held);
        for (const key of Object.keys(held)) {
            const was = held[key];
            if (typeof was !== "string" || !/^(?:https?:)?\/\/|^mailto:/.test(was)) continue;
            const now = ours(was, site);
            // some are read only: those stay
            if (now !== was) try { held[key] = now; } catch {}
        }
    }
}

/** the app's constants of pages (MarketingURLs) and its maker of article addresses (getArticleURL and those beside it) */
export function renameAddresses(exports: any, site: string, file = "") {
    if (/Constants\.tsx$/.test(file)) renameConstants(exports, site);
    for (const maker of [exports, exports.default]) {
        if (typeof maker?.getArticleURL !== "function" || renamed.has(maker)) continue;
        renamed.add(maker);
        for (const key of Object.keys(maker)) {
            const make = maker[key];
            if (typeof make !== "function") continue;
            maker[key] = function (this: any, ...args: any[]) {
                const made = make.apply(this, args);
                return typeof made === "string" ? ours(made, site) : made;
            };
        }
    }
}
