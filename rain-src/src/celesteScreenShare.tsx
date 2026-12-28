import { instead } from "@api/patcher";
import { openAlert } from "@api/ui/alerts";
import { logger } from "@lib/utils/logger";
import { AlertActionButton, AlertActions, AlertModal } from "@metro/common/components";
import { NativeModules, Platform } from "react-native";

// ios shares a screen through an extension of the app, and celeste for the iphone is built without them: apple's list
// would open with only the photos in it, and nothing would ever start
export default function tellNoScreenShare() {
    if (Platform.OS !== "ios") return () => { };
    try {
        return instead("showPicker", NativeModules.BroadcastUploadManager, () => {
            openAlert("celeste-no-screen-share", <AlertModal
                title="Not on the iPhone"
                content="Celeste for the iPhone cannot share your screen. Your camera can be seen, and you can watch what others share."
                actions={<AlertActions><AlertActionButton text="Okay" variant="primary" /></AlertActions>}
            />);
        });
    } catch (e) {
        logger.error("Celeste: the button that shares the screen still opens Apple's list", e);
        return () => { };
    }
}
