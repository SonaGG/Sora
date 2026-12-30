import collections
import random
import shlex
import statistics
import subprocess
import sys


def main(rounds, programs):
    times = collections.defaultdict(list)
    checksums = collections.defaultdict(set)
    for _ in range(rounds):
        for name, command in random.sample(programs, len(programs)):
            output = subprocess.run(shlex.split(command), check=True, capture_output=True, text=True).stdout
            for line in output.splitlines():
                test, median, _, checksum = line.split()
                times[test, name].append(int(median) / 1000)
                checksums[test].add(checksum)
    names = [name for name, _ in programs]
    for test, results in checksums.items():
        first = statistics.median(times[test, names[0]])
        columns = []
        for name in names:
            values = times[test, name]
            median = statistics.median(values)
            columns.append(f"{name} {median:.1f} ({min(values):.1f}-{max(values):.1f}) x{median / first:.2f}")
        print(f"{test:8} " + " | ".join(columns))
        if len(results) != 1:
            sys.exit(f"{test}: the programs disagree: {results}")


main(int(sys.argv[1]), [argument.split("=", 1) for argument in sys.argv[2:]])
