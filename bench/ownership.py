import collections
import pathlib
import sys

BOUNDED, ACCUMULATING, ESCAPING = 1, 2, 4
CLASSES = ["flat", "confined", "returned only", "region", "acyclic type", "escaping"]
FIELDS = ["id", "confined", "returned", "carried", "outcomes", "kind", "type", "size", "value", "identity", "leaked", "acyclic", "shared", "function", "position"]


def counts(path):
    rows = [line.split("\t") for line in pathlib.Path(path).read_text(errors="replace").split("\n")]
    total = next(int(row[2]) for row in rows if row[0] == "allocated")
    return total, {int(row[1]): (int(row[-2]), int(row[-1])) for row in rows if row[0] == "count"}


def sites(path):
    for line in pathlib.Path(path).read_text().split("\n"):
        row = line.split("\t")
        if row[0] != "site":
            continue
        site = dict(zip(FIELDS, row[1:]))
        for name in FIELDS:
            if site[name] in ("true", "false"):
                site[name] = site[name] == "true"
        site["id"], site["outcomes"] = int(site["id"]), int(site["outcomes"])
        yield site


def placement(site):
    if site["value"] and not site["identity"] and not site["leaked"]:
        return "flat"
    if site["confined"] and not site["carried"]:
        return "confined"
    if site["outcomes"] == BOUNDED:
        return "returned only" if site["returned"] else "region"
    return "acyclic type" if site["acyclic"] else "escaping"


def main():
    survey, start, end = sys.argv[1:4]
    (total_before, before), (total_after, after) = counts(start), counts(end)
    total = total_after - total_before
    groups, tables, lines = collections.Counter(), collections.defaultdict(collections.Counter), []
    for site in sites(survey):
        first, last = before.get(site["id"], (0, 0)), after.get(site["id"], (0, 0))
        size = last[1] - first[1]
        name = placement(site)
        if last[0] and not site["outcomes"]:
            groups["reached although the flow says it is dead"] += size
        groups["sites"] += size
        groups[name] += size
        tables["kind"][site["kind"]] += size
        tables["kind and class"][site["kind"] + ", " + name] += size
        if not site["outcomes"] & ESCAPING or not site["shared"]:
            groups["confined to one thread"] += size
        if not site["outcomes"] & ESCAPING:
            groups["never escapes in every call"] += size
        if site["outcomes"] & (BOUNDED | ACCUMULATING):
            groups["never escapes in some call"] += size
        if site["kind"] == "CLASS" and site["value"]:
            groups["value-like classes"] += size
            groups["value-like classes, identity unused"] += 0 if site["identity"] else size
            tables["value-like classes with used identity"][site["type"]] += size if site["identity"] else 0
        lines.append((size, last[0] - first[0], name, site))
    print(f"allocated {total}")
    print(f"without a site {total - groups['sites']} {(total - groups['sites']) / total:.1%}")
    for name, size in groups.items():
        print(f"{name:55} {size:14} {size / total:7.1%}")
    likes = groups["value-like classes"]
    print(f"share of value-like classes whose identity is unused {groups['value-like classes, identity unused'] / max(likes, 1):.1%}")
    print(f"provable {sum(groups[name] for name in CLASSES[:4]) / total:.1%}")
    for title, table in tables.items():
        print(f"\n{title}")
        for name, size in table.most_common(20):
            print(f"{name:55} {size:14} {size / total:7.1%}")
    print()
    for size, count, name, site in sorted(lines, key=lambda line: -line[0])[:int(sys.argv[4]) if len(sys.argv) > 4 else 25]:
        position = site["position"].rsplit("/", 1)[-1]
        print(f"{size / total:6.1%} {count:9} {name:14} {site['outcomes']} {site['identity']!s:5} {site['leaked']!s:5} {site['kind']} {site['type']} {site['function']} {position}")


main()
