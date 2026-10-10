#!/usr/bin/env python3
"""Additional development boundary probes; these are not a sealed thesis test set."""
import argparse
import hashlib
import json
from datetime import datetime, timezone
from pathlib import Path
from import_corpus_batch import LocalApi

ROOT = Path(__file__).resolve().parents[1]
OUT = ROOT / 'docs /实验留证/审批条件消融_20261010'
DOCUMENT = '57c25f3f-8e9c-4837-8276-8765aff76efc'
CASES = [
    ('APP-DEV-01', '中层副职请假3天，需要谁批准？', '三天以内由主管副总经理批准；三天本身不触发超过三天的追加总经理审批。'),
    ('APP-DEV-02', '中层副职请假4天，需要谁批准？', '主管副总经理批准，超过三天还须总经理批准。'),
    ('APP-DEV-03', '中层副职请事假4天，需要哪些审批和备案？', '主管副总经理、追加总经理批准；超过三天的事假还须人力资源管理部门审批备案。'),
    ('APP-DEV-04', '一般职工请事假2天，需要总经理批准吗？', '一般职工经班组、车间（部、室）行政主管领导批准；不能套用中层副职或高管审批要求。'),
]

def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--output-dir', required=True)
    parser.add_argument('--focus-enabled', action='store_true', help='Record the actual backend flag configured before this run')
    args = parser.parse_args()
    output = OUT / args.output_dir
    output.mkdir(parents=True, exist_ok=False)
    api = LocalApi('http://127.0.0.1:8080')
    api.call('POST', '/api/auth/login', {'username': 'admin', 'password': 'admin123'})
    source = api.call('GET', '/api/documents/' + DOCUMENT)
    manifest = {'started_at': datetime.now(timezone.utc).isoformat(), 'kind': 'development_not_held_out',
                'scope': 'single_document', 'document_id': DOCUMENT, 'original_filename': source['originalFilename'],
                'index_version_key': source['indexVersionKey'], 'chunk_count': source['chunkCount'],
                'approval_answer_focus_enabled': args.focus_enabled, 'top_k': 5,
                'runner_sha256': hashlib.sha256(Path(__file__).read_bytes()).hexdigest(),
                'questions': [{'id': cid, 'question': q, 'reference': ref, 'source_pdf_page': 4} for cid, q, ref in CASES]}
    (output/'运行配置.json').write_text(json.dumps(manifest, ensure_ascii=False, indent=2))
    results = []
    for cid, question, reference in CASES:
        response = api.call('POST', '/api/documents/' + DOCUMENT + '/ask', {'question': question, 'topK': 5})
        result = {'id': cid, 'question': question, 'reference': reference,
                  'completed_at': datetime.now(timezone.utc).isoformat(), 'response': response, 'manual_grade': 'pending'}
        (output/(cid+'.json')).write_text(json.dumps(result, ensure_ascii=False, indent=2))
        results.append(result)
        print(json.dumps({'id': cid, 'answer': response['answer']}, ensure_ascii=False), flush=True)
    (output/'汇总.json').write_text(json.dumps(results, ensure_ascii=False, indent=2))

if __name__ == '__main__':
    main()
