#!/usr/bin/env python3
"""Convert downloaded Tarkastus Site manual HTML into the app's offline text assets."""
import argparse
import json
from html.parser import HTMLParser
from pathlib import Path

LANGUAGES = "bg cs da de el en es et fi fr hr hu is it lt lv nb pl pt ro ru sk sl sv uk".split()
CHAPTERS = "start profile calendar diary time plan cost stock safety pdf backup drive account".split()


class GuideParser(HTMLParser):
    def __init__(self):
        super().__init__(convert_charrefs=True)
        self.document = {"chapters": []}
        self.chapter = None
        self.hero = False
        self.capture = None
        self.parts = []

    def handle_starttag(self, tag, attrs):
        attrs = dict(attrs)
        cls = attrs.get("class", "").split()
        if tag == "section":
            if "guide-chapter" in cls:
                self.chapter = {"id": attrs["id"], "body": []}
            self.hero = "guide-hero" in cls
        key = None
        if tag == "h1" and self.hero:
            key = "title"
        elif tag == "p" and self.hero and "intro" not in self.document and "guide-eyebrow" not in cls:
            key = "intro"
        elif tag == "h2" and attrs.get("id") == "toc-heading":
            key = "contents"
        elif self.chapter and tag in ("p", "li", "h2"):
            key = "heading" if tag == "h2" else "body"
        if key and self.capture is None:
            self.capture = (tag, key)
            self.parts = []

    def handle_data(self, data):
        if self.capture:
            self.parts.append(data)

    def handle_endtag(self, tag):
        if self.capture and self.capture[0] == tag:
            key = self.capture[1]
            value = " ".join("".join(self.parts).split())
            if key == "body":
                self.chapter["body"].append(value)
            elif key == "heading":
                self.chapter[key] = value
            else:
                self.document[key] = value
            self.capture = None
        if tag == "section":
            if self.chapter:
                self.document["chapters"].append(self.chapter)
                self.chapter = None
            self.hero = False


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("html_directory", type=Path, help="contains en.html, fi.html, etc.; use nb.html for the site's /no/")
    parser.add_argument("--out", type=Path, default=Path("app/src/main/assets/site_manual"))
    args = parser.parse_args()
    args.out.mkdir(parents=True, exist_ok=True)
    for lang in LANGUAGES:
        source = args.html_directory / (lang + ".html")
        guide = GuideParser()
        guide.feed(source.read_text(encoding="utf-8"))
        doc = guide.document
        assert all(doc.get(k) for k in ("title", "intro", "contents")), source
        assert [c["id"] for c in doc["chapters"]] == CHAPTERS, source
        for chapter in doc["chapters"]:
            assert chapter["heading"] and chapter["body"], (source, chapter["id"])
            if chapter["id"] in {"drive", "backup"}:
                # The app provides these chapters with its current, version-matched strings.
                del chapter["body"]
        path = args.out / (lang + ".json")
        path.write_text(json.dumps(doc, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")


if __name__ == "__main__":
    main()
