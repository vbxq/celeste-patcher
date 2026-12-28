import { findAssetId } from "@api/assets";
import { lazyDestructure } from "@lib/utils/lazy";
import { toasts } from "@metro/common";
import { findByProps } from "@metro/wrappers";
import { Strings } from "@rain/i18n";
import { Image } from "react-native";

const { uuid4 } = lazyDestructure(() => findByProps("uuid4"));

// open(key, toast): with the toast alone, as it was before 354, the app's own screen breaks
export const showToast = (content: string, asset?: number) => toasts.open(`rain-toast-${uuid4()}`, {
    text: content,
    icon: asset ? () => <Image source={asset} style={{ width: 20, height: 20 }} /> : undefined,
});

showToast.showCopyToClipboard = (message = Strings.COPIED_TO_CLIPBOARD) => {
    showToast(message, findAssetId("toast_copy_link"));
};
