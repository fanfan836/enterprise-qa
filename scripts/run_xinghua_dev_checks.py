#!/usr/bin/env python3
"""Run development checks against only the Xinghua KB; not a thesis test set."""
import argparse
import hashlib
import json
import subprocess
import sys
import time
import urllib.request
from datetime import datetime, timezone
from pathlib import Path
from import_corpus_batch import LocalApi

ROOT=Path(__file__).resolve().parents[1]
OUT=ROOT/'docs /语料扩充/巨潮官方核验_20261010'

def main():
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--output-dir', default='开发基线结果')
    args=parser.parse_args()
    checkpoint=json.loads((OUT/'导入检查点.json').read_text())['sources']
    kb=checkpoint['XH-ATT']['knowledge_base_id']
    docs={s['document_id'] for s in checkpoint.values()}
    questions=json.loads((OUT/'开发核验问题_非正式测试.json').read_text())
    # Source-checked completion of the previously unfinished card.
    questions[7].update(pdf_page=2,reference_answer='第九条：身份证、毕业证、技能等级证等相关证件，不得借用或伪造证件。',verification='manual_source_checked')
    (OUT/'开发核验问题_非正式测试.json').write_text(json.dumps(questions,ensure_ascii=False,indent=2))
    api=LocalApi('http://127.0.0.1:8080')
    api.call('POST','/api/auth/login',{'username':'admin','password':'admin123'})
    result_dir=OUT/args.output_dir
    if (result_dir/'汇总.json').exists():
        raise ValueError('Result directory already contains a run; choose a new --output-dir')
    result_dir.mkdir(parents=True,exist_ok=True)
    code_paths=list((ROOT/'backend/src/main/java').rglob('*.java')) + list((ROOT/'backend/src/main/resources').rglob('*.json')) + [Path(__file__).resolve()]
    code_hashes={str(p.relative_to(ROOT)):hashlib.sha256(p.read_bytes()).hexdigest() for p in code_paths}
    manifest=dict(started_at=datetime.now(timezone.utc).isoformat(),
                  git_head=subprocess.check_output(['git','rev-parse','HEAD'],cwd=ROOT,text=True).strip(),
                  code_sha256=code_hashes,knowledge_base_id=kb,retrieval_top_k=5,
                  documents=[api.call('GET','/api/documents/'+doc) for doc in sorted(docs)],
                  questions_sha256=hashlib.sha256((OUT/'开发核验问题_非正式测试.json').read_bytes()).hexdigest(),
                  screenshot_status='pending_UI_capture',experiment_kind='development_not_held_out')
    (result_dir/'运行配置.json').write_text(json.dumps(manifest,ensure_ascii=False,indent=2))
    results=[]
    for q in questions:
        start=time.monotonic();events=[];done=None;error=None
        try:
            body=json.dumps(dict(question=q['question'],topK=5,knowledgeBaseId=kb),ensure_ascii=False).encode()
            req=urllib.request.Request(api.base+'/api/qa/ask/stream',data=body,method='POST',headers={'Content-Type':'application/json','Accept':'text/event-stream'})
            with api.opener.open(req,timeout=180) as resp:
                event='';data=[]
                for raw in resp:
                    line=raw.decode('utf-8').rstrip('\r\n')
                    if line.startswith('event:'):event=line[6:].strip()
                    elif line.startswith('data:'):data.append(line[5:].lstrip())
                    elif not line and data:
                        payload='\n'.join(data);events.append(dict(event=event,data=payload))
                        if event=='done':done=json.loads(payload)
                        if event=='error':error=payload
                        event='';data=[]
        except Exception as exc:error=str(exc)
        references=(done or {}).get('candidates',[])+(done or {}).get('evidences',[])
        foreign=[e for e in references if e.get('documentId') not in docs]
        result=dict(id=q['id'],question=q['question'],reference_answer=q['reference_answer'],knowledge_base_id=kb,
                    completed_at=datetime.now(timezone.utc).isoformat(),
                    wall_seconds=round(time.monotonic()-start,2),response=done,error=error,
                    foreign_evidence=foreign,manual_grade='pending',purpose='development_baseline_not_formal_experiment')
        (result_dir/(q['id']+'.json')).write_text(json.dumps(result,ensure_ascii=False,indent=2))
        results.append(result)
        (result_dir/'汇总.json').write_text(json.dumps(results,ensure_ascii=False,indent=2))
        print(json.dumps(dict(id=q['id'],seconds=result['wall_seconds'],error=error,answer=(done or {}).get('answer'),foreign_evidence=len(foreign)),ensure_ascii=False),flush=True)
    # Admin import must not broaden employee access.
    employee=LocalApi('http://127.0.0.1:8080')
    employee.call('POST','/api/auth/login',{'username':'employee','password':'employee123'})
    accessible=employee.call('GET','/api/knowledge-bases/accessible')
    boundary=dict(knowledge_base_id=kb,accessible_to_employee=any(b['id']==kb for b in accessible),accessible_kbs=[b['id'] for b in accessible])
    (result_dir/'权限边界核验.json').write_text(json.dumps(boundary,ensure_ascii=False,indent=2))
    print(json.dumps(boundary,ensure_ascii=False),flush=True)
    manifest['completed_at']=datetime.now(timezone.utc).isoformat()
    manifest['response_chat_models']=sorted({r['response']['chatModel'] for r in results if r.get('response')})
    (result_dir/'运行配置.json').write_text(json.dumps(manifest,ensure_ascii=False,indent=2))

if __name__=='__main__':main()
