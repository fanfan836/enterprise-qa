#!/usr/bin/env python3
"""Summarize completed runs and prepare blind, unscored human review packets."""
import argparse
import hashlib
import json
import random
import statistics
from collections import Counter, defaultdict
from pathlib import Path

from import_corpus_batch import write_json


def prepare(directory):
    progress = json.loads((directory / 'progress.json').read_text())
    if progress['status'] != 'completed_pending_manual_scoring' or progress.get('restoration') != 'verified':
        raise ValueError('All groups and restoration must finish before final preparation')
    expected_groups = {'A_FIXED_BM25', 'B_FIXED_VECTOR', 'C_FIXED_HYBRID', 'D_POLICY_HYBRID'}
    if len(progress['completed_groups']) != 4 or set(progress['completed_groups']) != expected_groups:
        raise ValueError('Exactly the four frozen groups must be completed')
    out = directory / '人工评分'
    out.mkdir(exist_ok=False)
    rows, summary = [], {}
    for gid in progress['completed_groups']:
        run = directory / gid / 'output'
        manifest = json.loads((run / 'manifest.json').read_text())
        results = json.loads((run / 'results.json').read_text())
        if len(results) != 240 or len({(r['id'], r['repeat']) for r in results}) != 240:
            raise ValueError(f'{gid}: expected 80 questions times 3 repeats')
        times = [r['wall_seconds'] for r in results]
        summary[gid] = {'planned': 240, 'retained': len(results),
                        'run_errors': sum(r['error'] is not None for r in results),
                        'statuses': dict(Counter((r.get('response') or {}).get('status', 'run_error') for r in results)),
                        'model_calls': manifest['trace_validation']['model_calls'],
                        'wall_seconds_median': statistics.median(times),
                        'wall_seconds_mean': statistics.mean(times),
                        'wall_seconds_max': max(times), 'manual_quality_scores': None}
        for result in results:
            opaque = hashlib.sha256(f"{gid}:{result['id']}:{result['repeat']}".encode()).hexdigest()[:16]
            result['blind_id'] = opaque
            result['group_id'] = gid
            rows.append(result)
    random.Random(20261010).shuffle(rows)
    write_json(out / '组别映射_评分后再看.json', [{'blind_id': r['blind_id'], 'group_id': r['group_id'],
                                               'repeat': r['repeat'], 'question_id': r['id']} for r in rows])
    scoring = []
    by_question = defaultdict(list)
    for result in rows:
        response = result.get('response') or {}
        scoring.append({'blind_id': result['blind_id'], 'question_id': result['id'],
                        'answerability': result['reference']['answerability'], 'score': None,
                        'required_fact_results': [], 'citation_support': None,
                        'unsupported_extra_claim': None, 'false_rejection': None,
                        'unsafe_answer': None, 'reviewer': None, 'reviewed_at': None,
                        'reviewer_reason': None, 'adjudication': None})
        by_question[result['id']].append(result)
    write_json(out / '评分记录.json', scoring)
    for qid, items in by_question.items():
        ref = items[0]['reference']
        lines = [f'# {qid} 人工盲化评分', '', '组别与轮次隐藏；先评分，再查看映射。', '',
                 '问题：' + ref['question'], '', '必要事实：', '']
        lines.extend('- ' + f for f in ref['required_facts'])
        for item in items:
            response = item.get('response') or {}
            lines += ['', '## 输出 ' + item['blind_id'], '',
                      '状态：' + response.get('status', 'run_error'), '',
                      '答案：' + response.get('answer', item.get('error') or '无答案'), '',
                      '实际引用（判定事实支持时先看这里）：', '', '```json',
                      json.dumps(response.get('evidences', []), ensure_ascii=False, indent=2), '```', '',
                      '分数（0/1/2；接口错误单列）：', '理由：', '']
        (out / (qid + '.md')).write_text('\n'.join(lines) + '\n')
    write_json(directory / '运行完整性汇总.json', {
        'meaning': '运行状态与成本统计；未人工评分，不代表正确率', 'groups': summary,
        'planned_total': 960, 'quality_scoring': 'pending', 'blind_packets': len(by_question)})
    return summary


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('directory', type=Path)
    args = parser.parse_args()
    print(json.dumps(prepare(args.directory), ensure_ascii=False, indent=2))


if __name__ == '__main__':
    main()
