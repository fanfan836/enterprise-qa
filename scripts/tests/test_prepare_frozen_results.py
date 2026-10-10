import json
import sys
import tempfile
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from prepare_frozen_results import prepare


class FrozenResultsTest(unittest.TestCase):
    def test_incomplete_run_does_not_create_scoring_packets(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            (root / 'progress.json').write_text(json.dumps({'status': 'formal_running'}))
            with self.assertRaisesRegex(ValueError, 'must finish'):
                prepare(root)
            self.assertFalse((root / '人工评分').exists())

    def test_complete_run_is_blinded_and_scores_remain_null(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            groups = ['A_FIXED_BM25', 'B_FIXED_VECTOR', 'C_FIXED_HYBRID', 'D_POLICY_HYBRID']
            (root / 'progress.json').write_text(json.dumps({
                'status': 'completed_pending_manual_scoring', 'restoration': 'verified',
                'completed_groups': groups}))
            for group in groups:
                output = root / group / 'output'
                output.mkdir(parents=True)
                (output / 'manifest.json').write_text(json.dumps({'trace_validation': {'model_calls': 240}}))
                rows = [{'id': f'Q-{i}', 'repeat': repeat, 'wall_seconds': 1.0, 'error': None,
                         'reference': {'question': 'question', 'required_facts': ['fact'],
                                       'answerability': 'answerable'},
                         'response': {'status': 'ANSWERED', 'answer': 'answer', 'evidences': []}}
                        for i in range(80) for repeat in range(1, 4)]
                (output / 'results.json').write_text(json.dumps(rows))
            summary = prepare(root)
            self.assertEqual(960, sum(g['retained'] for g in summary.values()))
            scores = json.loads((root / '人工评分/评分记录.json').read_text())
            self.assertEqual(960, len(scores))
            self.assertTrue(all(s['score'] is None and 'group_id' not in s for s in scores))
            self.assertEqual(80, len(list((root / '人工评分').glob('*.md'))))


if __name__ == '__main__':
    unittest.main()
