import { getLoaderVersion, isPyonLoader } from "@api/native/loader";
import { NativeClientInfoModule } from "@api/native/modules";
import { useSettings } from "@api/settings";
import { openAlert } from "@api/ui/alerts";
import { logger } from "@lib/utils/logger";
import { AlertActionButton, AlertActions, AlertModal } from "@metro/common/components";
import { AppState, Linking, Platform } from "react-native";

// the app of the iphone keeps the script with the higher number, of the one it came with and the newest release's: raise it with each release
export const SCRIPT = "celeste-script:11";

// what the release this script goes out with holds: CelesteXposed's versionName, the VERSION of the iphone's app
const NEWEST = {
    android: {
        version: "1.7.2",
        // the installers before it put the newest CelesteXposed in the Discord they know
        discord: 359024,
        how: "Download the new CelesteManager, open it and press Update. You stay signed in.",
        where: "https://github.com/vbxq/celeste-patcher/releases/latest/download/CelesteManager.apk",
    },
    ios: {
        version: "1.2.0",
        discord: 0,
        how: "Install it over this one, the way you installed this one. You stay signed in.",
        where: "https://github.com/vbxq/celeste-ipa/releases/latest",
    },
};
const DAY = 86_400_000;

const older = (a: string, b: string) => {
    const [x, y] = [a, b].map(v => v.split(".").map(Number));
    const at = y.findIndex((n, i) => n !== (x[i] ?? 0));
    return at >= 0 && (x[at] ?? 0) < y[at];
};

// this script comes by itself at each start, the rest of the app only with CelesteManager, which up to 1.4.0 never says that there is a newer one
export default function tellOldApp() {
    const has = getLoaderVersion();
    logger.log(SCRIPT);
    const newest = NEWEST[Platform.OS as keyof typeof NEWEST];
    if (!newest || !isPyonLoader() || !has) return;
    if (!older(has, newest.version) && !(Number(NativeClientInfoModule.getConstants().Build) < newest.discord)) return;
    let open = false;
    const tell = () => {
        const { appUpdateSaid, appUpdateSaidAt = 0, updateSettings } = useSettings.getState();
        const since = Date.now() - appUpdateSaidAt;
        // a time to come was noted by a clock that has been put right since
        if (open || (appUpdateSaid === newest.version && since >= 0 && since < DAY)) return;
        open = true;
        openAlert("celeste-app-update", <AlertModal
            title="A new Celeste is out"
            content={newest.how}
            actions={<AlertActions>
                <AlertActionButton text="Download" variant="primary" onPress={() => Linking.openURL(newest.where)} />
                <AlertActionButton text="Later" variant="secondary" />
            </AlertActions>}
        />);
        // a start that ends at once has shown it to nobody
        setTimeout(() => {
            open = false;
            updateSettings({ appUpdateSaid: newest.version, appUpdateSaidAt: Date.now() });
        }, 5000);
    };
    const listen = () => {
        // a notice starts the app without a screen: what is told then is seen by nobody
        if (AppState.currentState === "active") tell();
        AppState.addEventListener("change", state => { if (state === "active") tell(); });
    };
    if (useSettings.persist.hasHydrated()) listen();
    else useSettings.persist.onFinishHydration(listen);
}
