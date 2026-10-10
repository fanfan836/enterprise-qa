#!/usr/bin/env python3
"""Prepare source-preserving Xinghua articles and a local API import manifest.

Derived clauses are review artifacts, not a replacement for the original PDFs.
The live application keeps its existing fixed-length baseline chunker.
"""
import hashlib
import json
import re
from pathlib import Path
from pypdf import PdfReader

ROOT = Path(__file__).resolve().parents[1]
OUT = ROOT / 'docs /语料扩充/巨潮官方核验_20261010'
ENTITY = '陕西兴化化学股份有限公司'
CORE = [
    ('XH-ATT', '考勤管理制度', '兴化股份_制度原件_202103.pdf', '2021-03-25', 2),
    ('XH-HR', '劳动人事管理制度', '兴化股份_劳动人事管理制度_20210325.pdf', '2021-03-25', 2),
    ('XH-PAY', '工资管理制度', '兴化股份_工资管理制度_20201231.pdf', '2020-12-31', 1),
    ('XH-TRAVEL', '差旅费管理办法', '兴化股份_差旅费管理办法_202410.pdf', '2024-10-31', 2),
]


def write(name, data):
    (OUT / name).write_text(json.dumps(data, ensure_ascii=False, indent=2) + '\n')


def main():
    acquired = json.loads((OUT / '获取记录.json').read_text())
    sources, clauses = [], []
    for cid, title, filename, date, start in CORE:
        path = OUT / filename
        digest = hashlib.sha256(path.read_bytes()).hexdigest()
        metadata = next(row for row in acquired if row['sha256'] == digest)
        reader = PdfReader(path)
        sources.append(dict(corpus_id=cid, local_pdf=str(path.relative_to(ROOT)),
                            upload_filename=f'{ENTITY}_{title}_公开版{date}.pdf',
                            sha256=digest, pages=len(reader.pages), selected_range=[start, len(reader.pages)],
                            source_url=metadata['url'], disclosure_date=date,
                            knowledge_base_name='兴化股份｜公开制度研究',
                            knowledge_base_description='陕西兴化化学股份有限公司公开制度版本研究。考勤/人事2021、工资2020、差旅2024；未核实2026现行效力。差旅为上限，子公司细则另核。',
                            publish=True, current_effectiveness_verified=False))
        current = None
        for number, page in enumerate(reader.pages, 1):
            if number < start:
                continue
            text = page.extract_text() or ''
            # Remove only standalone printed page counters, preserving PDF location metadata.
            text = re.sub(r'^\s*\d+\s*/\s*\d+\s*$', '', text, flags=re.M)
            if cid == 'XH-TRAVEL' and number >= 6:
                continue  # Tables are stored separately; never attach them to the final article.
            for line in text.splitlines():
                line = line.strip()
                if not line:
                    continue
                match = re.match(r'^第[一二三四五六七八九十百零〇]+条', line)
                chapter = re.match(r'^第[一二三四五六七八九十]+章', line)
                if match:
                    current = dict(id=f'{cid}-{len([c for c in clauses if c["document_id"] == cid])+1:03}',
                                   document_id=cid, document_title=title, enterprise=ENTITY,
                                   article=match.group(), source_pdf=filename, source_url=metadata['url'],
                                   disclosure_date=date, pdf_pages=[number], lines=[],
                                   status='derived_pending_full_review')
                    clauses.append(current)
                if chapter:
                    current = None
                if current:
                    if number not in current['pdf_pages']:
                        current['pdf_pages'].append(number)
                    current['lines'].append(line)
        for item in clauses:
            if item['document_id'] == cid:
                item['text'] = '\n'.join(item.pop('lines'))
    write('核心导入清单.json', dict(enterprise=ENTITY, sources=sources))
    write('条款整理_待复核.json', clauses)
    rows=[]
    for region, amounts in [('一线城市（北京、上海、广州、深圳）',[850,700,550]), ('省外其他城市',[700,550,450]), ('省内城市',[450,400,350])]:
        for rank, amount in zip(['公司领导','公司副总师、中层干部','其他员工'],amounts):
            rows.append(dict(enterprise=ENTITY,document_id='XH-TRAVEL',disclosure_date='2024-10-31',
                             source_pdf='兴化股份_差旅费管理办法_202410.pdf',pdf_page=7,
                             region=region,employee_level=rank,upper_limit=amount,unit='元/人·天',
                             qualification='公开文本为上限；单位实施细则另核，集团内部酒店按结算价格据实报销。',
                             verification='manual_visual_checked'))
    write('住宿表结构化_人工复核.json',rows)
    print(json.dumps(dict(sources=len(sources), clauses=len(clauses), lodging_rows=len(rows),
                          indexed_pages=sum(s['selected_range'][1]-s['selected_range'][0]+1 for s in sources)),ensure_ascii=False))


if __name__ == '__main__':
    main()
