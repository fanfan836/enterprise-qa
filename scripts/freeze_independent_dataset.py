#!/usr/bin/env python3
"""Build the frozen independent dataset from the reviewed candidate split."""
import argparse
import copy
import hashlib
import json
from pathlib import Path


def sha256(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()


def load(path):
    return json.loads(path.read_text(encoding='utf-8'))


def freeze(candidate_path, split_path, review_path, frozen_at):
    candidate = load(candidate_path)
    split = load(split_path)
    review = load(review_path)
    if split['source_candidate_sha256'] != sha256(candidate_path):
        raise ValueError('Candidate file differs from the file used to create the split')
    selected_ids = [row['id'] for row in split['selected']]
    if len(selected_ids) != 80 or len(selected_ids) != len(set(selected_ids)):
        raise ValueError('The frozen split must contain 80 unique questions')
    decisions = {row['id']: row for row in review['items']}
    if set(selected_ids) != set(decisions):
        raise ValueError('Review ledger does not match the selected question IDs')
    if any(decisions[qid]['decision'] not in {'approved', 'revise'} for qid in selected_ids):
        raise ValueError('Every selected question must be approved or revised before freezing')
    candidates = {row['id']: row for row in candidate['questions']}
    questions = []
    for qid in selected_ids:
        question = copy.deepcopy(candidates[qid])
        decision = decisions[qid]
        if decision['decision'] == 'revise':
            corrected = decision.get('corrected_required_facts')
            if not corrected:
                raise ValueError(f'{qid}: revised item has no corrected facts')
            question['required_facts'] = [corrected]
        question['reference_review_status'] = 'approved'
        question['reference_review_decision'] = decision['decision']
        question['reference_reviewed_at'] = decision['reviewed_at']
        question['eligibility'] = 'frozen_independent_evaluation'
        questions.append(question)
    answerability = {name: sum(q['answerability'] == name for q in questions)
                     for name in ('answerable', 'unanswerable')}
    return {
        'kind': 'frozen_independent',
        'prepared_at': candidate['prepared_at'],
        'frozen_at': frozen_at,
        'reviewed_by': review['primary_reviewer'],
        'knowledge_base_id': candidate['knowledge_base_id'],
        'top_k': candidate['top_k'],
        'source_hashes': {
            'candidate_sha256': sha256(candidate_path),
            'split_sha256': sha256(split_path),
            'review_ledger_sha256': sha256(review_path),
        },
        'strata': {
            'total': len(questions),
            'answerability': answerability,
            'cross_page': sum(len(q['source_pages']) > 1 for q in questions),
            'pdf_reference_reviewed': len(questions),
        },
        'limitations': [
            '答案只表示所选公开制度中的规定，不代表当前有效法律或其他企业规则',
            '资料缺失题仅表示人工全文复核后未在所选制度中找到答案',
        ],
        'documents': candidate['documents'],
        'questions': questions,
    }


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('candidate', type=Path)
    parser.add_argument('split', type=Path)
    parser.add_argument('review', type=Path)
    parser.add_argument('--output', required=True, type=Path)
    parser.add_argument('--frozen-at', required=True)
    args = parser.parse_args()
    result = freeze(args.candidate, args.split, args.review, args.frozen_at)
    args.output.write_text(json.dumps(result, ensure_ascii=False, indent=2) + '\n', encoding='utf-8')
    print(json.dumps({'output': str(args.output), 'questions': len(result['questions']),
                      'strata': result['strata']}, ensure_ascii=False))


if __name__ == '__main__':
    main()
