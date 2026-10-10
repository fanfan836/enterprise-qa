#!/usr/bin/env python3
"""Audit candidate provenance and development overlap without running the QA model."""
import argparse
import json
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
ARCHIVE = ROOT / 'docs /语料扩充/巨潮官方核验_20261010/表格模式索引_v1.json'


def load(path):
    return json.loads(path.read_text(encoding='utf-8'))


def audit(dataset_path):
    dataset = load(dataset_path)
    if dataset.get('kind') != 'independent_candidate':
        raise ValueError('Audit accepts unexecuted independent candidates only')
    archive = {row['corpus_id']: row['after'] for row in load(ARCHIVE)}
    declared = {doc['corpus_id']: doc for doc in dataset['documents']}
    errors = []
    ids, exact_questions = set(), set()
    group_eligibility = {}
    for question in dataset['questions']:
        qid = question['id']
        if qid in ids:
            errors.append(f'{qid}: duplicate ID')
        ids.add(qid)
        normalized = ''.join(question['question'].split())
        if normalized in exact_questions:
            errors.append(f'{qid}: duplicate normalized question')
        exact_questions.add(normalized)
        corpus = question['corpus_id']
        if corpus not in archive or corpus not in declared:
            errors.append(f'{qid}: undeclared corpus')
            continue
        source, declaration = archive[corpus], declared[corpus]
        if source['id'] != question['document_id'] or source['id'] != declaration['document_id']:
            errors.append(f'{qid}: document identity mismatch')
        if source['fileHash'] != declaration['file_sha256']:
            errors.append(f'{qid}: archived file hash mismatch')
        pages = {page['pageNumber']: page['text'] for page in source['pages']}
        try:
            archived_text = '\n'.join(pages[p] for p in question['source_pages'])
        except KeyError:
            errors.append(f'{qid}: page outside archived source')
            continue
        if question['source_page_text'] != archived_text:
            errors.append(f'{qid}: copied page text differs from archive')
        if question['answerability'] == 'unanswerable':
            complete_text = ''.join(pages.values()).replace(' ', '')
            terms = question.get('absence_search_terms', [])
            if not terms:
                errors.append(f'{qid}: absence candidate has no review search terms')
            for term in terms:
                if term.replace(' ', '') in complete_text:
                    errors.append(f'{qid}: absence search term occurs in selected document: {term}')
        if not question['required_facts'] or not question['forbidden_inferences']:
            errors.append(f'{qid}: missing scoring facts or inference limits')
        if question['reference_review_status'] != 'pending_human':
            errors.append(f'{qid}: candidate was marked reviewed without freeze workflow')
        group = question['clause_group']
        group_eligibility.setdefault(group, set()).add(question['eligibility'])
    for group, values in group_eligibility.items():
        if len(values) > 1:
            errors.append(f'{group}: sibling questions have mixed eligibility')
    return {
        'dataset': str(dataset_path.relative_to(ROOT)),
        'questions': len(dataset['questions']),
        'clause_groups': len(group_eligibility),
        'development_only': sum(q['eligibility'] == 'development_only' for q in dataset['questions']),
        'pending_human': sum(q['reference_review_status'] == 'pending_human' for q in dataset['questions']),
        'errors': errors
    }


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('dataset', type=Path)
    args = parser.parse_args()
    result = audit(args.dataset.resolve())
    print(json.dumps(result, ensure_ascii=False, indent=2))
    if result['errors']:
        raise SystemExit(1)


if __name__ == '__main__':
    main()
