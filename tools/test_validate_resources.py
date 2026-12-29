"""Native JSON and geometry checks for the resource validator."""
import tempfile
import unittest
from pathlib import Path

import validate_resources as validator


class ResourceValidation(unittest.TestCase):
    def test_json_signature_and_syntax(self):
        with tempfile.TemporaryDirectory() as directory:
            path = Path(directory) / "item.json"
            for prefix in (b"", b"\xef\xbb\xbf"):
                report = validator.Report()
                path.write_bytes(prefix + b'{"parent":"minecraft:item/generated"}')
                self.assertEqual(validator.load_json(path, report)["parent"], "minecraft:item/generated")
                self.assertFalse(report.errors)
                path.write_bytes(prefix + b'{"broken":}')
                self.assertIsNone(validator.load_json(path, report))
                self.assertEqual(len(report.errors), 1)

    def test_opposed_windings_are_distinct_faces(self):
        for axis, faces in enumerate((("east", "west"), ("up", "down"), ("north", "south"))):
            hi = [16, 16, 16]
            hi[axis] = 0
            plane = {"from": [0, 0, 0], "to": hi,
                     "faces": {side: {"texture": "#leaf"} for side in faces}}
            report = validator.Report()
            validator.check_geometry("leaf.json", {"elements": [plane]}, report)
            self.assertEqual((report.errors, report.warnings), ([], []))
            validator.check_geometry("leaf.json", {"elements": [plane, plane]}, report)
            self.assertTrue(any("overlapping footprints" in warning for warning in report.warnings))

    def test_bad_geometry(self):
        for hi in ([0, 0, 1], [0, 0, 0], [1, 2], [1, 2, float("nan")], [17, -1, 2], [0, 33, 1]):
            report = validator.Report()
            validator.check_geometry("bad.json", {"elements": [{"from": [0, 0, 0], "to": hi}]}, report)
            self.assertTrue(report.errors, hi)

    def test_missing_required_state(self):
        report = validator.Report()
        validator.check_state_coverage(report, {"test": {"variants": {"lit=false": {}}}},
                                       {"test": [["lit=false"], ["lit=true"]]})
        self.assertEqual(len(report.errors), 1)
        self.assertIn("lit=true", report.errors[0])


if __name__ == "__main__":
    unittest.main()
