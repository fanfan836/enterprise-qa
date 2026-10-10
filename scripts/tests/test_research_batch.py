import copy
import json
import sys
import tempfile
import unittest
import uuid
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from run_research_batch import validate_dataset, archive_trace


class ResearchBatchTest(unittest.TestCase):
    def setUp(self):
        self.dataset = {'kind': 'development', 'documents': [{'document_id': 'doc'}],
                        'questions': [{'id': 'q1', 'question': 'q', 'document_id': 'doc'}]}

    def test_candidate_is_rejected_before_any_request(self):
        self.dataset['kind'] = 'independent_candidate'
        with self.assertRaises(ValueError):
            validate_dataset(self.dataset)

    def test_unreviewed_frozen_data_and_wrong_scope_are_rejected(self):
        self.dataset['kind'] = 'frozen_independent'
        with self.assertRaises(ValueError):
            validate_dataset(self.dataset)
        self.dataset['kind'] = 'development'
        self.dataset['questions'][0]['document_id'] = 'foreign'
        with self.assertRaises(ValueError):
            validate_dataset(self.dataset)

    def test_duplicate_question_ids_are_rejected(self):
        self.dataset['questions'].append(copy.deepcopy(self.dataset['questions'][0]))
        with self.assertRaises(ValueError):
            validate_dataset(self.dataset)

    def test_response_must_match_diagnostic_and_id_cannot_be_reused(self):
        with tempfile.TemporaryDirectory() as tmp:
            directory = Path(tmp)
            out = directory / 'out'
            out.mkdir()
            tid = str(uuid.uuid4())
            trace = {'trace_id': tid, 'root_trace_id': tid, 'parent_trace_id': None,
                     'record_type': 'generation', 'question': 'q', 'final_answer': 'a', 'candidates': []}
            (directory / (tid + '.json')).write_text(json.dumps(trace))
            response = {'generationTraceId': tid, 'question': 'q', 'answer': 'wrong', 'candidates': []}
            with self.assertRaises(ValueError):
                archive_trace(response, directory, out)
            response['answer'] = 'a'
            self.assertEqual(archive_trace(response, directory, out)['trace_id'], tid)
            with self.assertRaises(ValueError):
                archive_trace(response, directory, out)

    def test_missing_trace_only_means_no_model_call_when_generation_was_skipped(self):
        self.assertEqual(archive_trace({'status': 'INSUFFICIENT_EVIDENCE'}, Path('.'), Path('.'))['model_calls'], 0)
        with self.assertRaises(ValueError):
            archive_trace({'status': 'ANSWERED'}, Path('.'), Path('.'))


if __name__ == '__main__':
    unittest.main()
