"""Sample a running local smoke.py fixture on a Linux Docker host, without reading requests."""
import argparse
import csv
import os
from pathlib import Path
import re
import subprocess
import sys
import time


def inspect(project):
    names = [f"{project}-{role}-1" for role in ("api", "edge", "fixture")]
    fields = ('{{index .Config.Labels "com.docker.compose.service"}} {{.State.Pid}} '
              '{{.RestartCount}} {{.HostConfig.NetworkMode}} {{.State.Running}}')
    command = [os.environ.get('DOCKER', 'docker'), "inspect", "--type", "container", "--format", fields, *names]
    data = subprocess.check_output(command, text=True, timeout=10)
    roles = {}
    for line in data.splitlines():
        role, pid, restarts, network, running = line.split()
        if network != project + "_private" or running != 'true' or int(pid) <= 1:
            raise RuntimeError("Run this on the isolated local test stack only")
        roles[role] = (int(pid), int(restarts))
    if set(roles) != {'api', 'edge', 'fixture'}:
        raise RuntimeError("Unexpected set of lab services")
    return roles


def snapshot():
    # No command lines, network data or environment. All observations are ephemeral.
    children, counters = {}, {}
    for stat in Path('/proc').glob('[0-9]*/stat'):
        try:
            fields = stat.read_text(errors="replace").rsplit(")", 1)[1].split()
        except (PermissionError, FileNotFoundError, ProcessLookupError):
            continue
        pid = int(stat.parent.name)
        children.setdefault(int(fields[1]), []).append(pid)
        # Linux proc(5) fields 14–17 and 24. Include CPU of reaped children.
        counters[pid] = sum(map(int, fields[11:15])), int(fields[21])
    return children, counters


def tree(pid, children, counters):
    if pid not in counters:
        raise RuntimeError("No local process data for this container")
    seen = set()
    stack = [pid]
    ticks, rss = 0, 0
    while stack:
        child = stack.pop()
        if child in seen:
            continue
        seen.add(child)
        stack.extend(children.get(child, ()))
        work, pages = counters[child]
        ticks += work
        rss += pages
    return ticks, rss


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('project')
    parser.add_argument('--samples', type=int, default=13)
    parser.add_argument('--interval', type=int, default=10)
    args = parser.parse_args()
    if not re.fullmatch('aurora-[a-f0-9]{12}', args.project) or not 2 <= args.samples <= 10801 or not 2 <= args.interval <= 3600:
        parser.error('Expected a smoke.py project, 2–10801 samples and a 2–3600 second interval')
    writer = csv.writer(sys.stdout, lineterminator='\n')
    writer.writerow(['elapsed_s', 'service', 'rss_sum_kib', 'cpu_one_core_percent', 'restarts'])
    roles = inspect(args.project)
    first = time.monotonic()
    last = {}
    for step in range(args.samples):
        time.sleep(max(0, first + step * args.interval - time.monotonic()))
        if step and inspect(args.project) != roles:
            raise RuntimeError("Container identity changed during the sample")
        now = time.monotonic()
        children, counters = snapshot()
        for role, (pid, restarts) in roles.items():
            ticks, rss = tree(pid, children, counters)
            cpu = ''
            if role in last:
                start, old = last[role]
                if ticks < old:
                    raise RuntimeError("Process tree lost CPU accounting")
                cpu = round(100 * (ticks - old) / os.sysconf('SC_CLK_TCK') / (now - start), 3)
            last[role] = (now, ticks)
            writer.writerow([round(now - first, 3), role, rss * os.sysconf('SC_PAGE_SIZE') // 1024, cpu, restarts])
        sys.stdout.flush()


if __name__ == '__main__':
    main()
