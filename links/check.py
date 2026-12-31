#!/usr/bin/env python3
"""Holds links/links.json against what the site and the server really serve: every first word they answer at must be named there, or a page
would be taken for an invitation. usage: check.py [write]
UG2_CLIENT and UNDERGROUND: the checkouts of the web client and of the server; SITE: the address whose front pages are asked. `write` adds what lacks."""
import json
import os
import pathlib
import re
import sys
import urllib.request

LIST = pathlib.Path(__file__).with_name("links.json")
CLIENT = pathlib.Path(os.environ.get("UG2_CLIENT", "~/sources/ug2-client")).expanduser()
SERVER = pathlib.Path(os.environ.get("UNDERGROUND", "~/underground")).expanduser()
SITE = os.environ.get("SITE", "https://celeste.gg")


def found(what, words, least):
    """a source that changed its shape is not a source that serves nothing"""
    words = {w.lower() for w in words if w and not w.startswith(("{", "@"))}
    assert len(words) >= least, f"{what}: {len(words)} words read where {least} are expected, this script reads it wrong: {sorted(words)}"
    return words


def served():
    routes = (CLIENT / "src/server/routes.rs").read_text()
    table = lambda text, name: re.findall(r'"([^"]+)"', re.search(rf"const {name}: &\[&str\] = &\[(.*?)\];", text, re.S).group(1))
    yield "the application's own pages", found("SPA_ROUTE_SEGMENTS", table(routes, "SPA_ROUTE_SEGMENTS"), 50)
    yield "the web client's own pages", found("OWN_PAGES", table(routes, "OWN_PAGES"), 10)
    outer = routes[routes.index('.route("/", get'):]
    ours = [line for line in (CLIENT / "src/server/pages.txt").read_text().splitlines() if not line.startswith("#")]
    yield "the addresses of the site, those to come too", found("pages.txt", ours, 100)
    yield "the web client's roads", found("routes.rs", (m.split("/")[1] for m in re.findall(r'\.(?:route|nest)\(\s*"(/[^"]*)"', outer)), 15)
    yield "what the front page may not take", found("front.rs", table((CLIENT / "src/server/front.rs").read_text(), "TAKEN"), 5)
    entrance = (SERVER / "deploy/nginx/celeste.conf").read_text().split("alpha-client.celeste.gg")[0]
    roads = re.findall(r"location (?:= |~\*? |\^~ )?(\S+)", entrance)
    yield "the entrance", found("celeste.conf", (w for r in roads if not r.startswith("@") for w in re.match(r"\^?/\(?([^/)\s]*)", r).group(1).replace("\\", "").split("|")), 6)
    mails = "".join(p.read_text() for d in ("crates/ug-email/src", "services/api-accounts/src") for p in sorted((SERVER / d).rglob("*.rs")))
    links = re.findall(r'(?:token_link|page_link)\([^"]*?,\s*"([a-z-]+)"', mails) + re.findall(r'format!\("\{[^}"]*\}/([a-z-]+)/\{', (SERVER / "crates/ug-email/src/lib.rs").read_text())
    yield "the mails", found("the links of the mails", links, 4)
    ask = urllib.request.Request(f"{SITE}/site/build.json", headers={"User-Agent": "celeste-links-check"})
    front = json.load(urllib.request.urlopen(ask, timeout=20))
    yield "the front pages", found("site/build.json", (at.split("/")[1] for at in [*front["files"], *front["moved"]] if at.count("/") > 1 or "." not in at), 30)


def main():
    held = json.loads(LIST.read_text())
    words = set(held["pages"]) | {p.split("/")[0] for p in held["app"]}
    lacks = {}
    for where, there in served():
        for word in sorted(there - words):
            lacks.setdefault(word, where)
    twice = sorted(set(held["pages"]) & {p.split("/")[0] for p in held["app"]})
    if sys.argv[1:] == ["write"]:
        held["pages"] = sorted((set(held["pages"]) | set(lacks)) - set(twice))
        LIST.write_text(json.dumps(held, indent=4) + "\n")
        print(f"{len(lacks)} written, {len(held['pages'])} pages")
        return 0
    for word, where in lacks.items():
        print(f"LACKS {word}: {where} serve it, and the app would take celeste.gg/{word} for an invitation")
    for word in twice:
        print(f"TWICE {word}: a page and a place of the app")
    print(f"{len(words)} words, {len(lacks)} lack")
    return 1 if lacks or twice else 0


if __name__ == "__main__":
    sys.exit(main())
