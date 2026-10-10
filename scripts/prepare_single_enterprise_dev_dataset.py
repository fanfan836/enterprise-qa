#!/usr/bin/env python3
"""Convert the already-used Xinghua questions to the batch runner development schema."""
import json
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
QUESTIONS = ROOT / 'docs /语料扩充/巨潮官方核验_20261010/开发核验问题_非正式测试.json'
ARCHIVE = ROOT / 'docs /语料扩充/巨潮官方核验_20261010/表格模式索引_v1.json'
OUTPUT = ROOT / 'docs /实验留证/单企业开发回归题_20261010.json'
TOPIC = {'考勤': 'XH-ATT', '劳动人事': 'XH-HR', '工资': 'XH-PAY', '差旅': 'XH-TRAVEL'}


def main():
    rows = json.loads(QUESTIONS.read_text(encoding='utf-8'))
    sources = {row['corpus_id']: row['after'] for row in json.loads(ARCHIVE.read_text(encoding='utf-8'))}
    output = {
        'kind': 'development',
        'knowledge_base_id': '1881cca5-efc5-42a6-a353-2dbf6b324bef',
        'top_k': 5,
        'purpose': 'Already-used questions for pipeline regression only; never independent accuracy.',
        'documents': [{'corpus_id': corpus, 'document_id': source['id'],
            'file_sha256': source['fileHash']} for corpus, source in sources.items()],
        'questions': []
    }
    for row in rows:
        corpus = TOPIC[row['source_topic']]
        output['questions'].append({
            'id': row['id'], 'document_id': sources[corpus]['id'], 'corpus_id': corpus,
            'question': '仅依据所选公开制度：' + row['question'],
            'source_pages': [row['pdf_page']], 'required_facts': [row['reference_answer']],
            'reference_review_status': 'development', 'manual_score': None,
            'purpose': row['purpose']
        })
    OUTPUT.write_text(json.dumps(output, ensure_ascii=False, indent=2) + '\n', encoding='utf-8')
    print(f'Prepared {len(rows)} development questions in {OUTPUT}')


if __name__ == '__main__':
    main()
