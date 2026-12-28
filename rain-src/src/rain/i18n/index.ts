import { logger } from "@lib/utils/logger";
import { FluxDispatcher } from "@metro/common";
import { findByNameLazy, findByStoreName } from "@metro/wrappers";
import { PrimitiveType } from "intl-messageformat";

import langDefault from "./default.json";
import langFr from "./fr.json";

const IntlMessageFormat = findByNameLazy(
    "MessageFormat",
) as typeof import("intl-messageformat").default;

type I18nKey = keyof typeof langDefault;

let _currentLocale: string | null = null;
let _lastSetLocale: string | null = null;

export const Strings = new Proxy(
    {},
    {
        get: (_t, prop: keyof typeof langDefault) => {
            return (_currentLocale && LANGUAGES[_currentLocale]?.[prop]) || langDefault[prop];
        },
    },
) as Record<I18nKey, string>;

// the texts come with the script, a language that is not here reads the english ones
const LANGUAGES: Record<string, Partial<typeof langDefault>> = { en: langDefault, fr: langFr };

function setLocale(locale: string) {
    _lastSetLocale = locale;
    _currentLocale = locale.toLowerCase().split("-")[0];
}

export function initFetchI18nStrings() {
    let attempts = 0;
    const checkAndFetch = () => {
        attempts++;

        try {
            const LocaleStore = findByStoreName("LocaleStore");
            logger.log("[i18n] Attempt", attempts, "- LocaleStore:", !!LocaleStore);

            // debug log whats in localestore
            // if (LocaleStore) {
            //     logger.log("[i18n] LocaleStore on attempt", attempts, ":", LocaleStore);
            // }

            if (!LocaleStore) {
                logger.log("[i18n] LocaleStore not found yet");
                return false;
            }

            if (LocaleStore?._isInitialized !== true) {
                logger.log("[i18n] LocaleStore not initialized yet");
                return false;
            }

            const locale = LocaleStore.locale;

            if (locale) {
                logger.log("[i18n] Using LocaleStore:", locale);
                setLocale(locale);
                return true;
            }

            // return false;

        } catch (e) {
            logger.log("[i18n] Error:", e);
        }
        return false;
    };

    const tryTimes = () => {
        if (checkAndFetch()) return;
        if (attempts < 15) {
            setTimeout(tryTimes, 500);
        }
    };

    tryTimes();

    const cb = (e: any) => {
        // skip if the event is still loading or no locale data yet
        if (e?.settings?.changes?.loading) {
            logger.log("[i18n] Settings loading, skipping...");
            return;
        }

        const locale = e?.settings?.changes?.protoToSave?.localization?.locale?.value;
        logger.log("[i18n] Locale changed:", locale);
        if (locale) {
            logger.log("[i18n] Found locale in event:", locale);
            setLocale(locale);
        }
    };

    FluxDispatcher.subscribe("USER_SETTINGS_PROTO_UPDATE_EDIT_INFO", cb);

    return () => {
        FluxDispatcher.unsubscribe("USER_SETTINGS_PROTO_UPDATE_EDIT_INFO", cb);
    };
}
type FormatStringRet<T> = T extends PrimitiveType
  ? string
  : string | T | (string | T)[];

export function formatString<T = void>(
    key: I18nKey,
    val: Record<string, T>,
): FormatStringRet<T> {
    const str = Strings[key];
    // @ts-ignore
    return new IntlMessageFormat(str).format(val);
}
