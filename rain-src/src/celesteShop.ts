import { after, instead } from "@api/patcher";
import { logger } from "@lib/utils/logger";
import { createSimpleFilter } from "@metro/factories";
import { createLazyModule } from "@metro/lazy";

import { whenThere } from "./celesteLinks";

const GoogleBilling = createLazyModule(createSimpleFilter(m => typeof m?.isGooglePlayBillingSupported === "function", "celeste.googleBilling"));

const isCollection = (c: any) => typeof c?.fromStorefrontCollectionRecord === "function" && typeof c.fromServer === "function";
const Collections = createLazyModule(createSimpleFilter(m => isCollection(m) || isCollection(m?.default), "celeste.shopCollections"));

export default function patchCelesteShop() {
    const undo: (() => unknown)[] = [];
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
