import argparse
import os
import pathlib
import statistics
import subprocess

HERE = pathlib.Path(__file__).resolve().parent
JAVA = pathlib.Path(os.environ.get("JAVA_HOME", "C:/Program Files/Java/27")) / "bin/java"
METRICS = ["first", "mean", "p50", "p95", "p99", "p999", "max"]


def command(tool):
    if tool != "jvm":
        return [HERE / "build/programs" / tool / "interface.exe"]
    classpath = (HERE / "build/jvm.classpath").read_text()
    return [JAVA, "--enable-native-access=ALL-UNNAMED", "-cp", classpath, "gg.sona.sora.interfaces.MainKt"]


def measure(tool, frames, warmup):
    start = command(tool)
    folder = start[0].parent if tool != "jvm" else HERE
    result = subprocess.run([*map(str, start), str(frames), str(warmup)], capture_output=True, text=True, cwd=folder)
    if result.returncode:
        raise SystemExit(f"{tool} failed:\n{result.stdout[-3000:]}\n{result.stderr[-3000:]}")
    return {name: int(value) for name, value in (line.split() for line in result.stdout.splitlines() if line)}


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--rounds", type=int, default=5)
    parser.add_argument("--frames", type=int, default=3000)
    parser.add_argument("--warmup", type=int, default=600)
    parser.add_argument("--tools", nargs="+", default=["sora", "stock", "jvm"])
    options = parser.parse_args()
    runs = {tool: [] for tool in options.tools}
    for _ in range(options.rounds):
        for tool in options.tools:
            runs[tool].append(measure(tool, options.frames, options.warmup))
    positions = {run["position"] for results in runs.values() for run in results}
    if len(positions) != 1:
        raise SystemExit(f"The tools scrolled to different positions: {positions}")
    print("| Tool | " + " | ".join(f"{name} µs" for name in METRICS) + " |")
    print("|---" * (len(METRICS) + 1) + "|")
    for tool, results in runs.items():
        cells = [f"{min(run[name] for run in results)} / {statistics.median(run[name] for run in results):.0f}" for name in METRICS]
        print(f"| {tool} | " + " | ".join(cells) + " |")


if __name__ == "__main__":
    main()
