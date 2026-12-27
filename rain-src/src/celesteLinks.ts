import { _patcherDelaySymbol, before } from "@api/patcher";
import { logger } from "@lib/utils/logger";
import { createSimpleFilter } from "@metro/factories";
import { createLazyModule } from "@metro/lazy";

// the app knows an invitation by celeste.gg/CODE alone; the longer form is the same invitation
const LONG_INVITE = /https?:\/\/(?:www\.|alpha\.)?celeste\.gg\/invite\//gi;

const CodedLinks = createLazyModule(createSimpleFilter(
    m => typeof m?.findCodedLinks === "function" || typeof m?.default?.findCodedLinks === "function" || typeof m?.default === "function" && m.default.name === "findCodedLinks",
    "celeste.codedLinks"
));

export default function patchCelesteLinks() {
    const undo: (() => unknown)[] = [];
    const apply = (mod: any) => {
        for (const [holder, name] of [[mod, "findCodedLinks"], [mod, "findCodedLink"], [mod, "default"], [mod?.default, "findCodedLinks"], [mod?.default, "findCodedLink"]] as [any, string][]) {
            if (typeof holder?.[name] !== "function") continue;
            undo.push(before(name, holder, (args: any[]) => {
                if (typeof args[0] === "string") args[0] = args[0].replace(LONG_INVITE, "https://celeste.gg/");
            }));
        }
        logger.log(`Celeste: ${undo.length} readers of links know the long invitation`);
    };
    try {
        const delay = CodedLinks[_patcherDelaySymbol];
        if (typeof delay === "function") delay(apply);
        else apply(CodedLinks);
    } catch (e) {
        logger.error("Celeste: the reader of links was not found", e);
    }
    return () => undo.forEach(u => u());
}
