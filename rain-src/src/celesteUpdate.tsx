import { getLoaderVersion, isPyonLoader } from "@api/native/loader";
import { useSettings } from "@api/settings";
import { openAlert } from "@api/ui/alerts";
import { AlertActionButton, AlertActions, AlertModal } from "@metro/common/components";
import { Linking, Platform } from "react-native";

// CelesteXposed's versionName in the release this script goes out with
const NEWEST = "1.6.0";
const DAY = 86_400_000;

const older = (a: string, b: string) => {
    const [x, y] = [a, b].map(v => v.split(".").map(Number));
    const at = y.findIndex((n, i) => n !== (x[i] ?? 0));
    return at >= 0 && (x[at] ?? 0) < y[at];
};

// this script comes by itself at each start, the rest of the app only with CelesteManager, which up to 1.4.0 never says that there is a newer one
export default function tellOldApp() {
    const has = getLoaderVersion();
    if (Platform.OS !== "android" || !isPyonLoader() || !has || !older(has, NEWEST)) return;
    const tell = () => {
        const { appUpdateSaidAt = 0, updateSettings } = useSettings.getState();
        if (Date.now() - appUpdateSaidAt < DAY) return;
        updateSettings({ appUpdateSaidAt: Date.now() });
        openAlert("celeste-app-update", <AlertModal
            title="A new Celeste is out"
            content="Download the new CelesteManager, open it and press Reinstall. You stay signed in."
            actions={<AlertActions>
                <AlertActionButton text="Download" variant="primary" onPress={() => Linking.openURL("https://github.com/vbxq/celeste-patcher/releases/latest/download/CelesteManager.apk")} />
                <AlertActionButton text="Later" variant="secondary" />
            </AlertActions>}
        />);
    };
    if (useSettings.persist.hasHydrated()) tell();
    else useSettings.persist.onFinishHydration(tell);
}
