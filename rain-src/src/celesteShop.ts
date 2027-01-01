import { after, instead } from "@api/patcher";
import { showToast } from "@api/ui/toasts";
import { Strings } from "@i18n";
import { logger } from "@lib/utils/logger";
import { createSimpleFilter } from "@metro/factories";
import { byTypeName } from "@metro/filters";
import { createLazyModule } from "@metro/lazy";

import { whenThere } from "./celesteLinks";

const GoogleBilling = createLazyModule(createSimpleFilter(m => typeof m?.isGooglePlayBillingSupported === "function", "celeste.googleBilling"));

const isCollection = (c: any) => typeof c?.fromStorefrontCollectionRecord === "function" && typeof c.fromServer === "function";
const Collections = createLazyModule(createSimpleFilter(m => isCollection(m) || isCollection(m?.default), "celeste.shopCollections"));

// the two windows with prices: the plans of Premium and of Boosts, and the presents
const WINDOWS = ["launchPremiumPlanSelect", "openGiftModal"].map(name =>
    [name, createLazyModule(createSimpleFilter(m => typeof m?.[name] === "function", `celeste.${name}`))] as const);
const Settings = createLazyModule(createSimpleFilter(m => typeof m?.toSettingListItems === "function", "celeste.settingsRows"));
const SEARCHED = ["toSettingListItems", "getScoredSettingListSearchResultItems"];
const PresentOrThread = createLazyModule(byTypeName("ChatInputActionButtonGiftOrThread"));

const hasPresents = (row: any) => row?.setting === "PREMIUM_GIFTING";

export default function patchCelesteShop() {
    const undo: (() => unknown)[] = [];
    for (const [name, module] of WINDOWS) {
        whenThere(module, name, mod => {
            undo.push(instead(name, mod, () => showToast(Strings.NOTHING_BOUGHT_HERE)));
            logger.log(`Celeste: ${name} opens nothing that is sold`);
        });
    }
    whenThere(Settings, "the rows of the settings", mod => {
        for (const key of SEARCHED) {
            if (typeof mod[key] === "function") undo.push(after(key, mod, (_: any[], rows: any) => Array.isArray(rows) && rows.some(hasPresents) ? rows.filter(row => !hasPresents(row)) : rows));
        }
        logger.log("Celeste: the presents have no row in the settings");
    });
    // beside the box one writes in: a present, or what begins a thread
    whenThere(PresentOrThread, "the button of a present", button => undo.push(instead("type", button, (args: any[], drawn: any) => {
        const tree = drawn(...args);
        return args[0]?.shouldShowThread ? tree : null;
    })));
    // nothing is sold by google here: the app hid every collection that google's store does not know, which is all of them
    whenThere(GoogleBilling, "google's billing", mod => {
        undo.push(instead("isGooglePlayBillingSupported", mod, () => false));
        logger.log("Celeste: the shop does not ask google");
    });
    // the app sends a collection that costs orbs only to the orbs page; all of ours do, and each has its own page
    whenThere(Collections, "the shop's collections", mod => {
        const record = isCollection(mod) ? mod : mod.default;
        for (const from of ["fromServer", "fromStorefrontCollectionRecord"]) {
            undo.push(after(from, record, (_: any[], made: any) => {
                if (made) made.isOrbsExclusive = false;
            }));
        }
        logger.log("Celeste: every collection of the shop has its page");
    });
    return () => undo.forEach(u => u());
}
