#!/usr/bin/env python3
"""Validate development annotation drafts against original PDFs without running models.

This checks provenance and structure, not business correctness or human agreement.
Run using a Python runtime with pypdf installed.
"""
from collections import Counter
from pathlib import Path
import argparse
import hashlib
import json
import re

from pypdf import PdfReader


def sha256(data):
    return hashlib.sha256(data).hexdigest()


def normalized(text):
    return re.sub(r'\s+', '', text)


def require(condition, message):
    if not condition:
        raise ValueError(message)


def validate(root, draft_path):
    draft = json.loads(draft_path.read_text(encoding='utf-8'))
    legacy_path = root / draft['legacy_source_file']
    require(sha256(legacy_path.read_bytes()) == draft['legacy_source_sha256'], 'legacy v1 SHA-256 mismatch')
    legacy = json.loads(legacy_path.read_text(encoding='utf-8'))
    legacy_by_id = {c['id']: c for c in legacy['cases']}
    legacy_scopes = {s['documentId']: [s['indexStartPage'], s['indexEndPage']] for s in legacy['sources']}
    sources = {s['corpus_id']: s for s in draft['sources']}
    readers, page_texts = {}, {}
    for cid, source in sources.items():
        require(cid in {'C01','C02','C03','C04','C05','C06','C07'}, f'forbidden development source {cid}')
        source_path = root / source['local_pdf']
        require(sha256(source_path.read_bytes()) == source['sha256'], f'{cid}: source PDF SHA-256 mismatch')
        readers[cid] = PdfReader(source_path)
        require(len(readers[cid].pages) == source['pdf_pages'], f'{cid}: page count mismatch')
    require(draft['split_policy']['held_out_company_corpus_ids'] == ['C08'], 'C08 must remain held out')
    require(draft['split_policy']['development_company_corpus_ids'] == ['C01','C02','C03','C04','C05','C06','C07'], 'all C01–C07 companies have development exposure')
    require(draft['split_policy']['new_question_corpus_ids'] == ['C01','C02','C03','C05','C06','C07'], 'invalid new question sources')
    require(draft['split_policy']['legacy_only_corpus_ids'] == ['C04'], 'C04 must remain legacy only')
    cases = draft['cases']
    require([c['id'] for c in cases] == [f'D{i:02}' for i in range(1,51)], 'expected ordered IDs D01–D50')
    counts = dict(Counter(c['primary_type'] for c in cases))
    require(counts == draft['target_primary_type_counts'] == draft['actual_primary_type_counts'], 'type count mismatch')
    checks = {'cases': len(cases), 'legacy_preserved': 0, 'new_cases': 0, 'source_pdfs_checked': len(sources),
              'evidence_excerpts_checked': 0, 'required_facts_checked': 0, 'new_cases_outside_selected_scope': 0}
    for case in cases:
        case_id = case['id']
        require(case['review_status'] == 'needs_human_review', f'{case_id}: cannot claim human approval')
        require(case['annotation']['draft_author'] == case['annotation']['annotator'] == 'assistant', f'{case_id}: draft author mismatch')
        require(case['annotation']['reviewer'] is None and case['annotation']['reviewed_at'] is None, f'{case_id}: false human review metadata')
        require(case['clause_cluster_id'] and case['question'] and case['required_facts'], f'{case_id}: incomplete question/cluster/facts')
        refs = case['document_refs']
        require(len(refs) == 1, f'{case_id}: expected one document scope in this draft')
        cid = refs[0]['corpus_id']
        require(refs[0]['sha256'] == sources[cid]['sha256'], f'{case_id}: source reference hash mismatch')
        scope = refs[0]['pdf_page_ranges'][0]
        if case_id in legacy_by_id:
            original = legacy_by_id[case_id]
            require(case['legacy_original_case'] == original, f'{case_id}: original legacy case changed')
            require(case['question'] == original['question'] and case['standard_answer'] == original['standardAnswer'], f'{case_id}: legacy question/answer changed')
            require(scope == legacy_scopes[original['documentId']], f'{case_id}: original scope changed')
            require(case['source_group'] == 'legacy_regression', f'{case_id}: incorrect legacy role')
            if case_id in {'D06','D17'}:
                require(case['expanded_scope_label_status'] == 'expanded_scope_relabel_pending', f'{case_id}: scope-dependent labels not flagged')
            checks['legacy_preserved'] += 1
        else:
            require(cid != 'C04', f'{case_id}: C04 cannot supply new questions')
            require(scope == sources[cid]['selected_new_annotation_range'], f'{case_id}: new question scope mismatch')
            if cid == 'C06':
                require(scope == [4,6], f'{case_id}: C06 unstructured table pages cannot be used')
            require(case['source_group'] == 'new_development_annotation', f'{case_id}: incorrect new role')
            checks['new_cases'] += 1
        evidence_ids = set()
        for evidence in case['evidence']:
            require(evidence['evidence_id'] not in evidence_ids, f'{case_id}: duplicate evidence id')
            evidence_ids.add(evidence['evidence_id'])
            require(evidence['corpus_id'] == cid, f'{case_id}: evidence/source mismatch')
            page = evidence['pdf_page_number_1_based']
            require(scope[0] <= page <= scope[1], f'{case_id}: evidence outside declared scope')
            key = cid, page
            if key not in page_texts:
                page_texts[key] = readers[cid].pages[page-1].extract_text() or ''
            text = page_texts[key]
            excerpt = evidence['exact_excerpt']
            require(excerpt and normalized(excerpt) in normalized(text), f'{case_id}: excerpt does not match original page')
            require(sha256(excerpt.encode('utf-8')) == evidence['excerpt_sha256'], f'{case_id}: excerpt SHA-256 mismatch')
            require(sha256(normalized(excerpt).encode('utf-8')) == evidence['normalized_excerpt_sha256'], f'{case_id}: normalized excerpt hash mismatch')
            span = evidence['source_text_span']
            require(text[span['start_0_based']:span['end_exclusive']] == excerpt, f'{case_id}: raw source span mismatch')
            require(evidence['table_row_and_column_if_needed'] is None, f'{case_id}: table evidence not permitted in this draft')
            if not case['expected_answerable']:
                require(evidence['evidence_role'] == 'related_context_only_not_proof_of_absence', f'{case_id}: related context cannot prove absence')
            checks['evidence_excerpts_checked'] += 1
        fact_ids = set()
        for fact in case['required_facts']:
            require(fact['fact_id'] not in fact_ids and fact['statement'], f'{case_id}: missing/duplicate fact')
            fact_ids.add(fact['fact_id'])
            for field in ['subject','conditions','exceptions','numbers_and_units','evidence_ids']:
                require(field in fact, f'{case_id}: missing fact field {field}')
            require(set(fact['evidence_ids']) <= evidence_ids, f'{case_id}: unknown evidence reference')
            if case['expected_answerable']:
                require(fact['evidence_ids'], f'{case_id}: answerable fact needs evidence mapping')
            else:
                require(fact['support_kind'] == 'absence_review_across_entire_declared_source_scope', f'{case_id}: absence verification kind missing')
            checks['required_facts_checked'] += 1
        if not case['expected_answerable']:
            require(case['refusal_reason_if_unanswerable'], f'{case_id}: refusal reason missing')
            parts = [(readers[cid].pages[n-1].extract_text() or '') for n in range(scope[0],scope[1]+1)]
            require(sha256('\n'.join(parts).encode('utf-8')) == case['absence_scope_text_sha256'], f'{case_id}: absence scope snapshot mismatch')
    require(checks['legacy_preserved'] == 20 and checks['new_cases'] == 30, 'legacy/new counts must be 20/30')
    return {'status':'provenance_and_structure_checks_passed', 'type_counts':counts,
            'checks':checks,'business_semantics_and_absence_labels':'needs_human_review',
            'model_run_performed':False,'sealed_test_material_read':False}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--root', type=Path, default=Path(__file__).resolve().parents[1])
    parser.add_argument('--draft', type=Path, default=Path('docs /语料扩充/开发集50题草案_20261009.json'))
    args = parser.parse_args()
    draft_path = args.draft if args.draft.is_absolute() else args.root / args.draft
    print(json.dumps(validate(args.root, draft_path), ensure_ascii=False, indent=2))


if __name__ == '__main__':
    main()
