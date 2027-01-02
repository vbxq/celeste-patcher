import { after } from "@api/patcher";
import { logger } from "@lib/utils/logger";
import { createSimpleFilter } from "@metro/factories";
import { createLazyModule } from "@metro/lazy";

import { pictureOfActivity } from "./celesteAddresses";
import { whenThere } from "./celesteLinks";

const Assets = createLazyModule(createSimpleFilter(m => typeof m?.getAssetImage === "function" && typeof m.getAssetFromImageURL === "function", "celeste.activityAssets"));

// said here, where the app still knows whose path it is: once made, the address is the same as one somebody pasted from Discord
export default function patchCelesteActivities() {
    const undo: (() => unknown)[] = [];
    whenThere(Assets, "the pictures of activities", mod => {
        undo.push(after("getAssetImage", mod, ([, asset]: any[], made: any) => pictureOfActivity(asset, made)));
        logger.log("Celeste: the pictures of activities are ours");
    });
    return () => undo.forEach(u => u());
}
