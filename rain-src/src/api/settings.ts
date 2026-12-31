import { create } from "zustand";
import { createJSONStorage, persist } from "zustand/middleware";

import { createFileStorage } from "./storage";

export interface Settings {
  debuggerUrl: string;
  devToolsUrl: string;
  hotReloadThemeUrl: string;
  developerSettings: boolean;
  autoDebugger: boolean;
  autoDevTools: boolean;
  hotReloadTheme: boolean;
  safeMode?: boolean;
  settingsPosition: string;
  pluginCard: {
    showInfoButton: boolean;
    openOnPress: boolean;
  };
  compactMode: boolean;
  assetBrowser: {
    enabledFilters: Record<string, boolean>;
  };
  pinnedPlugins: string[];
  experimentsConfirmed?: boolean;
  appUpdateSaid?: string;
  appUpdateSaidAt?: number;
}

interface SettingsStore extends Settings {
  updateSettings: (settings: Partial<Settings>) => void;
  togglePinnedPlugin: (id: string) => void;
}

export const useSettings = create<SettingsStore>()(
    persist(
        set => ({
            debuggerUrl: "",
            devToolsUrl: "",
            hotReloadThemeUrl: "",
            developerSettings: false,
            autoDebugger: false,
            autoDevTools: false,
            hotReloadTheme: false,
            safeMode: false,
            settingsPosition: "TOP",
            compactMode: false,
            pluginCard: {
                showInfoButton: false,
                openOnPress: true,
            },
            assetBrowser: {
                enabledFilters: {
                    png: true,
                    jpg: true,
                    jpeg: true,
                    svg: true,
                    gif: true,
                    json: false,
                    jsona: false,
                    lottie: false,
                }
            },
            pinnedPlugins: [], // Initialize empty
            experimentsConfirmed: false,
            updateSettings: newSettings => set(state => ({ ...state, ...newSettings })),
            togglePinnedPlugin: id => set(state => {
                const pinned = state.pinnedPlugins || [];
                if (pinned.includes(id)) {
                    return { pinnedPlugins: pinned.filter(p => p !== id) };
                } else {
                    return { pinnedPlugins: [...pinned, id] };
                }
            }),
        }),
        {
            name: "rain-settings",
            storage: createJSONStorage(() => createFileStorage("rain/RAIN_SETTINGS")),
        }
    )
);

export const settings = () => useSettings.getState();

export const useAssetBrowserSettings = () => {
    const settings = useSettings(state => state.assetBrowser);
    const updateSettings = useSettings(state => state.updateSettings);

    return {
        enabledFilters: settings.enabledFilters,
        updateSettings: (newSettings: { enabledFilters?: Record<string, boolean> }) => {
            updateSettings({ assetBrowser: { ...settings, ...newSettings } });
        }
    };
};
