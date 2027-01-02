import { expect, test } from "bun:test";

import { ours, renameAddresses } from "../src/celesteAddresses";
import giveOurNames from "../src/celesteEnvironment";

// the two first modules of the app (359.24): each fills its table only when it finds none
function appStarts(window: any) {
    const env = window.GLOBAL_ENV ??= {};
    if (env.API_VERSION == null && env.API_ENDPOINT == null && env.CDN_HOST == null) Object.assign(env, {
        API_ENDPOINT: "//discord.com/api", API_VERSION: 9, GATEWAY_ENDPOINT: "wss://gateway.discord.gg", WEBAPP_ENDPOINT: "//discord.com", CDN_HOST: "cdn.discordapp.com",
        ASSET_ENDPOINT: "//discord.com", MEDIA_PROXY_ENDPOINT: "//media.discordapp.net", WIDGET_ENDPOINT: "//discord.com/widget", INVITE_HOST: "discord.gg",
        GUILD_TEMPLATE_HOST: "discord.new", GIFT_CODE_HOST: "discord.gift", MARKETING_ENDPOINT: "//discord.com", DEVELOPERS_ENDPOINT: "//discord.com",
    });
    window.location ??= { protocol: "https:", host: "discord.com" };
    return window;
}

// how the app makes each address it shows, copies or shares
const at = (w: any) => `${w.location.protocol}//${w.location.host}`;
const MADE: [string, (w: any) => string, string][] = [
    ["a webhook", w => `https:${w.GLOBAL_ENV.API_ENDPOINT}/webhooks/1/abc`, "https://celeste.gg/api/webhooks/1/abc"],
    ["a server's widget", w => `https:${w.GLOBAL_ENV.API_ENDPOINT}/guilds/1/widget.json`, "https://celeste.gg/api/guilds/1/widget.json"],
    ["an invitation, a vanity", w => `https://${w.GLOBAL_ENV.INVITE_HOST}/abc`, "https://celeste.gg/abc"],
    ["a template", w => `https://${w.GLOBAL_ENV.GUILD_TEMPLATE_HOST}/abc`, "https://celeste.gg/template/abc"],
    ["a gift", w => `https://${w.GLOBAL_ENV.GIFT_CODE_HOST}/abc`, "https://celeste.gg/gift/abc"],
    ["an event", w => `${at(w)}/events/1/2`, "https://celeste.gg/events/1/2"],
    ["a channel, a message", w => `${at(w)}/channels/1/2/3`, "https://celeste.gg/channels/1/2/3"],
    ["an activity", w => `${at(w)}/activities/1`, "https://celeste.gg/activities/1"],
    ["an app to add", w => `${at(w)}/oauth2/authorize?client_id=1`, "https://celeste.gg/oauth2/authorize?client_id=1"],
    ["a quest", w => `${at(w)}/quests/1`, "https://celeste.gg/quests/1"],
    ["a check of a call's encryption", w => `${at(w)}/feature/dave-protocol-verification?userId=1`, "https://celeste.gg/feature/dave-protocol-verification?userId=1"],
    ["an article of the shop", w => `https:${w.GLOBAL_ENV.WEBAPP_ENDPOINT}/shop#itemSkuId=1`, "https://celeste.gg/shop#itemSkuId=1"],
    ["the developers' pages, with the sign-in passed on", w => `https:${w.GLOBAL_ENV.DEVELOPERS_ENDPOINT}/developers/handoff`, "https://celeste.gg/developers/handoff"],
    ["a server in the developers' pages", w => `https:${w.GLOBAL_ENV.MARKETING_ENDPOINT}/developers/servers/1`, "https://celeste.gg/developers/servers/1"],
    ["the add friend message", w => `https:${w.GLOBAL_ENV.WEBAPP_ENDPOINT}`, "https://celeste.gg"],
    ["somebody's picture", w => `https://${w.GLOBAL_ENV.CDN_HOST}/avatars/1/a.webp?size=128`, "https://cdn.celeste.gg/avatars/1/a.webp?size=128"],
    ["the picture a program gives to an activity", w => new URL("external/12c0/https/i.ytimg.com/vi/a/hq720.jpg?ex=6b&is=6a&hm=89", w.location.protocol + w.GLOBAL_ENV.MEDIA_PROXY_ENDPOINT).toString(),
        "https://media.celeste.gg/external/12c0/https/i.ytimg.com/vi/a/hq720.jpg?ex=6b&is=6a&hm=89"],
];

for (const [what, make, address] of MADE) test(`${what} has our name`, () => {
    expect(make(appStarts({}))).toMatch(/discord/);
    const window = {};
    giveOurNames(window, "celeste.gg");
    expect(make(appStarts(window))).toBe(address);
});

test("the pages of Discord's own site lead to ours", () => {
    expect(ours("//discord.com/download")).toBe("https://celeste.gg/download");
    expect(ours("//celeste.gg/terms")).toBe("https://celeste.gg/terms");
    expect(ours("//celeste.gg/safety")).toBe("https://celeste.gg/help");
    for (const page of ["acknowledgements", "stages", "snowsgiving"]) expect(ours(`//discord.com/${page}`)).toBe("https://celeste.gg/help");
});

test("the constants of the app that name a site of Discord name ours, and the others stay", () => {
    const held = {
        APPEALS: "https://dis.gd/appeal", DOCS: "https://docs.discord.com/partners/commerce/overview", CDN: "https://cdn.discordapp.com/quests/", NUMBER: 3, WORDS: "see https://dis.gd/appeal",
        Links: { CONTACT_US: "https://dis.gd/contact", STATUS: "https://discordstatus.com", EMAIL_SUPPORT: "mailto:support@discord.com", EMAIL_LAW_ENFORCEMENT: "mailto:lawenforcement@discord.com", PLAYSTATION: "https://discord.com/connections/playstation/link" },
        MarketingURLs: { TERMS: "//discord.com/terms" },
    };
    const before = structuredClone(held);
    renameAddresses(held, "celeste.gg", "modules/messages/Message.tsx");
    expect(held).toEqual(before);
    renameAddresses(held, "celeste.gg", "Constants.tsx");
    expect(held).toEqual({
        ...before, APPEALS: "https://celeste.gg/help", DOCS: "https://celeste.gg/developers",
        Links: { ...before.Links, CONTACT_US: "https://celeste.gg/help", STATUS: "https://status.celeste.gg", EMAIL_SUPPORT: "mailto:contact@celeste.gg", EMAIL_LAW_ENFORCEMENT: "mailto:legal@celeste.gg" },
        MarketingURLs: { TERMS: "https://celeste.gg/terms" },
    });
});

test("the app still fills the rest, and an environment already filled takes our names too", () => {
    const first: any = {}, late: any = appStarts({});
    giveOurNames(first, "celeste.gg");
    expect(appStarts(first).GLOBAL_ENV.API_VERSION).toBe(9);
    giveOurNames(late, "celeste.gg");
    expect(late.GLOBAL_ENV.API_ENDPOINT).toBe("//celeste.gg/api");
    expect(late.location.host).toBe("celeste.gg");
});

test("what somebody wrote stays as it was written", () => {
    for (const written of ["https://discord.com/api/webhooks/1/abc", "https://media.discordapp.net/external/Tv-D/https/i.ytimg.com/vi/a/hq720.jpg?width=400", "https://discord.gg/abc"]) {
        expect(ours(written)).toBe(written);
    }
});
