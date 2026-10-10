#!/usr/bin/env python3
"""Create four human-review packets from the unexecuted proposed split."""
import json
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
CANDIDATES = ROOT / 'docs /实验留证/独立题集候选_20261010.json'
SPLIT = ROOT / 'docs /实验留证/独立题集拟封存划分_20261010.json'
OUTPUT = ROOT / 'docs /实验留证/独立题集人工复核_20261010'
CORPUS_NAMES = {'XH-ATT': '考勤管理制度', 'XH-HR': '劳动人事管理制度',
                'XH-PAY': '工资管理制度', 'XH-TRAVEL': '差旅费管理办法'}
PDF_FILES = {
    'XH-ATT': ROOT / 'docs /语料扩充/巨潮官方核验_20261010/兴化股份_制度原件_202103.pdf',
    'XH-HR': ROOT / 'docs /语料扩充/巨潮官方核验_20261010/兴化股份_劳动人事管理制度_20210325.pdf',
    'XH-PAY': ROOT / 'docs /语料扩充/巨潮官方核验_20261010/兴化股份_工资管理制度_20201231.pdf',
    'XH-TRAVEL': ROOT / 'docs /语料扩充/巨潮官方核验_20261010/兴化股份_差旅费管理办法_202410.pdf'}


def main():
    if (OUTPUT / '复核决定.json').exists():
        raise ValueError('Existing review packets must not be overwritten; use a new output directory')
    candidates = {q['id']: q for q in json.loads(CANDIDATES.read_text(encoding='utf-8'))['questions']}
    split = json.loads(SPLIT.read_text(encoding='utf-8'))
    selected = [candidates[row['id']] for row in split['selected']]
    if len(selected) != 80 or any(q['reference_review_status'] != 'pending_human' for q in selected):
        raise ValueError('Review packets require exactly 80 still-pending candidates')
    OUTPUT.mkdir(parents=True, exist_ok=True)
    decisions = {'status': 'review_in_progress', 'primary_reviewer': 'project_author_user',
        'assigned_at': '2026-10-10', 'source_split_sha256': __import__('hashlib').sha256(SPLIT.read_bytes()).hexdigest(),
        'instructions': 'Set decision only after checking the supplied archived source. Approved, revise or exclude.',
        'items': [{'id': q['id'], 'decision': None, 'corrected_required_facts': None,
                   'review_note': None, 'reviewed_at': None} for q in selected]}
    (OUTPUT / '复核决定.json').write_text(json.dumps(decisions, ensure_ascii=False, indent=2) + '\n', encoding='utf-8')
    overview = ['# 独立题集人工复核总览', '',
        '先在本表快速检查问题与必答事实；有疑问时按批次打开完整原文。通过后仍需把决定记入复核决定.json，勾选Markdown本身不等于机器可验证的冻结记录。', '',
        '|批次|ID|制度|类型|原PDF页|问题|拟定必答事实|决定|',
        '|---:|---|---|---|---|---|---|---|']
    for index, q in enumerate(selected):
        overview.append('|'+ '|'.join([str(index // 20 + 1), q['id'], CORPUS_NAMES[q['corpus_id']],
            q['answerability'], ','.join(map(str, q['source_pages'])) or '全文',
            q['question'].replace('|', '｜'), '；'.join(q['required_facts']).replace('|', '｜'), '待复核'])+'|')
    (OUTPUT / '复核总览.md').write_text('\n'.join(overview) + '\n', encoding='utf-8')
    for batch_index in range(4):
        batch = selected[batch_index * 20:(batch_index + 1) * 20]
        lines = [f'# 独立题集人工复核 第{batch_index + 1}批（20题）', '',
            '复核人：项目作者。状态：待复核。这里只核对题目和参考依据，不查看任何模型答案。', '',
            '每题勾选一个结果：通过、修改或排除。修改时直接写出正确的必答事实；资料缺失题需要确认整份所选制度是否确实没有给出具体答案。', '']
        for q in batch:
            lines += [f"## {q['id']}　{CORPUS_NAMES[q['corpus_id']]}", '',
                f"问题：{q['question']}", '',
                f"拟定必答事实：{'；'.join(q['required_facts'])}", '',
                f"条款组：{q['clause_group']}　可回答性：{q['answerability']}", '',
                f"[打开对应原始PDF](<{PDF_FILES[q['corpus_id']]}>)", '']
            if q['answerability'] == 'answerable':
                lines += [f"原PDF页码：{', '.join(map(str, q['source_pages']))}", '',
                          '相关归档页原文：', '', '```text', q['source_page_text'].strip(), '```', '']
            else:
                lines += ['核对范围：所选制度全文', '',
                    f"已做零命中检索词：{'、'.join(q['absence_search_terms'])}", '',
                    '注意：零命中只能辅助定位，仍需检查同义表述。通过表示“只能回答所选制度未规定”，不表示现实中没有规定。', '']
            lines += ['- [ ] 通过', '- [ ] 修改：', '- [ ] 排除：', '', '复核备注：', '', '---', '']
        path = OUTPUT / f'第{batch_index + 1}批_20题.md'
        path.write_text('\n'.join(lines) + '\n', encoding='utf-8')
    print(f'Prepared 4 packets and {len(decisions["items"])} pending decisions in {OUTPUT}')


if __name__ == '__main__':
    main()
