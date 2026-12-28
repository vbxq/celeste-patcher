import { _patcherDelaySymbol, after, before } from "@api/patcher";
import { logger } from "@lib/utils/logger";
import { createSimpleFilter } from "@metro/factories";
import { createLazyModule } from "@metro/lazy";

// the app knows an invitation by celeste.gg/CODE alone; the longer form is the same invitation
const LONG_INVITE = /https?:\/\/(?:www\.|alpha\.)?celeste\.gg\/invite\//gi;

// the first words that are pages of the site: no invitation has such a code
const PAGES = new Set(("account-standing activate activities activity app application-directory apps arrive authorize-ip authorize-payment billing channels "
    + "collectibles-shop connect connections developers discovery domain-migration download events family-center forgot game-shop games gifts guidelines "
    + "guild-discovery guilds handoff help invite leave library login message-requests oauth2 popout privacy quest-home quests ra redeem register reject-ip "
    + "reject-mfa report reset settings shop store template terms tos users verify verify-request voice wasntme welcome widget").split(" "));
const isPage = (link: any) => link?.type === "INVITE" && PAGES.has(String(link.code).toLowerCase());

const CodedLinks = createLazyModule(createSimpleFilter(
    m => typeof m?.findCodedLinks === "function" || typeof m?.default?.findCodedLinks === "function" || typeof m?.default === "function" && m.default.name === "findCodedLinks",
    "celeste.codedLinks"
));

const PlacePatterns = createLazyModule(createSimpleFilter(m => m?.CHANNEL_OR_MESSAGES_URL_RE instanceof RegExp, "celeste.placePatterns"));

export function whenThere(module: any, what: string, apply: (mod: any) => void) {
    try {
        const delay = module[_patcherDelaySymbol];
        if (typeof delay === "function") delay(apply);
        else apply(module);
    } catch (e) {
        logger.error(`Celeste: ${what} was not found`, e);
    }
}

export default function patchCelesteLinks() {
    const undo: (() => unknown)[] = [];
    // a link to a message is drawn as its channel's name
    whenThere(PlacePatterns, "the patterns of a channel's address", mod => {
        for (const key of ["CHANNEL_OR_MESSAGES_URL_RE", "CHANNEL_OR_MESSAGES_URL_WITH_QUERY_RE", "MEDIA_POST_URL_RE"]) {
            const was: RegExp | undefined = mod[key];
            if (!was) continue;
            mod[key] = new RegExp(was.source.replace("staging\\.discord\\.co)", "staging\\.discord\\.co|(?:www\\.|alpha\\.)?celeste\\.gg)"), was.flags);
            undo.push(() => mod[key] = was);
        }
    });
    const apply = (mod: any) => {
        for (const [holder, name] of [[mod, "findCodedLinks"], [mod, "findCodedLink"], [mod, "default"], [mod?.default, "findCodedLinks"], [mod?.default, "findCodedLink"]] as [any, string][]) {
            if (typeof holder?.[name] !== "function") continue;
            undo.push(before(name, holder, (args: any[]) => {
                if (typeof args[0] === "string") args[0] = args[0].replace(LONG_INVITE, "https://celeste.gg/");
            }));
            undo.push(after(name, holder, (_: any[], found: any) => Array.isArray(found) ? found.filter(link => !isPage(link)) : isPage(found) ? null : found));
        }
        logger.log(`Celeste: ${undo.length} readers of links know the long invitation`);
    };
    whenThere(CodedLinks, "the reader of links", apply);
    return () => undo.forEach(u => u());
}
