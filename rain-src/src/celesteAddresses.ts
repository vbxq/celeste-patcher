// Discord's own pages and help articles, as this site answers them (the web client has the same table: src/patcher/patches/words.rs of ug2-client).
// Only for the addresses the app itself makes: what somebody wrote in a message leads where they said.
export function ours(address: string, site = "celeste.gg"): string {
    const [, host, path = ""] = /^(?:https?:)?\/\/([a-z0-9.-]+)\/?(.*)$/i.exec(address) ?? [];
    if (!host) return address;
    const at = (page: string) => `https://${site}${page}`;
    if (/^((creator-)?support|support-(dev|apps))\.discord\.com$/.test(host)) {
        return at(path.includes("4410339366295") ? "/terms" : `/help/${path}`.replace(/\/+$/, ""));
    }
    if (/^(dis\.gd|feedback\.discord\.com|discordmerch\.com)$/.test(host) || /^(twitter|x)\.com$/.test(host) && /^discord/i.test(path)) return at("/help");
    if (!/^(www\.|ptb\.|canary\.)?discord\.com$/.test(host) && host !== site) return address;
    switch (path.split(/[/?#]/)[0]) {
        case "terms": return at("/terms");
        case "privacy": return at("/privacy");
        case "guidelines": return at("/guidelines");
        case "developers": return at("/developers");
        case "accessibility": case "blog": case "branding": case "careers": case "category": case "community": case "company":
        case "creator-portal": case "creators": case "feature": case "moderation": case "newsroom": case "partners":
        case "safety": case "safety-wellbeing": case "safetycenter": case "servershop": case "streamkit":
            return at("/help");
    }
    return address;
}

const renamed = new WeakSet<object>();

/** the app's constants of pages (MarketingURLs) and its maker of article addresses (getArticleURL and those beside it) */
export function renameAddresses(exports: any, site: string) {
    const pages = exports.MarketingURLs;
    if (pages && !renamed.has(pages)) {
        renamed.add(pages);
        for (const key of Object.keys(pages)) if (typeof pages[key] === "string") pages[key] = ours(pages[key], site);
    }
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

/** the picture `mp:` names in an activity is a path of our media host; the app puts Discord's before it, and there nobody has it */
export function pictureOfActivity(asset: unknown, made: unknown) {
    if (typeof asset !== "string" || !asset.startsWith("mp:") || typeof made !== "string") return made;
    return made.replace(/^https?:\/\/media\.discordapp\.net(?=\/)/, "https://media.celeste.gg");
}
