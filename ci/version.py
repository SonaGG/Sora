import argparse
import os
import pathlib
import re
import subprocess

FIRST = (0, 1, 0)
SUBJECT = re.compile(r"^(?P<kind>[a-z]+)(\((?P<scope>[^)]*)\))?(?P<breaking>!)?: (?P<text>.+)$")
FOOTER = re.compile(r"^BREAKING[ -]CHANGE: ", re.MULTILINE)
SECTIONS = {"breaking": "Breaking changes", "feat": "Features", "fix": "Fixes", "perf": "Performance"}


def git(*arguments):
    return subprocess.run(["git", *arguments], check=True, capture_output=True, text=True, encoding="utf-8").stdout


def parse(message):
    match = SUBJECT.match(message.split("\n", 1)[0])
    if not match:
        return None
    kind = "breaking" if match["breaking"] or FOOTER.search(message) else match["kind"]
    if kind not in SECTIONS:
        return None
    return kind, f"**{match['scope']}:** {match['text']}" if match["scope"] else match["text"]


def bump(previous, changes):
    kinds = {kind for kind, _ in changes}
    if not kinds:
        return None
    if previous is None:
        return FIRST
    major, minor, patch = previous
    if "breaking" in kinds and major > 0:
        return major + 1, 0, 0
    if kinds & {"breaking", "feat"}:
        return major, minor + 1, 0
    return major, minor, patch + 1


def notes(previous, changes):
    if previous is None:
        return "First release.\n"
    lines = []
    for kind, title in SECTIONS.items():
        texts = [text for changed, text in changes if changed == kind]
        if texts:
            lines += [f"## {title}", "", *(f"- {text}" for text in texts), ""]
    return "\n".join(lines)


def tagged_versions(*arguments):
    tags = git("tag", "--list", "v*", *arguments).split()
    return [tuple(map(int, tag[1:].split("."))) for tag in tags if re.fullmatch(r"v\d+\.\d+\.\d+", tag)]


def label(version, snapshot):
    return ".".join(map(str, version)) + ("-SNAPSHOT" if snapshot else "")


def plan(commit, snapshot=False):
    released = max(tagged_versions(), default=None)
    previous = max(tagged_versions("--merged", commit), default=None)
    if released != previous:
        return None, "", f"v{'.'.join(map(str, released))} was released from a newer commit"
    scope = commit if previous is None else f"v{'.'.join(map(str, previous))}..{commit}"
    messages = git("log", "--no-merges", "--format=%B%x00", scope).split("\0")
    changes = [change for change in map(parse, (message.strip() for message in messages)) if change]
    version = bump(previous, changes or [("fix", "")] if snapshot else changes)
    return version, notes(previous, changes), "" if version else "no commit since the last release changes the product"


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--commit", default="HEAD")
    parser.add_argument("--notes", type=pathlib.Path, required=True)
    parser.add_argument("--snapshot", action="store_true")
    options = parser.parse_args()
    version, text, reason = plan(options.commit, options.snapshot)
    name = label(version, options.snapshot) if version else ""
    options.notes.write_text(text, encoding="utf-8")
    print(f"Next version: {name}" if name else f"::notice::Nothing to release: {reason}")
    if output := os.environ.get("GITHUB_OUTPUT"):
        with open(output, "a", encoding="utf-8") as file:
            file.write(f"version={name}\n")


if __name__ == "__main__":
    main()
