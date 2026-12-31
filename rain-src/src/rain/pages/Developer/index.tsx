import { findAssetId } from "@api/assets";
import { hotReloadTheme } from "@api/debug";
import { useSettings } from "@api/settings";
import { ErrorBoundary } from "@api/ui/components";
import { Strings } from "@i18n";
import { NavigationNative } from "@metro/common";
import { Stack, TableRow, TableRowGroup, TableSwitchRow, TextInput } from "@metro/common/components";
import { findByProps } from "@metro/wrappers";
import { ScrollView } from "react-native";

import AssetBrowser from "./AssetBrowser";

// todo: reimplement react devtools
export default function Developer() {
    const settings = useSettings();

    const navigation = NavigationNative.useNavigation();

    const showSimpleActionSheet = findByProps("showSimpleActionSheet")?.showSimpleActionSheet;
    const hideActionSheet = findByProps("openLazy", "hideActionSheet")?.hideActionSheet;

    return (
        <ErrorBoundary>
            <ScrollView style={{ flex: 1 }} contentContainerStyle={{ paddingBottom: 38 }}>
                <Stack style={{ paddingVertical: 24, paddingHorizontal: 12 }} spacing={24}>

                    <TableRowGroup title={Strings.HOT_RELOAD_THEME}>
                        <TextInput
                            defaultValue={settings.hotReloadThemeUrl}
                            size="md"
                            placeholder="http://localhost:4040/theme.json"
                            onChange={(v: string) =>
                                settings.updateSettings({ hotReloadThemeUrl: v })
                            }
                        />
                        <Stack style={{ marginTop: 4, borderTopLeftRadius: 16, borderTopRightRadius: 16, overflow: "hidden" }}>
                            <TableSwitchRow
                                label={Strings.HOT_RELOAD_THEME}
                                subLabel={Strings.HOT_RELOAD_THEME_DESC}
                                icon={<TableRow.Icon source={findAssetId("PaintPaletteIcon")} />}
                                value={settings.hotReloadTheme}
                                onValueChange={(v: boolean) =>
                                    settings.updateSettings({ hotReloadTheme: v })
                                }
                            />
                        </Stack>
                        <TableRow
                            label={Strings.CONNECT_TO_HOT_RELOAD_THEME}
                            icon={<TableRow.Icon source={findAssetId("PaintPaletteIcon")} />}
                            onPress={async () => {
                                hotReloadTheme();
                            }}
                        />
                    </TableRowGroup>

                    <TableRowGroup title={Strings.OTHER}>
                        <TableRow
                            arrow
                            label={Strings.ASSET_BROWSER}
                            icon={<TableRow.Icon source={findAssetId("ImageIcon")} />}
                            onPress={() => navigation.push("RAIN_CUSTOM_PAGE", { render: () => <AssetBrowser /> })}
                        />
                        <TableRow
                            arrow
                            label={Strings.ERROR_BOUNDARY_TOOLS_LABEL}
                            icon={<TableRow.Icon source={findAssetId("ic_warning_24px")} />}
                            onPress={() => showSimpleActionSheet({
                                key: "ErrorBoundaryTools",
                                header: {
                                    title: Strings.ERROR_BOUNDARY_QUESTION,
                                    icon: <TableRow.Icon style={{ marginRight: 8 }} source={findAssetId("ic_warning_24px")} />,
                                    onClose: () => hideActionSheet(),
                                },
                                options: [
                                    // @ts-expect-error this needs to be an error so it crashes duh
                                    { label: Strings.RAIN, onPress: () => navigation.push("RAIN_CUSTOM_PAGE", { render: () => <undefined /> }) },
                                    { label: Strings.DISCORD, isDestructive: true, onPress: () => navigation.push("RAIN_CUSTOM_PAGE", { noErrorBoundary: true }) },
                                ],
                            })}
                        />
                    </TableRowGroup>
                </Stack>
            </ScrollView>
        </ErrorBoundary>
    );
}
