#!/usr/bin/env python3
"""Comparison development probes: explicitly excluded from the final thesis test set."""
import argparse
import hashlib
import json
from datetime import datetime, timezone
from pathlib import Path
from import_corpus_batch import LocalApi

ROOT = Path(__file__).resolve().parents[1]
OUT = ROOT / 'docs /实验留证/审批个案拆分_20261010'
DOCUMENT = '57c25f3f-8e9c-4837-8276-8765aff76efc'
CASES = [
    ('COMP-DEV-01', '中层副职请事假2天与4天的审批和备案有什么不同？', '2天由主管副总经理批准；4天还须总经理批准，并须人力资源管理部门审批备案。'),
    ('COMP-DEV-02', '中层副职请假3天与4天的审批有什么不同？', '3天由主管副总经理批准；4天由主管副总经理批准并追加总经理批准。'),
    ('COMP-DEV-03', '中层正职请假2天与4天的审批有什么不同？', '中层正职两个时长均须总经理批准；假别不明确，不无条件添加特定假别备案。'),
    ('COMP-DEV-04', '一般职工请事假2天与4天的审批有什么不同？', '2天经班组、车间（部、室）行政主管批准；4天还需人力资源管理部门审批备案。'),
]

def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--output-dir', required=True)
    parser.add_argument('--decomposition-enabled', action='store_true')
    parser.add_argument('--condition-check-enabled', action='store_true', help='Record the configured server flag; does not change server settings')
    args = parser.parse_args()
    output = OUT / args.output_dir
    output.mkdir(parents=True, exist_ok=False)
    api = LocalApi('http://127.0.0.1:8080')
    api.call('POST', '/api/auth/login', {'username': 'admin', 'password': 'admin123'})
    document = api.call('GET', '/api/documents/' + DOCUMENT)
    manifest = {'started_at': datetime.now(timezone.utc).isoformat(), 'kind': 'development_not_held_out',
                'scope': 'single_document', 'document_id': DOCUMENT, 'top_k': 5,
                'index_version_key': document['indexVersionKey'], 'chunk_count': document['chunkCount'],
                'approval_answer_focus_enabled': True, 'approval_threshold_check_enabled': True,
                'approval_case_decomposition_enabled': args.decomposition_enabled,
                'approval_condition_check_enabled': args.condition_check_enabled,
                'runner_sha256': hashlib.sha256(Path(__file__).read_bytes()).hexdigest(),
                'questions': [{'id': cid, 'question': q, 'reference': ref, 'source_pdf_page': 4} for cid,q,ref in CASES]}
    (output/'运行配置.json').write_text(json.dumps(manifest, ensure_ascii=False, indent=2))
    results = []
    for cid,question,reference in CASES:
        response = api.call('POST','/api/documents/'+DOCUMENT+'/ask',{'question':question,'topK':5})
        result = {'id':cid,'question':question,'reference':reference,
                  'completed_at':datetime.now(timezone.utc).isoformat(),'response':response,'manual_grade':'pending'}
        (output/(cid+'.json')).write_text(json.dumps(result,ensure_ascii=False,indent=2))
        results.append(result)
        print(json.dumps({'id':cid,'answer':response['answer']},ensure_ascii=False),flush=True)
    (output/'汇总.json').write_text(json.dumps(results,ensure_ascii=False,indent=2))

if __name__ == '__main__':
    main()
