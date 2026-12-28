import { findAssetId } from "@api/assets";
import { getDebugInfo } from "@api/debug";
import { BundleUpdaterManager } from "@api/native/modules";
import { useSettings } from "@api/settings";
import { openAlert } from "@api/ui/alerts";
import { Strings } from "@i18n";
import { NavigationNative } from "@metro/common";
import { AlertActionButton, AlertActions, AlertModal, Stack, TableRow, TableRowGroup, TableSwitchRow } from "@metro/common/components";
import { Linking, ScrollView } from "react-native";

import About from "./About";
import Developers from "./Developers";

async function disableDevOnlyPlugins() {
    const { pluginInstances, usePluginSettings, stopPlugin } = await import("@plugins");
    const settings = usePluginSettings.getState().settings;
    const devOnlyPlugins = [...pluginInstances.entries()]
        .filter(([id, plugin]) => plugin.devOnly && settings[id]?.enabled)
        .map(([id]) => id);

    for (const id of devOnlyPlugins) {
        try {
            await stopPlugin(id);
        } catch (e) {
        }
    }
}

export default function General() {
    const debugInfo = getDebugInfo();
    const navigation = NavigationNative.useNavigation();

    let easterEggTaps = 0;

    const { developerSettings, safeMode, updateSettings } = useSettings();

    return (
        <ScrollView style={{ flex: 1 }} contentContainerStyle={{ paddingBottom: 38 }}>
            <Stack style={{ paddingVertical: 24, paddingHorizontal: 12 }} spacing={24}>
                <TableRowGroup title={Strings.INFO}>
                    <TableRow
                        label={Strings.RAIN}
                        icon={<TableRow.Icon source={findAssetId("Discord")!} />}
                        trailing={<TableRow.TrailingText text={debugInfo.rain.version} />}
                        onPress={() => {
                            easterEggTaps += 1;
                            if (easterEggTaps >= 10) {
                                Linking.openURL("https://www.youtube.com/watch?v=9FjGP4t2zKY");
                            }
                        }}
                    />
                    <TableRow
                        label={Strings.DISCORD}
                        icon={<TableRow.Icon source={findAssetId("MobilePhoneIcon")!} />}
                        trailing={<TableRow.TrailingText text={`${debugInfo.discord.version} (${debugInfo.discord.build})`} />}
                    />
                    <TableRow
                        arrow
                        label={Strings.ABOUT}
                        icon={<TableRow.Icon source={findAssetId("CircleInformationIcon-primary")!} />}
                        onPress={() => navigation.push("RAIN_CUSTOM_PAGE", {
                            title: Strings.ABOUT,
                            render: () => <About />,
                        })}
                    />
                </TableRowGroup>
                <TableRowGroup title={Strings.SETTINGS}>
                    <TableRow
                        label={Strings.RELOAD_APP}
                        icon={<TableRow.Icon source={findAssetId("RetryIcon")!} />}
                        onPress={() => BundleUpdaterManager.reload()}
                    />
                    <TableSwitchRow
                        label={Strings.SAFE_MODE}
                        icon={<TableRow.Icon source={findAssetId("ShieldIcon")!} />}
                        // @ts-expect-error
                        value={safeMode}
                        onValueChange={(v: boolean) => {
                            updateSettings({ safeMode: v });
                            openAlert(
                                "rain-reload-safe-mode",
                                <AlertModal
                                    title={Strings.RELOAD_DISCORD}
                                    content={Strings.SAFE_MODE_REQUIRES_RELOAD}
                                    actions={<AlertActions>
                                        <AlertActionButton
                                            text={Strings.RELOAD}
                                            variant="destructive"
                                            onPress={() => BundleUpdaterManager.reload()}
                                        />
                                        <AlertActionButton text={Strings.LATER} variant="secondary" />
                                    </AlertActions>}
                                />
                            );
                        }}
                    />
                    <TableSwitchRow
                        label={Strings.DEVELOPER_SETTINGS}
                        icon={<TableRow.Icon source={findAssetId("WrenchIcon")!} />}
                        value={developerSettings}
                        onValueChange={async (v: boolean) => {
                            if (!v) {
                                await disableDevOnlyPlugins();
                            }
                            updateSettings({ developerSettings: v });
                        }}
                    />
                </TableRowGroup>
                <TableRowGroup title={Strings.RAIN_LINKS}>
                    <TableRow
                        arrow={true}
                        label={Strings.DEVELOPERS}
                        icon={<TableRow.Icon source={findAssetId("CircleInformationIcon-primary")!} />}
                        onPress={() => navigation.push("RAIN_CUSTOM_PAGE", {
                            title: Strings.DEVELOPERS,
                            render: () => <Developers />,
                        })}
                    />
                </TableRowGroup>
            </Stack>
        </ScrollView>
    );
}
