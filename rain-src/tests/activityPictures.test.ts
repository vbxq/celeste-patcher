import { expect, test } from "bun:test";

import { ours, pictureOfActivity } from "../src/celesteAddresses";

// what the app does with the word after `mp:` (ApplicationAssetUtils, 359.24)
const made = (asset: string) => new URL(asset.slice(3), "https://media.discordapp.net").toString();

const SIGNED = "external/12c0/https/i.ytimg.com/vi/a/hq720.jpg?ex=6b397360&is=6b3821e0&hm=89e6";

test("the picture a program gives to an activity is asked of our media host, its signature whole", () => {
    expect(pictureOfActivity(`mp:${SIGNED}`, made(`mp:${SIGNED}`))).toBe(`https://media.celeste.gg/${SIGNED}`);
    expect(pictureOfActivity("mp:attachments/1/2/a.png?ex=1", made("mp:attachments/1/2/a.png?ex=1"))).toBe("https://media.celeste.gg/attachments/1/2/a.png?ex=1");
});

test("the other pictures of activities stay where the app finds them", () => {
    for (const [asset, address] of [
        ["spotify:ab67", "https://i.scdn.co/image/ab67"],
        ["twitch:somebody", "https://static-cdn.jtvnw.net/previews-ttv/live_user_somebody-900x500.jpg"],
        ["youtube:a", "https://i.ytimg.com/vi/a/hqdefault_live.jpg"],
        ["565945769320775680", "https://cdn.discordapp.com/app-assets/383226320970055681/565945769320775680.png"],
    ]) expect(pictureOfActivity(asset, address)).toBe(address);
    expect(pictureOfActivity("mp:", undefined)).toBe(undefined);
    expect(pictureOfActivity(null, undefined)).toBe(undefined);
});

test("a link somebody pasted from Discord leads to Discord", () => {
    const pasted = "https://media.discordapp.net/external/Tv-D/https/i.ytimg.com/vi/a/hq720.jpg?width=400";
    expect(pictureOfActivity(pasted, pasted)).toBe(pasted);
    expect(ours(pasted)).toBe(pasted);
});
