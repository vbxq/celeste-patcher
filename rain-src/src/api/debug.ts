import { logger } from "@lib/utils/logger";
import { useThemes } from "@plugins/_core/painter/themes";
import { version } from "rain-build-info";
import { Platform, type PlatformConstants } from "react-native";

import { getLoaderName, getLoaderVersion } from "./native/loader";
import { NativeClientInfoModule, NativeDeviceModule } from "./native/modules";
import { after } from "./patcher";
import { settings } from "./settings";

export interface RNConstants extends PlatformConstants {
    // Android
    Version: number;
    Release: string;
    Serial: string;
    Fingerprint: string;
    Model: string;
    Brand: string;
    Manufacturer: string;
    ServerHost?: string;

    // iOS
    forceTouchAvailable: boolean;
    interfaceIdiom: string;
    osVersion: string;
    systemName: string;
}

/**
 * @internal
 */
export function patchLogHook() {
    return after("nativeLoggingHook", globalThis, args => {
        logger.log(args[0]);
    });
}

/** @internal */
export const versionHash = version;

export function getDebugInfo() {
    const hermesProps = window.HermesInternal.getRuntimeProperties();
    const hermesVer = hermesProps["OSS Release Version"];
    const padding = "for RN ";
    const PlatformConstants = Platform.constants as RNConstants;
    const rnVer = PlatformConstants.reactNativeVersion;

    return {
        rain: {
            version: versionHash,
            loader: {
                name: getLoaderName(),
                version: getLoaderVersion()
            }
        },

        discord: {
            version: NativeClientInfoModule.getConstants().Version,
            build: NativeClientInfoModule.getConstants().Build,
        },
        react: {
            version: React.version,
            nativeVersion: hermesVer.startsWith(padding) ? hermesVer.substring(padding.length) : `${rnVer.major}.${rnVer.minor}.${rnVer.patch}`,
        },
        hermes: {
            version: hermesVer,
            buildType: hermesProps.Build,
            bytecodeVersion: hermesProps["Bytecode Version"],
        },
        ...Platform.select({
            android: { os: { name: "Android", version: PlatformConstants.Release, sdk: PlatformConstants.Version } },
            ios: { os: { name: PlatformConstants.systemName, version: PlatformConstants.osVersion } }
        })!,
        ...Platform.select({
            android: { device: { manufacturer: PlatformConstants.Manufacturer, brand: PlatformConstants.Brand, model: PlatformConstants.Model, codename: NativeDeviceModule.device } },
            ios: { device: { manufacturer: NativeDeviceModule.deviceManufacturer, brand: NativeDeviceModule.deviceBrand, model: NativeDeviceModule.deviceModel, codename: NativeDeviceModule.device } }
        })!
    };
}

export function hotReloadTheme() {
    let lastHash: string | null = null;

    const hashString = (str: string): string => {
        let hash = 0;
        for (let i = 0; i < str.length; i++) {
            hash = (Math.imul(31, hash) + str.charCodeAt(i)) | 0;
        }
        return hash.toString(16);
    };

    setInterval(async () => {
        const currentSettings = settings();
        if (!currentSettings.hotReloadThemeUrl) return;

        try {
            const response = await fetch(currentSettings.hotReloadThemeUrl, {
                cache: "no-store",
            });
            if (!response.ok) return;

            const text = await response.text();
            const hash = hashString(text);

            if (hash === lastHash) return;
            lastHash = hash;

            await useThemes.getState().hotFetchTheme(currentSettings.hotReloadThemeUrl, true);
        } catch {}
    }, 2000);
}

/**
 * @internal
 */
export function initThemeReload() {
    const currentSettings = settings();

    if (currentSettings.hotReloadTheme) {
        try {
            if (currentSettings.hotReloadThemeUrl) {
                hotReloadTheme();
            }
        } catch (e) {
            logger.error("Failed to run hotReloadThemes:", e);
        }
    }
}
