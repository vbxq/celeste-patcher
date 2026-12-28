import { intercept } from "./api/flux";

const whole = (m: any) => !!m?.id;
// another version of the app may write its lists otherwise: what is not a list is left as it is
const keep = (list: any, good: (x: any) => boolean) => Array.isArray(list) ? list.filter(good) : list;

// until 28 December 2026 our notices left messages without an id in the phone's own store: drawn, such a row breaks the app, and
// one of them among others hides them all. The server's answer brings the message again.
const READERS: Record<string, (messages: any) => any> = {
    CACHE_LOADED: byChannel => Object.fromEntries(Object.entries(byChannel).map(([id, list]) => [id, keep(list, whole)])),
    LOCAL_MESSAGES_LOADED: list => keep(list, whole),
    MESSAGE_PREVIEWS_LOCALLY_LOADED: pairs => keep(pairs, pair => !Array.isArray(pair) || whole(pair[1])),
};

export default function dropHalfMessages() {
    return intercept(payload => {
        const read = payload.messages && READERS[payload.type];
        return read ? { messages: read(payload.messages) } : undefined;
    });
}
