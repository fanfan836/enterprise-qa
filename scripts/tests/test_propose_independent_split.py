import json
import sys
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(ROOT / 'scripts'))
from propose_independent_split import SOURCE, propose


class SplitProposalTest(unittest.TestCase):
    def test_split_is_balanced_and_group_disjoint(self):
        result = propose(json.loads(SOURCE.read_text(encoding='utf-8')))
        self.assertEqual({'XH-PAY': 26, 'XH-HR': 14, 'XH-ATT': 26, 'XH-TRAVEL': 14},
                         result['selected_counts']['by_corpus'])
        selected = {row['clause_group'] for row in result['selected']}
        reserve = {row['clause_group'] for row in result['reserve']}
        self.assertTrue(selected.isdisjoint(reserve))
        self.assertEqual(4, len(result['reserve']))
        self.assertEqual(8, len(result['excluded']))


if __name__ == '__main__':
    unittest.main()
