import { onJsxCreate } from "@api/react/jsx";
import { logger } from "@lib/utils/logger";
import { createSimpleFilter } from "@metro/factories";
import { createLazyModule } from "@metro/lazy";

import { whenThere } from "./celesteLinks";

const Platforms = createLazyModule(createSimpleFilter(m => Array.isArray(m?.SUPPORTED_SETTINGS_INTEGRATION_PLATFORMS), "celeste.integrationPlatforms"));

/** pages of a server's settings that have nothing behind them here, as the web client hides them */
export default function hideEmptyPages() {
    // nothing counts the figures of a server
    onJsxCreate("CommunitySection", (_, ret) => {
        ret.props = { ...ret.props, canViewGuildAnalytics: false };
        return ret;
    });
    // no account of Twitch or YouTube can be linked here; the page and its rows read the one list
    whenThere(Platforms, "the platforms a server links", mod => {
        mod.SUPPORTED_SETTINGS_INTEGRATION_PLATFORMS.length = 0;
        logger.log("Celeste: no platform is offered to a server");
    });
}
