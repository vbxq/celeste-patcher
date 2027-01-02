import { after } from "@api/patcher";
import { createSimpleFilter } from "@metro/factories";
import { createLazyModule } from "@metro/lazy";

import { whenThere } from "./celesteLinks";

const saysRights = (m: any) => typeof m?.getGuildPermissionProps === "function";
const Rights = createLazyModule(createSimpleFilter(m => saysRights(m) || saysRights(m?.default), "celeste.guildRights"));

// the phone has no page for the figures of a server, only a door to one of Discord's developers' site; ours are in the web client
export default function hideInsights() {
    const undo: (() => unknown)[] = [];
    whenThere(Rights, "who may open a server's figures", mod => {
        undo.push(after("getGuildPermissionProps", saysRights(mod) ? mod : mod.default, (_: any[], rights: any) => rights && { ...rights, canViewGuildAnalytics: false }));
    });
    return () => undo.forEach(u => u());
}
