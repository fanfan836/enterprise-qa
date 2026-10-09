#!/usr/bin/env python3
"""Freeze an evaluation run and generate annotated, traceable HTML figure views.
Screenshots are captured separately through the browser; original results are never rewritten.
"""
import argparse
import datetime as dt
import hashlib
import html
import json
import shutil
import subprocess
import zipfile
from pathlib import Path
from zoneinfo import ZoneInfo

ROOT = Path(__file__).resolve().parents[1]
TZ = ZoneInfo('Asia/Shanghai')

def sha(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()

def read(path):
    return json.loads(path.read_text())

def esc(value):
    return html.escape(str(value), quote=True)

def highlighted(text, phrases):
    result = esc(text)
    for phrase in sorted(set(phrases), key=len, reverse=True):
        result = result.replace(esc(phrase), '<mark>' + esc(phrase) + '</mark>')
    return result

def freeze(src, dest):
    dest.parent.mkdir(parents=True, exist_ok=True)
    if dest.exists() and sha(src) != sha(dest):
        raise SystemExit('拒绝覆盖不同内容的原始材料：' + str(dest))
    if not dest.exists():
        shutil.copy2(src, dest)

CSS = '''
:root{font-family:"PingFang SC","Microsoft YaHei",sans-serif;color:#182431;background:#eaf0f4;font-size:16px}
*{box-sizing:border-box}body{margin:0;padding:24px 16px}main{max-width:1120px;margin:auto;background:white;border:1px solid #d6e0e8;border-radius:12px;padding:30px}
a{color:#185d85}h1{font-size:26px;line-height:1.45;margin:12px 0 14px}h2{font-size:19px;margin:0 0 12px}h3{font-size:17px;margin:0 0 10px}p{line-height:1.8;margin:10px 0}small,.muted{color:#526675;line-height:1.65}.tag{display:inline-block;font-size:13px;background:#e8f3fa;border:1px solid #bad7e9;padding:5px 9px;border-radius:5px;margin-right:6px}
.meta{display:grid;grid-template-columns:1fr 1fr;gap:8px 16px;padding:14px;background:#f4f7f9;border:1px solid #d8e1e8;border-radius:7px;font-size:14px;line-height:1.75}.label{color:#637382}
.pair{display:grid;grid-template-columns:1fr 1fr;gap:16px;margin:18px 0}.panel{border:1px solid #cbd8e2;border-top:4px solid #357a9e;border-radius:6px;padding:16px}.actual{border-top-color:#b44e38}.text{font-size:16px;line-height:1.95;overflow-wrap:anywhere;white-space:pre-wrap}.note{background:#fff5e8;border:1px solid #e7c79b;border-radius:6px;padding:13px 16px;margin:15px 0;line-height:1.85}
mark{background:#ffe4a6;color:inherit;border-bottom:2px solid #ad641c;padding:0 2px}.metrics{display:grid;grid-template-columns:1fr 1fr;gap:12px;margin:18px 0}.metric{border:1px solid #d1dce4;border-radius:6px;padding:15px}.value{font-size:29px;font-weight:650;margin:9px 0}.metric p{font-size:14px}
.data-table{border-collapse:collapse;width:100%;font-size:14px;margin:16px 0}.data-table th,.data-table td{text-align:left;vertical-align:top;border:1px solid #d6e0e7;padding:10px;line-height:1.65}.data-table th{background:#f0f5f8}.flag{color:#a5412c;font-weight:600}.evidence{font-size:14px;white-space:pre-wrap;line-height:1.9;border-left:3px solid #7492a8;background:#f6f8fa;padding:12px 14px;margin:15px 0}.caption{border-top:1px solid #dbe4ea;margin-top:22px;padding-top:14px;font-size:14px;line-height:1.85}.source-img{width:100%;height:auto;display:block;border:1px solid #dce3e8}.links{line-height:2.2}.mono{font-family:monospace;font-size:12px;overflow-wrap:anywhere}.shot{position:relative;margin:15px 14px}.pin{position:absolute;width:27px;height:27px;border:2px solid white;border-radius:50%;background:#a94630;color:white;text-align:center;font-weight:700;line-height:23px;box-shadow:0 0 0 1px #a94630}.footer{margin-top:18px;font-size:12px;color:#637382;line-height:1.8}
@media(max-width:760px){main{padding:20px}.pair{grid-template-columns:1fr}h1{font-size:23px}.meta{grid-template-columns:1fr}.data-table{font-size:13px}.data-table th,.data-table td{padding:8px}}
@media print{body{background:white;padding:0}main{border:0;max-width:none}.navigation{display:none}}
'''

def main():
    parser = argparse.ArgumentParser()
    parser.add_argument('--result', type=Path, default=ROOT/'docs /评测基线-dev-v1/hybrid-top5-api-repeat.json')
    parser.add_argument('--config', type=Path, default=ROOT/'docs /评测基线-dev-v1/baseline-config.json')
    parser.add_argument('--dataset', type=Path, default=ROOT/'backend/src/main/resources/eval/development-set-v1.json')
    parser.add_argument('--archive-id', default='B01_dev-v1_hybrid_top5_20261009')
    parser.add_argument('--pdftoppm', type=Path, default=Path('/Users/a1234/.cache/codex-runtimes/codex-primary-runtime/dependencies/bin/override/pdftoppm'))
    args = parser.parse_args()
    if Path(args.archive_id).name != args.archive_id or args.archive_id in ('.','..'):
        raise SystemExit('归档ID必须是单一目录名')
    result, config, dataset = map(read, (args.result, args.config, args.dataset))
    if result['totalCases'] != len(result['results']) or result['testSetVersion'] != dataset['version']:
        raise SystemExit('结果数量或题集版本不匹配')
    if set(x['caseId'] for x in result['results']) != set(x['id'] for x in dataset['cases']):
        raise SystemExit('题号不匹配')
    completed = dt.datetime.fromisoformat(result['runAt'].replace('Z','+00:00')).astimezone(TZ)
    now = dt.datetime.now(TZ)
    archive = ROOT/'docs /论文实验归档'/args.archive_id
    if (archive/'归档清单.json').exists():
        now = dt.datetime.fromisoformat(read(archive/'归档清单.json')['createdAt'])
    originals, view, shots = archive/'原始材料', archive/'展示', archive/'截图'
    for folder in (originals,view/'assets',shots): folder.mkdir(parents=True,exist_ok=True)
    freeze(args.result, originals/'实验结果.json')
    freeze(args.config, originals/'实验配置.json')
    freeze(args.dataset, originals/'开发集.json')
    original_ui = ROOT/'docs /评测基线-dev-v1/评估页首轮结果.jpg'
    freeze(original_ui, originals/'UI首轮界面原图.jpg')
    freeze(original_ui, view/'assets/UI首轮界面原图.jpg')
    pdf_paths={}
    for document in config['documents']:
        pdf=ROOT/'backend/data/files'/f"{document['id']}.pdf"
        if sha(pdf)!=document['fileHash']: raise SystemExit('PDF版本已变化：'+document['originalFilename'])
        frozen=originals/'PDF'/pdf.name;freeze(pdf,frozen);pdf_paths[document['id']]=frozen
        freeze(ROOT/'backend/data/metadata'/f"{document['id']}.json", originals/'文档元数据'/f"{document['id']}.json")
    for file, expected in config['sourceCodeSha256'].items():
        if sha(ROOT/file)!=expected: raise SystemExit('实验代码/题集已变化，请使用当时的版本：'+file)
    patch=originals/'相关代码改动.patch'
    if not patch.exists():
        patch.write_bytes(subprocess.check_output(['git','diff','--binary','--','backend/src','backend/pom.xml','frontend/src','frontend/package.json','frontend/package-lock.json'],cwd=ROOT))
    source_zip=originals/'当前相关源码快照.zip'
    if not source_zip.exists():
        with zipfile.ZipFile(source_zip,'w',zipfile.ZIP_DEFLATED) as z:
            for folder in ('backend/src','frontend/src'):
                for file in sorted((ROOT/folder).rglob('*')):
                    if file.is_file(): z.write(file,file.relative_to(ROOT))
            for name in ('backend/pom.xml','frontend/package.json','frontend/package-lock.json','scripts/archive_eval_experiment.py'):
                file=ROOT/name
                if file.exists():z.write(file,name)
    cases={c['id']:c for c in dataset['cases']}; rows={r['caseId']:r for r in result['results']}
    figures=[]
    timestamp=completed.strftime('%Y-%m-%d %H:%M:%S')+'（北京时间）'
    metadata=f'''<div class="meta"><div><span class="label">实验编号：</span>{esc(args.archive_id)} · H2</div><div><span class="label">运行完成：</span>{esc(timestamp)}</div><div><span class="label">题集：</span>{esc(result['testSetVersion'])} · 开发集 · {result['totalCases']}题</div><div><span class="label">检索：</span>{esc(result['retrievalMode'])} · topK={result['topK']}</div><div><span class="label">生成模型：</span>{esc(result['chatModel'])}</div><div><span class="label">嵌入模型：</span>{esc(result['embeddingModel'])}</div></div>'''
    def page(number,title,content,caption,case_ids=(),kind='derived_result_view'):
        filename=f'{number:02}_{title}.html'
        material_label = 'H1原始界面图' if kind=='annotated_original_ui' else 'H2原始JSON'
        material_hash = sha(original_ui) if kind=='annotated_original_ui' else sha(args.result)
        html_page=f'''<!doctype html><html lang="zh-CN"><meta charset="utf-8"><meta name="viewport" content="width=device-width, initial-scale=1"><title>{esc(title)}</title><style>{CSS}</style><body><main><div class="tag">B01-{number:02}</div><div class="tag">{'原始界面截图及外部标注' if kind=='annotated_original_ui' else '实测结果存档视图'}</div><h1>{esc(title)}</h1>{metadata if kind!='annotated_original_ui' else ''}{content}<div class="caption"><b>建议图注：</b>{esc(caption)}</div><div class="footer">{'本图中的截图属于首轮UI运行H1，与H2完整JSON分开归档。' if kind=='annotated_original_ui' else '回答、候选与指标来自H2原始JSON；标注为助手初审，人工确认待完成。该图是存档视图，不是运行当时的系统界面截图。'}<br>归档/制图时间：{now.strftime('%Y-%m-%d %H:%M:%S')}（北京时间） · {material_label} SHA-256：<span class="mono">{material_hash}</span></div></main></body></html>'''
        (view/filename).write_text(html_page)
        figures.append(dict(id=f'B01-{number:02}',title=title,html='展示/'+filename,screenshot=f'截图/B01-{number:02}.jpg',kind=kind,caseIds=list(case_ids),experimentRun='H1' if kind=='annotated_original_ui' else 'H2',caption=caption,completedAt=result['runAt'] if kind!='annotated_original_ui' else None,annotationAuthor='Codex初审',humanConfirmed=False))
    content='''<p class="muted">原始图像逐字节保留；编号与说明位于图像外层。该图用于说明界面布局，不作为完整实验结果表。</p><div class="shot"><img class="source-img" src="assets/UI首轮界面原图.jpg"><span class="pin" style="top:31%;left:-14px">1</span><span class="pin" style="top:64%;right:-14px">2</span><span class="pin" style="top:77%;left:-14px">3</span></div><div class="note">① 开发集20题及题目展开区域。<br>② 检索模式与运行/导出操作区。<br>③ 结果与人工复核区域。首轮指标：关键词辅助15/20、证据页覆盖100%、平均总耗时5003ms；原图没有完整展示这些指标。</div>'''
    page(0,'首轮系统界面存档',content,'图X-X 评估模块界面及操作区域。原始截图对应首轮UI运行H1；外层编号为归档时添加的说明。',kind='annotated_original_ui')
    items=[('依据状态一致',f"{result['groundedMatchCount']}/{result['totalCases']}",'仅比较模型自报状态'),('拒答状态一致',f"{result['refusalMatchCount']}/{result['totalCases']}",'仅比较是否拒答'),('关键词辅助通过',f"{result['keywordPassCount']}/{result['totalCases']}",'同义组检查，不能代表答案正确率'),('检索证据页覆盖',f"{result['avgEvidencePageCoverage']*100:.0f}%",'18道有证据页标注的题，按页覆盖计算')]
    content='<div class="metrics">'+''.join(f'<div class="metric"><h3>{esc(a)}</h3><div class="value">{esc(b)}</div><p class="muted">{esc(c)}</p></div>' for a,b,c in items)+'</div>'
    content+=f'<p>平均检索：{result["avgRetrievalMs"]:.1f} ms；平均生成：{result["avgGenerationMs"]:.1f} ms；平均总耗时：{result["avgTotalMs"]:.1f} ms。</p><div class="note"><b>标注①：</b>证据页覆盖100%仍可能出现错误结论和引用偏移。<br><b>标注②：</b>人工答案正确率尚未确认；不能将这些指标写成“准确率100%”。</div>'
    content+='<table class="data-table"><tr><th>题号</th><th>关键词检查</th><th>需要进一步复核的现象</th></tr>'
    for cid,note in [('D03','跨页条款只引用后半页'),('D08','三日前被改为三个工作日'),('D11','答案与所引用报告条款不完全一致'),('D19','卧铺/硬座条件混用，串入审批条件')]:
        content+=f'<tr><td>{cid}</td><td>{"通过" if rows[cid]["keywordPass"] else "未通过"}</td><td>{esc(note)}</td></tr>'
    content+='</table>'
    page(1,'开发集基线指标汇总',content,'图X-X H2开发集基线评估汇总。采用hybrid检索、topK=5；图示为实测JSON生成的存档视图，辅助指标不等于答案正确率。')
    annotations={
      'D08':('审计通知的时间单位错误',['3个工作日'],['三日前'],'① 原文是“三日前”，没有“工作日”。② 回答增加了工作日单位，改变时间含义。③ 应保留原文单位并核对例外审批。'),
      'D19':('卧铺补助的适用条件串用',['7小时超过6小时','审批权限领导签字批准'],['火车硬座'],'① 应检查硬座与卧铺的适用对象。② 7小时超过6小时不能解释为何卧铺不直接适用。③ 审批要求来自片段开头的相邻交通工具条款，不能移用到本条补助规则。'),
      'D11':('回答与引用条款偏移',[],['至少每季度'],'① 该问题的明确依据位于PDF第4页第12条第（四）项。② 实际引用PDF第7页季度检查/年度审计报告条款。③ 关键词通过仍需要检查引用是否支撑完整结论。'),
      'D03':('跨页条款的引用不完整',[],['新录用的员工','新设备操作人员'],'① 新录用员工这一主体在PDF第70页。② 培训、考核、证书条件续在第71页。③ 回答只引用第71页，需结合父条款和两页依据。')}
    for number,cid in enumerate(('D08','D19','D11','D03'),2):
        row,case=rows[cid],cases[cid];title,actual_marks,gold_marks,note=annotations[cid]
        body=f'<p><b>题号：</b>{cid} · <b>文档：</b>{esc(case["originalFilename"])}</p><p><b>问题：</b>{esc(row["question"])}</p>'
        body+='<div class="pair"><section class="panel actual"><h2>实测回答</h2><div class="text">'+highlighted(row['answer'],actual_marks)+'</div></section><section class="panel"><h2>标准答案</h2><div class="text">'+esc(row['standardAnswer'])+'</div></section></div>'
        body+=f'<p><b>标准证据页：</b>{"、".join(map(str,row["evidencePages"]))}；<b>实际引用页：</b>{"、".join(map(str,row["citedPages"])) or "无"}。</p>'
        body+='<h3>核对原文</h3><div class="evidence">'+highlighted(row['sourceExcerpt'],gold_marks)+'</div><div class="note"><b>错误与改进标注（初审）：</b><br>'+esc(note).replace('②','<br>②').replace('③','<br>③')+'</div>'
        if cid in ('D19','D11','D03'):
            e=row['evidences'][0]
            body+=f'<h3>实际引用片段开头（节选）</h3><div class="evidence">[{e["citation"]}] PDF第{e["pageNumber"]}页<br>'+esc(e['text'][:420])+'<br>……（完整片段保存在原始JSON中）</div>'
        page(number,title,body,f'图X-X H2开发集{cid}的实测回答、标准答案及依据对照。标注显示{title}；原始回答保持不变，结论尚待人工复核。',[cid])
    # Render the relevant original PDF pages without cropping, recoloring or annotations.
    source_pages=[]
    for label, doc_id, pages in (
        ('审计', '9cff82e4-7a78-43df-a6e9-55086c51d083', ((4, ('D11',)), (5, ('D08',)), (7, ('D11',)))),
        ('员工制度', '5153ba53-8a00-49c7-80cf-fa27bfd385d9', ((70, ('D03',)), (71, ('D03',)))),
        ('差旅', '7f0b8389-13ff-4475-b536-905538fc5c41', ((32, ('D19',)),)),
    ):
        for pdf_page, case_ids in pages:
            target=view/'assets/原文页'/f'PDF_{label}_{pdf_page:03}.png'
            target.parent.mkdir(parents=True, exist_ok=True)
            if not target.exists():
                if not args.pdftoppm.is_file(): raise SystemExit('缺少PDF渲染器，请指定 --pdftoppm')
                subprocess.run([str(args.pdftoppm), '-f', str(pdf_page), '-l', str(pdf_page), '-scale-to', '2400', '-png', '-singlefile', str(pdf_paths[doc_id]), str(target.with_suffix(''))], check=True)
            source_pages.append(dict(id=f'PDF-{label}-{pdf_page:03}',path=str(target.relative_to(archive)),kind='original_pdf_page_render',documentId=doc_id,sourcePdf=f'原始材料/PDF/{doc_id}.pdf',sourcePdfSha256=sha(pdf_paths[doc_id]),pdfPageNumber=pdf_page,caseIds=list(case_ids),renderedAt=dt.datetime.fromtimestamp(target.stat().st_mtime,TZ).isoformat(),sha256=sha(target),bytes=target.stat().st_size))
    links=''.join(f'<li><a href="{esc(Path(f["html"]).name)}">{esc(f["id"]+"　"+f["title"])}</a></li>' for f in figures)
    source_links=''.join(f'<li><a href="{esc(str(Path(p["path"]).relative_to("展示")))}">{esc(p["id"])} · PDF第{p["pdfPageNumber"]}页 · {esc("、".join(p["caseIds"]))}</a></li>' for p in source_pages)
    (view/'index.html').write_text(f'<!doctype html><html lang="zh-CN"><meta charset="utf-8"><meta name="viewport" content="width=device-width, initial-scale=1"><title>论文实验图档案</title><style>{CSS}</style><body><main><div class="tag">B01 · 开发基线</div><h1>论文实验图档案</h1>{metadata}<p>每张图都有图号、来源运行、参数、页码、建议图注。原始UI截图、实测结果存档视图和PDF原文图分别标识。</p><h2>标注图与存档视图</h2><ul class="links">{links}</ul><h2>原文页图（完整页面，未添加标注）</h2><ul class="links">{source_links}</ul><p>原始材料、源码快照、截图清单与核对说明保存在归档目录。正式论文选图前，需人工确认实验标注。</p></main></body></html>')
    manifest={'archiveId':args.archive_id,'createdAt':now.isoformat(),'timezone':'Asia/Shanghai','runCompletedAt':result['runAt'],'runRole':'同配置API重复H2；不是H1首轮UI运行','resultSha256':sha(args.result),'datasetSha256':sha(args.dataset),'figures':figures,'sourcePages':source_pages,'originalFiles':[{'path':str(p.relative_to(archive)),'sha256':sha(p),'bytes':p.stat().st_size} for p in sorted(originals.rglob('*')) if p.is_file()]}
    (archive/'归档清单.json').write_text(json.dumps(manifest,ensure_ascii=False,indent=2)+'\n')
    captions=['# 图注与核对说明','',f'实验编号：{args.archive_id}；H2完成时间：{timestamp}。','', '## 图像类型及使用原则','', '- B01-00是首轮UI运行H1的界面截图，保存原图和外层编号。它没有完整展示所有指标。','- B01-01至05是同配置API重复H2的JSON渲染存档视图，原始回答和指标逐字保留，标注明确为初审。论文图注应保留“基于实测结果的存档视图”说明。','- PDF原文PNG来自对应冻结PDF的指定原始页码；页码按阅读器页序，从1开始。','- 制图时间与运行时间分开记录；不能把不同轮次结果混为同一轮。人工正确率尚未确认。','', '## 建议图注','']
    for f in figures:captions += [f'### {f["id"]}　{f["title"]}','',f['caption'],'',f'对应题号：{", ".join(f["caseIds"]) or "汇总/界面"}；来源：{f["experimentRun"]}；人工确认：待确认。','']
    captions+=['## 原文页图','', '| 文件 | PDF原始页码 | 对应题号 |', '| --- | --- | --- |']
    for p in source_pages:captions += [f'| [{p["id"]}]({p["path"]}) | {p["pdfPageNumber"]} | {"、".join(p["caseIds"])} |']
    captions+=['## 保存材料','', '原始材料含完整JSON、配置、题集、4份冻结PDF及元数据、相关源码快照和代码改动。SHA-256列在归档清单。源码快照含未提交修改，不包含.env、数据库密码、用户会话、node_modules或运行数据目录。','', '标准步骤：完成一轮评测→冻结结果和配置→生成存档视图→通过浏览器截图→核对图中数字、题号、原文→保存清单和图注。改进后建立B02目录，不覆盖B01。', '', '定稿阶段：保留最有说明力的汇总、条件错误、引用错误及改进前后对比。为每张最终图分配论文编号，裁去不相关界面区域时保留本归档原图。']
    (archive/'图注与核对说明.md').write_text('\n'.join(captions)+'\n')
    print(archive)
    for f in figures:print(f['id'],f['html'])

if __name__=='__main__':main()
