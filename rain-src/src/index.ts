import { initFetchI18nStrings } from "@i18n";
import { initEagerPlugins, initPlugins } from "@plugins/index";

import { initDebugger, patchLogHook } from "./api/debug";
import { injectFluxInterceptor } from "./api/flux";
import { patchJsx } from "./api/react/jsx";
import * as lib from "./lib";
import patchDaveDowngrade from "./celesteDave";
import hideEmptyPages from "./celesteHidden";
import patchCelesteLinks from "./celesteLinks";
import tellNoScreenShare from "./celesteScreenShare";
import patchCelesteShop from "./celesteShop";
import dropHalfMessages from "./celesteStored";
import tellOldApp from "./celesteUpdate";
import keepWelcomePage from "./celesteWelcome";

export default async () => {
    const critical = await Promise.all([
        patchDaveDowngrade(),
        tellNoScreenShare(),
        patchCelesteLinks(),
        patchCelesteShop(),
        hideEmptyPages(),
        keepWelcomePage(),
        patchLogHook(),
        patchJsx(),
        injectFluxInterceptor(),
        dropHalfMessages(),
    ]);

    const core = await Promise.all([
        initEagerPlugins(),
        initFetchI18nStrings(),
    ]);

    critical.forEach(f => { if (f !== undefined) lib.unload.push(f); });
    core.forEach(f => { if (f !== undefined) lib.unload.push(f); });

    window.rain = lib;

    initDebugger();

    tellOldApp();
};

export { initPlugins };
