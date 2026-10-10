#!/usr/bin/env python3
"""Propose an 80-question review split without exposing candidates to the model."""
import json
from collections import Counter
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
SOURCE = ROOT / 'docs /实验留证/独立题集候选_20261010.json'
OUTPUT = ROOT / 'docs /实验留证/独立题集拟封存划分_20261010.json'

# Keep one harder or more representative question from each sibling clause group.
SIBLING_KEEP = {'XH-HR:24': 'CAND-032', 'XH-PAY:14': 'CAND-006',
    'XH-PAY:21': 'CAND-011', 'XH-PAY:40': 'CAND-015',
    'XH-PAY:51': 'CAND-019', 'XH-PAY:8': 'CAND-002',
    'XH-TRAVEL:16': 'CAND-053'}
# Four narrow attendance topics remain as true reserve groups to balance the corpus.
RESERVE_GROUPS = {'XH-ATT:43八', 'XH-ATT:45一', 'XH-ATT:46三', 'XH-ATT:47一'}


def propose(dataset):
    selected, reserve, excluded = [], [], []
    for question in dataset['questions']:
        group = question['clause_group']
        reason = None
        if question['eligibility'] == 'development_only':
            reason = 'known_development_clause_overlap'
        elif group in SIBLING_KEEP and question['id'] != SIBLING_KEEP[group]:
            reason = 'sibling_variant_reserve'
        elif group in RESERVE_GROUPS:
            reason = 'corpus_balance_reserve'
        if reason in {'known_development_clause_overlap', 'sibling_variant_reserve'}:
            target = excluded
        elif reason:
            target = reserve
        else:
            target = selected
        target.append({'id': question['id'], 'clause_group': group,
            'corpus_id': question['corpus_id'], 'answerability': question['answerability'],
            'reason': reason or 'proposed_for_reference_review'})
    selected_groups = [row['clause_group'] for row in selected]
    if (len(selected) != 80 or len(reserve) != 4 or len(excluded) != 8
            or len(selected_groups) != len(set(selected_groups))):
        raise ValueError('Proposed split must contain 80 selected, 4 reserve and 8 excluded questions')
    if Counter(row['answerability'] for row in selected) != {'answerable': 68, 'unanswerable': 12}:
        raise ValueError('Unexpected answerability balance')
    return {'status': 'proposal_not_reviewed_or_frozen',
        'source_candidate_sha256': __import__('hashlib').sha256(SOURCE.read_bytes()).hexdigest(),
        'selection_policy': ['one question per clause_group', 'exclude known development overlap',
            '68 answerable plus 12 selected-document absence questions',
            'balance selected counts to ATT 26, PAY 26, HR 14, TRAVEL 14'],
        'selected_counts': {'total': 80,
            'by_corpus': dict(Counter(row['corpus_id'] for row in selected)),
            'by_answerability': dict(Counter(row['answerability'] for row in selected))},
        'selected': selected, 'reserve': reserve, 'excluded': excluded,
        'reviewed_by': None, 'reviewed_at': None, 'frozen_at': None}


def main():
    result = propose(json.loads(SOURCE.read_text(encoding='utf-8')))
    OUTPUT.write_text(json.dumps(result, ensure_ascii=False, indent=2) + '\n', encoding='utf-8')
    print(json.dumps(result['selected_counts'], ensure_ascii=False))


if __name__ == '__main__':
    main()
