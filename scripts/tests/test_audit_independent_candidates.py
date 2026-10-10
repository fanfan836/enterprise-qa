import copy
import json
import sys
import tempfile
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(ROOT / 'scripts'))
from audit_independent_candidates import audit


class CandidateAuditTest(unittest.TestCase):
    def setUp(self):
        self.source = ROOT / 'docs /实验留证/独立题集候选_20261010.json'
        self.dataset = json.loads(self.source.read_text(encoding='utf-8'))

    def write(self, value):
        temp = tempfile.NamedTemporaryFile('w', suffix='.json', dir=ROOT, delete=False, encoding='utf-8')
        with temp:
            json.dump(value, temp, ensure_ascii=False)
        self.addCleanup(Path(temp.name).unlink)
        return Path(temp.name)

    def test_current_candidates_are_provenance_consistent(self):
        self.assertEqual([], audit(self.source)['errors'])

    def test_changed_page_text_is_rejected(self):
        changed = copy.deepcopy(self.dataset)
        changed['questions'][0]['source_page_text'] += 'changed'
        self.assertIn('copied page text differs', ' '.join(audit(self.write(changed))['errors']))

    def test_mixed_group_eligibility_is_rejected(self):
        changed = copy.deepcopy(self.dataset)
        same_group = changed['questions'][1]['clause_group']
        changed['questions'][1]['eligibility'] = 'development_only'
        self.assertIn(same_group, ' '.join(audit(self.write(changed))['errors']))


if __name__ == '__main__':
    unittest.main()
