#!/usr/bin/env python3
"""Compare exported diagnostic JSONL logs without communicating with a vehicle."""
import argparse
import collections
import json
import math
import re
import statistics

def analyze(lines):
    groups = collections.defaultdict(list)
    setup = {}
    malformed = 0
    elapsed = []
    per_pid_elapsed = collections.defaultdict(list)
    previous = None
    clock_resets = 0
    for line in lines:
        try:
            row = json.loads(line)
            if not isinstance(row, dict):
                raise ValueError()
        except (ValueError, TypeError):
            malformed += 1
            continue
        cmd = row.get("command")
        if not isinstance(cmd, str):
            malformed += 1
            continue
        if cmd in ("ATI", "ATDP", "ATCAF1", "ATCFC1"):
            setup[cmd] = row.get("raw")
        if row.get("phase") == "setup" or not re.fullmatch(r"01[0-9A-F]{2}", cmd):
            continue
        pid = int(cmd[2:], 16)
        if pid % 32 == 0:
            continue
        raw = row.get("raw")
        if row.get("error"):
            state = "transport_error"
        elif not isinstance(raw, str):
            state = "missing"
        elif raw.strip().upper() == "NO DATA":
            state = "no_data"
        else:
            chunks = [s.strip().replace(" ", "") for s in raw.upper().splitlines()]
            prefix = "41" + cmd[2:]
            matching = any(s.removeprefix("SEARCHING...").removeprefix("0:").startswith(prefix) for s in chunks)
            numbered = [s for s in chunks if re.match(r"^[0-9A-F]:", s)]
            if matching and len(numbered) == 1:
                state = "suspected_incomplete_numbered"
            else:
                state = "matching_unvalidated" if matching else "unrecognized"
        latency = row.get("latency_ms")
        if type(latency) not in (int, float) or not math.isfinite(latency) or latency < 0:
            latency = None
        stamp = row.get("elapsed_ms")
        if type(stamp) in (int, float) and math.isfinite(stamp) and stamp >= 0:
            if previous is not None and stamp < previous:
                clock_resets += 1
            previous = stamp
            elapsed.append(stamp)
            per_pid_elapsed[cmd].append(stamp)
        groups[cmd].append((state, latency))
    result = {}
    for cmd, rows in sorted(groups.items()):
        lat = sorted(v for _, v in rows if v is not None)
        stamps = per_pid_elapsed[cmd]
        span = (stamps[-1] - stamps[0]) / 1000 if len(stamps) == len(rows) and len(stamps) >= 2 and not clock_resets else None
        result[cmd] = {
            "attempts": len(rows),
            "timestamp_samples": len(stamps),
            "start_interval_rate_hz": (len(rows) - 1) / span if span is not None and span > 0 else None,
            "states": dict(collections.Counter(s for s, _ in rows)),
            "latency_samples": len(lat),
            "median_ms": statistics.median(lat) if lat else None,
            "p95_ms": lat[math.ceil(.95 * len(lat))-1] if lat else None,
        }
    attempts = sum(p["attempts"] for p in result.values())
    span = (elapsed[-1] - elapsed[0]) / 1000 if len(elapsed) == attempts and attempts >= 2 and not clock_resets else None
    if span is not None and span <= 0:
        span = None
    return {"setup": setup, "malformed_lines": malformed, "pids": result,
            "polling": {"attempts": attempts, "timestamp_samples": len(elapsed), "clock_resets": clock_resets,
                        "first_to_last_start_seconds": span,
                        "start_interval_rate_hz": (attempts - 1) / span if span else None},
            "note": "Prefix matching is not payload validation; single numbered chunk is a heuristic, not ISO-TP proof."}

def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("logs", nargs="+")
    args = parser.parse_args()
    reports = []
    for path in args.logs:
        with open(path, encoding="utf-8") as f:
            reports.append(analyze(f))
    print(json.dumps(reports, indent=2, ensure_ascii=False))

if __name__ == "__main__":
    main()
