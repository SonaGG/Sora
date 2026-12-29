import argparse
import ctypes
import json
import statistics
import subprocess
from ctypes import wintypes

import toolchain

FRAMES = {"simulation": 1000, "raycasting": 2000, "rendering": 1000}
WARMUP = {"simulation": 200, "raycasting": 300, "rendering": 200}
TOOLS = ["sora", "stock", "jvm"]
TIMES = ["mean", "p50", "p95", "p99", "p999", "max"]


class MemoryCounters(ctypes.Structure):
    _fields_ = [("size", wintypes.DWORD), ("faults", wintypes.DWORD), ("peak", ctypes.c_size_t), ("rest", ctypes.c_size_t * 7)]


def usage(process):
    handle = wintypes.HANDLE(int(process._handle))
    counters = MemoryCounters(size=ctypes.sizeof(MemoryCounters))
    ctypes.windll.psapi.GetProcessMemoryInfo(handle, ctypes.byref(counters), counters.size)
    times = [ctypes.c_ulonglong() for _ in range(4)]
    ctypes.windll.kernel32.GetProcessTimes(handle, *map(ctypes.byref, times))
    return {"memory": counters.peak, "processor": (times[2].value + times[3].value) * 100}


def parse(output):
    result = {}
    for line in output.splitlines():
        name, _, rest = line.partition(" ")
        if name in ("frame", "whole", "cycles", "gc"):
            result[name] = {key: int(value) for key, value in (part.split("=") for part in rest.split())}
        elif name == "checksum":
            result[name] = rest.strip()
    return result


def measure(tool, program, window):
    command = toolchain.command(tool, program) + ([toolchain.OUTPUT] if program == "rendering" else [])
    command += [FRAMES[program], WARMUP[program]] + (["window"] if window and program == "rendering" else [])
    process = subprocess.Popen([str(part) for part in command], stdout=subprocess.PIPE, stderr=subprocess.STDOUT, text=True)
    output = process.stdout.read()
    if process.wait():
        raise SystemExit(f"{tool} {program} exited with {process.returncode}:\n{output[-2000:]}")
    return {**parse(output), **usage(process)}


def best_and_median(samples, scale):
    return f"{min(samples) / scale:.2f} / {statistics.median(samples) / scale:.2f}"


def middle(samples, scale):
    return f"{statistics.median(samples) / scale:.1f}"


def row(tool, program, rounds):
    frames = [best_and_median([entry["frame"][key] for entry in rounds], 1e6) for key in TIMES]
    rates = [f"{1e9 / statistics.median(entry[kind]['mean'] for entry in rounds):.0f}" for kind in ("frame", "whole")]
    cycles = [best_and_median([entry["cycles"][key] for entry in rounds], 1e6) for key in ("p50", "p99")]
    pauses = middle([entry["gc"]["total"] for entry in rounds], 1e6)
    rest = [middle([entry["memory"] for entry in rounds], 1 << 20), middle([entry["processor"] for entry in rounds], 1e9)]
    return [tool, *rates, *frames, *cycles, pauses, *rest, f"{toolchain.size(tool, program) / 1024:.0f}"]


def print_table(program, results):
    print(f"\n### {program}\n")
    heads = ["", "FPS", "Whole FPS", *(f"{key} ms" for key in TIMES), "p50 Mcycles", "p99 Mcycles", "GC pauses ms", "Peak MB", "CPU s", "Size KB"]
    print("| " + " | ".join(heads) + " |")
    print("|---" * len(heads) + "|")
    for tool, rounds in results.items():
        print("| " + " | ".join(row(tool, program, rounds)) + " |")


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--rounds", type=int, default=5)
    parser.add_argument("--programs", nargs="+", default=list(FRAMES), choices=list(FRAMES))
    parser.add_argument("--window", action="store_true")
    parser.add_argument("--skip-build", action="store_true")
    options = parser.parse_args()
    if not options.skip_build:
        toolchain.build(options.programs)
    for program in options.programs:
        tools = [tool for tool in TOOLS if tool != "jvm" or program != "rendering"]
        results = {tool: [] for tool in tools}
        for index in range(options.rounds):
            for tool in tools[index % len(tools):] + tools[:index % len(tools)]:
                results[tool].append(measure(tool, program, options.window))
        checksums = {entry["checksum"] for rounds in results.values() for entry in rounds}
        if len(checksums) != 1:
            raise SystemExit(f"{program}: checksums differ: {checksums}")
        (toolchain.OUTPUT / f"{program}.json").write_text(json.dumps(results))
        print_table(program, results)
        print(f"\nChecksum {checksums.pop()}")


main()
