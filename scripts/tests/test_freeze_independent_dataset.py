import hashlib
import json
import tempfile
import unittest
from pathlib import Path

from freeze_independent_dataset import freeze


class FreezeIndependentDatasetTest(unittest.TestCase):
    def write(self, root, name, value):
        path = root / name
        path.write_text(json.dumps(value), encoding='utf-8')
        return path

    def test_requires_complete_review_and_applies_revision(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            questions = [{'id': f'Q-{i}', 'source_pages': [1], 'answerability': 'answerable',
                          'required_facts': ['old'], 'reference_review_status': 'pending_human'}
                         for i in range(80)]
            candidate = self.write(root, 'candidate.json', {
                'prepared_at': '2026-10-10', 'knowledge_base_id': 'kb', 'top_k': 5,
                'documents': [], 'questions': questions})
            digest = hashlib.sha256(candidate.read_bytes()).hexdigest()
            split = self.write(root, 'split.json', {
                'source_candidate_sha256': digest,
                'selected': [{'id': f'Q-{i}'} for i in range(80)]})
            decisions = [{'id': f'Q-{i}', 'decision': 'approved',
                          'corrected_required_facts': None, 'reviewed_at': '2026-10-10'}
                         for i in range(80)]
            decisions[3].update(decision='revise', corrected_required_facts='corrected')
            review = self.write(root, 'review.json', {
                'primary_reviewer': 'author', 'items': decisions})
            result = freeze(candidate, split, review, '2026-10-10')
            self.assertEqual('frozen_independent', result['kind'])
            self.assertEqual(['corrected'], result['questions'][3]['required_facts'])
            self.assertTrue(all(q['reference_review_status'] == 'approved'
                                for q in result['questions']))

            decisions[5]['decision'] = None
            review = self.write(root, 'review.json', {
                'primary_reviewer': 'author', 'items': decisions})
            with self.assertRaisesRegex(ValueError, 'Every selected question'):
                freeze(candidate, split, review, '2026-10-10')


if __name__ == '__main__':
    unittest.main()
