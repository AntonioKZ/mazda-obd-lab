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
        groups[cmd].append((state, latency))
    result = {}
    for cmd, rows in sorted(groups.items()):
        lat = sorted(v for _, v in rows if v is not None)
        result[cmd] = {
            "attempts": len(rows),
            "states": dict(collections.Counter(s for s, _ in rows)),
            "latency_samples": len(lat),
            "median_ms": statistics.median(lat) if lat else None,
            "p95_ms": lat[math.ceil(.95 * len(lat))-1] if lat else None,
        }
    return {"setup": setup, "malformed_lines": malformed, "pids": result,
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
