import json
import unittest
from benchmark_raw import analyze

class BenchmarkTest(unittest.TestCase):
    def test_classification(self):
        rows = [
            dict(command="ATCFC1", raw="?", phase="setup"),
            dict(command="0100", raw="41 00 FF FF FF FF"),
            dict(command="017A", raw="0: 41 7A 01 FF E3 00", latency_ms=20),
            dict(command="017A", raw="NO DATA", latency_ms=40),
            dict(command="017A", raw=None, error="closed"),
            dict(command="017A", raw="009\r0: 41 7A 01 FF E3 00\r1: 00 00 00", latency_ms=100),
        ]
        r = analyze([json.dumps(x) for x in rows] + ["broken"])
        self.assertEqual(r["setup"]["ATCFC1"], "?")
        self.assertEqual(r["malformed_lines"], 1)
        self.assertEqual(list(r["pids"]), ["017A"])
        p = r["pids"]["017A"]
        self.assertEqual(p["attempts"], 4)
        self.assertEqual(p["states"], dict(suspected_incomplete_numbered=1, no_data=1, transport_error=1, numbered_length_consistent_unvalidated=1))
        self.assertEqual(p["median_ms"], 40)
        self.assertEqual(p["p95_ms"], 100)
        self.assertEqual(p["latency_samples"], 3)

    def test_missing_latency(self):
        p = analyze(['{"command":"0104","raw":"41 04 00"}'])["pids"]["0104"]
        self.assertIsNone(p["median_ms"])
        self.assertEqual(p["states"], {"matching_unvalidated": 1})

    def test_polling_rate_and_clock_reset(self):
        def report(stamps):
            return analyze(json.dumps(dict(command="0104", raw="41 04 00", elapsed_ms=s)) for s in stamps)["polling"]
        self.assertEqual(report([100, 600, 1100])["start_interval_rate_hz"], 2)
        self.assertIsNone(report([100, None, 1100])["start_interval_rate_hz"])
        self.assertIsNone(report([100, 100])["start_interval_rate_hz"])
        self.assertEqual(report([100, 50, 1100])["clock_resets"], 1)
        self.assertIsNone(report([100, 50, 1100])["start_interval_rate_hz"])

    def test_per_pid_rate(self):
        rows = [dict(command=cmd, raw="NO DATA", elapsed_ms=stamp)
                for cmd, stamp in [("0104", 100), ("010C", 300), ("0104", 600), ("010C", 1300)]]
        report = analyze(map(json.dumps, rows))
        self.assertEqual(report["pids"]["0104"]["start_interval_rate_hz"], 2)
        self.assertEqual(report["pids"]["010C"]["start_interval_rate_hz"], 1)
        rows[2]["elapsed_ms"] = None
        self.assertIsNone(analyze(map(json.dumps, rows))["pids"]["0104"]["start_interval_rate_hz"])
        rows[2]["elapsed_ms"] = 50
        self.assertIsNone(analyze(map(json.dumps, rows))["pids"]["010C"]["start_interval_rate_hz"])

    def test_numbered_declared_length(self):
        def state(raw):
            return analyze([json.dumps(dict(command="017A", raw=raw))])["pids"]["017A"]["states"]
        self.assertEqual(state("009\\r0: 41 7A 01 FF E3 00\\r1: 00 00 00>"), {"numbered_length_consistent_unvalidated": 1})
        self.assertEqual(state("009\\r0: 41 7A 01 FF E3 00"), {"numbered_length_mismatch": 1})
        self.assertEqual(state("009\\r0: 41 7A 01 FF E3 00\\r2: 00 00 00"), {"numbered_structure_invalid": 1})
        self.assertEqual(state("009\\r0: 41 7A 01 FF E3 00\\r1: 00 ZZ 00"), {"numbered_structure_invalid": 1})

if __name__ == "__main__":
    unittest.main()
