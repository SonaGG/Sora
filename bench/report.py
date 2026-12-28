import math
import pathlib
import statistics
import sys

PROGRAMS = ["sieve", "nbody", "matmul", "trees", "shapes"]
TOOLS = ["c2", "cpp", "rust", "native", "sora"]


def samples(directory, program, tool):
    lines = (directory / f"{program}.{tool}.samples").read_text().split("\n")
    rows = [line.split() for line in lines if line.strip()]
    return [int(row[0]) / 1e6 for row in rows], {row[1] for row in rows}


def interval(values):
    ordered = sorted(values)
    spread = 0.98 * math.sqrt(len(ordered))
    low = max(0, math.floor(len(ordered) / 2 - spread))
    high = min(len(ordered) - 1, math.ceil(len(ordered) / 2 + spread))
    return statistics.median(ordered), ordered[low], ordered[high]


def main():
    directory = pathlib.Path(sys.argv[1])
    print("| Program | " + " | ".join(TOOLS) + " |")
    print("|---" * (len(TOOLS) + 1) + "|")
    for program in PROGRAMS:
        cells, checksums = [], set()
        for tool in TOOLS:
            if not (directory / f"{program}.{tool}.samples").exists():
                cells.append("not yet")
                continue
            values, seen = samples(directory, program, tool)
            checksums |= seen
            cells.append("{:.2f} ({:.2f}-{:.2f})".format(*interval(values)))
        if len(checksums) != 1:
            sys.exit(f"{program}: checksums differ: {checksums}")
        print(f"| {program} | " + " | ".join(cells) + " |")


main()
