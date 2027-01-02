// the names the app makes its addresses of, as celeste.gg gives them to the web client (server/handlers/index.rs of ug2-client): whatever it
// shows, copies or shares is then ours from the start, and what somebody wrote is never looked at
export function named(site: string): Record<string, string> {
    return {
        API_ENDPOINT: `//${site}/api`,
        WEBAPP_ENDPOINT: `//${site}`,
        ASSET_ENDPOINT: `//${site}`,
        WIDGET_ENDPOINT: `//${site}/widget`,
        DEVELOPERS_ENDPOINT: `//${site}`,
        MARKETING_ENDPOINT: `//${site}`,
        INVITE_HOST: site,
        GUILD_TEMPLATE_HOST: `${site}/template`,
        GIFT_CODE_HOST: `${site}/gift`,
        CDN_HOST: "cdn.celeste.gg",
        MEDIA_PROXY_ENDPOINT: "//media.celeste.gg",
    };
}

/** before any module of the app runs: the first ones write Discord's names, every other one reads them */
export default function giveOurNames(target: any, site: string) {
    const ours = named(site);
    const env = target.GLOBAL_ENV ??= {};
    for (const key of Object.keys(ours)) {
        // the app fills its environment only while nothing of it is there
        let written = env[key] != null;
        Object.defineProperty(env, key, {
            configurable: true,
            enumerable: true,
            get: () => written ? ours[key] : undefined,
            set: () => { written = true; },
        });
    }
    // the app puts https: and discord.com there when it finds none
    target.location ??= {};
    target.location.protocol ??= "https:";
    target.location.host = site;
}
