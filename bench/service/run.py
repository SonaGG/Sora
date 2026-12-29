import argparse
import ctypes
import os
import pathlib
import socket
import statistics
import subprocess
import time
from ctypes import wintypes

HERE = pathlib.Path(__file__).resolve().parent
JAVA = pathlib.Path(os.environ.get("JAVA_HOME", "C:/Program Files/Java/27")) / "bin/java"
METRICS = ["requests", "p50", "p95", "p99", "p999"]
PORT = 18080


class MemoryCounters(ctypes.Structure):
    _fields_ = [("size", wintypes.DWORD), ("faults", wintypes.DWORD), ("peak", ctypes.c_size_t), ("rest", ctypes.c_size_t * 7)]


def usage(process):
    handle = wintypes.HANDLE(int(process._handle))
    counters = MemoryCounters(size=ctypes.sizeof(MemoryCounters))
    ctypes.windll.psapi.GetProcessMemoryInfo(handle, ctypes.byref(counters), counters.size)
    times = [ctypes.c_ulonglong() for _ in range(4)]
    ctypes.windll.kernel32.GetProcessTimes(handle, *map(ctypes.byref, times))
    return counters.peak / 1048576, (times[2].value + times[3].value) / 1e7


def java(entry):
    return [str(JAVA), "-cp", (HERE / "build/jvm.classpath").read_text(), f"gg.sona.sora.service.{entry}"]


def await_port(process, start):
    while process.poll() is None and time.perf_counter() - start < 30:
        with socket.socket() as probe:
            probe.settimeout(0.2)
            if probe.connect_ex(("127.0.0.1", PORT)) == 0:
                return (time.perf_counter() - start) * 1000
    raise SystemExit("The server did not start")


def measure(tool, options):
    command = java("MainKt") if tool == "jvm" else [str(HERE / "build/programs" / tool / "service.exe")]
    with open(HERE / "build" / f"{tool}.server.log", "w") as log:
        start = time.perf_counter()
        server = subprocess.Popen([*command, str(PORT)], stdout=log, stderr=log)
        try:
            startup = await_port(server, start)
            load = [*java("LoadMainKt"), str(PORT), str(options.connections), str(options.warmup), str(options.requests)]
            result = subprocess.run(load, capture_output=True, text=True, timeout=300)
            if result.returncode or server.poll() is not None:
                raise SystemExit(f"{tool} failed (exit {server.poll()}):\n{result.stdout}\n{result.stderr[-3000:]}")
            memory, processor = usage(server)
        finally:
            server.kill()
            server.wait()
    scenarios = {name: list(map(int, values)) for name, *values in map(str.split, result.stdout.splitlines())}
    return {"scenarios": scenarios, "startup": startup, "memory": memory, "processor": processor}


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--rounds", type=int, default=5)
    parser.add_argument("--connections", type=int, default=32)
    parser.add_argument("--warmup", type=int, default=30000)
    parser.add_argument("--requests", type=int, default=100000)
    parser.add_argument("--tools", nargs="+", default=["sora", "stock", "jvm"])
    options = parser.parse_args()
    runs = {tool: [] for tool in options.tools}
    for _ in range(options.rounds):
        for tool in options.tools:
            runs[tool].append(measure(tool, options))
    for scenario in ["text", "orders", "receipts"]:
        if len({run["scenarios"][scenario][-1] for results in runs.values() for run in results}) != 1:
            raise SystemExit(f"The tools answered {scenario} differently")
        print(f"\n### {scenario}\n\n| Tool | Requests/s | p50 µs | p95 µs | p99 µs | p999 µs |\n" + "|---" * 6 + "|")
        for tool, results in runs.items():
            cells = [f"{statistics.median(run['scenarios'][scenario][index] for run in results):.0f}" for index in range(len(METRICS))]
            print(f"| {tool} | " + " | ".join(cells) + " |")
    print("\n### Process\n\n| Tool | Startup ms | Peak MB | CPU s |\n|---|---|---|---|")
    for tool, results in runs.items():
        cells = [f"{statistics.median(run[name] for run in results):.1f}" for name in ["startup", "memory", "processor"]]
        print(f"| {tool} | " + " | ".join(cells) + " |")


if __name__ == "__main__":
    main()
