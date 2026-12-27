import { _patcherDelaySymbol, instead } from "@api/patcher";
import { logger } from "@lib/utils/logger";
import { createSimpleFilter } from "@metro/factories";
import { createLazyModule } from "@metro/lazy";

const GatewaySocket = createLazyModule(createSimpleFilter(
    m => typeof m?.prototype?._doIdentify === "function" || typeof m?.default?.prototype?._doIdentify === "function",
    "celeste.gatewaySocket"
));

// with nobody signed in the app still opens a gateway connection; at the second one it finds no token, takes that for a refused one
// (4004) and empties the sign-in page under the hand of whoever is typing. Without a token there is nothing to refuse.
export default function keepWelcomePage() {
    let unpatch: () => unknown = () => { };
    const apply = (mod: any) => {
        try {
            const cls = typeof mod?.prototype?._doIdentify === "function" ? mod : mod.default;
            unpatch = instead("_handleClose", cls.prototype, function (this: any, args: any[], orig: Function) {
                if (args[1] === 4004 && String(args[2]).startsWith("No connection info")) return logger.log("Celeste: nobody is signed in yet, the page stays");
                return orig.apply(this, args);
            });
            logger.log("Celeste: the sign-in page is kept");
        } catch (e) {
            logger.error("Celeste: the sign-in page is not kept", e);
        }
    };
    try {
        const delay = GatewaySocket[_patcherDelaySymbol];
        if (typeof delay === "function") delay(apply);
        else apply(GatewaySocket);
    } catch (e) {
        logger.error("Celeste: the gateway's connection was not found", e);
    }
    return () => unpatch();
}
