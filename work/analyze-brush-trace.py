"""Summarize an Eon brush-trace Perfetto recording for the wet-budget A/B.

Reads the slices a brush-trace build emits ("Eon stamp queue ...",
"Eon wet budget trial", "Eon surface present") and writes the summary beside
the trace as <name>.analysis.json, next to the capture.

    python work/analyze-brush-trace.py work/diagnostics/<name>.perfetto-trace
    python work/analyze-brush-trace.py --compare <control>.analysis.json <trial>.analysis.json

Requires the `perfetto` package (pip install perfetto); the first run downloads
the trace processor, or pass --trace-processor with a local trace_processor_shell.
"""

import argparse
import json
import math
import re
import sys
from collections import Counter
from pathlib import Path

QUEUE_RE = re.compile(
    r"^Eon stamp queue prepared=(\d+) pending=(\d+) wet=(\d+) catch=(\d) relay=(\d) limit=(\S+)$"
)

# Metrics printed by --compare, in order; the first field of each is the JSON path.
COMPARE_ROWS = [
    ("queue_events", "Queue marks"),
    ("limits.in_place", "Limit in_place"),
    ("limits.shared_in_place", "Limit shared_in_place"),
    ("limits.stroke_texture", "Limit stroke_texture"),
    ("limits.shared_stroke_texture", "Limit shared_stroke_texture"),
    ("limits.relay_time", "Limit relay_time"),
    ("limits.relay_work", "Limit relay_work"),
    ("limits.stamp_upload", "Limit stamp_upload"),
    ("pending_max", "Queue peak"),
    ("pending_p95_ms" if False else "pending_p95", "Queue p95"),
    ("catch_frames", "Catch frames"),
    ("longest_catch_ms", "Longest catch, ms"),
    ("wet_trial_frames", "Wet trial frames"),
    ("present_count", "Presented frames"),
    ("present_median_ms", "Present median, ms"),
    ("present_p95_ms", "Present p95, ms"),
    ("present_max_ms", "Present max, ms"),
]


def percentile(values, q):
    """The nearest-rank percentile of `values` (empty: None)."""
    if not values:
        return None
    ordered = sorted(values)
    rank = max(1, math.ceil(q / 100.0 * len(ordered)))
    return ordered[rank - 1]


def summarize(events):
    """The A/B metrics of trace `events`: (ts, dur_ns, name) triples in ts order."""
    queue = []
    wet_trial_total = 0.0
    wet_trial_frames = 0
    presents = []
    for ts, dur, name in events:
        if name.startswith("Eon stamp queue "):
            m = QUEUE_RE.match(name)
            if m:
                queue.append((ts, int(m.group(1)), int(m.group(2)), int(m.group(4)) == 1, m.group(6)))
        elif name == "Eon wet budget trial":
            wet_trial_frames += 1
            wet_trial_total += (dur or 0) / 1e6
        elif name == "Eon surface present":
            presents.append(ts)

    limits = Counter(limit for *_, limit in queue if limit != "none")
    pendings = [pending for _, _, pending, _, _ in queue]
    catch_frames = sum(1 for q in queue if q[3])

    # The longest uninterrupted run of catch marks: from the first catch mark of
    # the run to the next mark without catch (or the end of the last catch mark).
    longest_catch_ms = 0.0
    run_start = None
    prev_end = None
    for ts, _prepared, _pending, catch, _limit in queue:
        if catch and run_start is None:
            run_start = ts
        if not catch and run_start is not None:
            longest_catch_ms = max(longest_catch_ms, (ts - run_start) / 1e6)
            run_start = None
        if catch:
            prev_end = ts
    if run_start is not None and prev_end is not None:
        longest_catch_ms = max(longest_catch_ms, (prev_end - run_start) / 1e6)

    present_intervals = [(b - a) / 1e6 for a, b in zip(presents, presents[1:])]
    return {
        "queue_events": len(queue),
        "prepared_total": sum(p for _, p, _, _, _ in queue),
        "limits": dict(sorted(limits.items())),
        "pending_max": max(pendings) if pendings else 0,
        "pending_p95": percentile(pendings, 95) or 0,
        "pending_mean": round(sum(pendings) / len(pendings), 1) if pendings else 0.0,
        "catch_frames": catch_frames,
        "longest_catch_ms": round(longest_catch_ms, 1),
        "wet_trial_frames": wet_trial_frames,
        "wet_trial_total_ms": round(wet_trial_total, 1),
        "present_count": len(presents),
        "present_median_ms": round(percentile(present_intervals, 50) or 0.0, 2),
        "present_p95_ms": round(percentile(present_intervals, 95) or 0.0, 2),
        "present_max_ms": round(percentile(present_intervals, 100) or 0.0, 2),
    }


def read_trace_events(path, trace_processor=None):
    """The (ts, dur_ns, name) triples of the trace's Eon slices, in ts order."""
    from perfetto.trace_processor import TraceProcessor, TraceProcessorConfig

    config = TraceProcessorConfig(bin_path=trace_processor) if trace_processor else None
    tp = TraceProcessor(trace=str(path), config=config)
    try:
        rows = tp.query("SELECT ts, dur, name FROM slice WHERE name GLOB 'Eon *' ORDER BY ts")
        return [(row.ts, row.dur, row.name) for row in rows]
    finally:
        tp.close()


def digest(summary):
    """The JSON path values of `summary` for COMPARE_ROWS."""
    def get(path):
        node = summary
        for part in path.split("."):
            node = node.get(part) if isinstance(node, dict) else None
            if node is None:
                return 0
        return node

    return [(label, get(path)) for path, label in COMPARE_ROWS]


def compare(control_path, trial_path):
    def load(path):
        loaded = json.loads(Path(path).read_text(encoding="utf-8"))
        return loaded.get("metrics", loaded)

    control, trial = load(control_path), load(trial_path)
    left, right = digest(control), digest(trial)
    width = max(len(label) for label, _ in left)
    print(f"{'metric'.ljust(width)}  {'control':>12}  {'trial':>12}  {'delta':>12}")
    for (label, a), (_, b) in zip(left, right):
        delta = round(b - a, 2) if isinstance(a, (int, float)) and isinstance(b, (int, float)) else ""
        print(f"{label.ljust(width)}  {a:>12}  {b:>12}  {delta:>12}")
    if trial.get("wet_trial_frames", 0) == 0:
        print("\nwarning: the trial trace has no 'Eon wet budget trial' marks; the trial budget never acted.", file=sys.stderr)
    if control.get("wet_trial_frames", 0) != 0:
        print("\nwarning: the control trace has 'Eon wet budget trial' marks; the builds may be mixed up.", file=sys.stderr)


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("trace", nargs="?", help="the .perfetto-trace to summarize")
    parser.add_argument("--trace-processor", help="a local trace_processor_shell binary")
    parser.add_argument("--compare", nargs=2, metavar=("CONTROL", "TRIAL"), help="two .analysis.json files")
    parser.add_argument("--stdout-only", action="store_true", help="do not write the .analysis.json")
    args = parser.parse_args(argv)

    if args.compare:
        compare(*args.compare)
        return 0

    if not args.trace:
        parser.error("a trace file is required unless --compare is used")
    path = Path(args.trace)
    if not path.is_file():
        parser.error(f"no such trace: {path}")
    events = read_trace_events(path, args.trace_processor)
    summary = summarize(events)
    text = json.dumps({"trace": path.name, "metrics": summary}, indent=2, ensure_ascii=False)
    if not args.stdout_only:
        out = path.with_name(re.sub(r"\.perfetto-trace$", "", path.name) + ".analysis.json")
        out.write_text(text + "\n", encoding="utf-8")
        print(f"wrote {out}")
    for label, value in digest(summary):
        print(f"{label}: {value}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
