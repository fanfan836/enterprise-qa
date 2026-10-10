import json
import sys
import tempfile
import unittest
from pathlib import Path
from unittest.mock import patch

ROOT = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(ROOT / 'scripts'))
import prepare_reference_review_packets as packets


class ReferenceReviewPacketTest(unittest.TestCase):
    def test_completed_review_cannot_be_overwritten(self):
        with tempfile.TemporaryDirectory(dir=ROOT) as temp:
            decision_path = Path(temp) / '复核决定.json'
            decision_path.write_text('{"status":"review_complete"}', encoding='utf-8')
            with patch.object(packets, 'OUTPUT', Path(temp)):
                with self.assertRaisesRegex(ValueError, 'must not be overwritten'):
                    packets.main()
            self.assertEqual('{"status":"review_complete"}', decision_path.read_text())

    def test_packet_partition_and_decisions(self):
        with tempfile.TemporaryDirectory(dir=ROOT) as temp:
            with patch.object(packets, 'OUTPUT', Path(temp)):
                packets.main()
                decisions = json.loads((Path(temp) / '复核决定.json').read_text(encoding='utf-8'))
                self.assertEqual(80, len(decisions['items']))
                self.assertTrue(all(item['decision'] is None for item in decisions['items']))
                self.assertEqual(80, (Path(temp) / '复核总览.md').read_text(encoding='utf-8').count('|待复核|'))
                for index in range(1, 5):
                    text = (Path(temp) / f'第{index}批_20题.md').read_text(encoding='utf-8')
                    self.assertEqual(20, text.count('\n## CAND-'))


if __name__ == '__main__':
    unittest.main()
