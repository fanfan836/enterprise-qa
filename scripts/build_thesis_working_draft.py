"""Build a school-formatted Word working draft from the checked Markdown.

Uses editable Word headings, a cached TOC field, superscript citations,
native OMML equations, and tables with repeated headers. Render separately
with the documents skill and the task-local Fontconfig configuration.
"""
from pathlib import Path
from docx import Document
from docx.shared import Cm, Pt, RGBColor
from docx.enum.text import WD_ALIGN_PARAGRAPH, WD_LINE_SPACING
from docx.enum.section import WD_SECTION_START
from docx.enum.table import WD_TABLE_ALIGNMENT, WD_CELL_VERTICAL_ALIGNMENT
from docx.oxml import OxmlElement
from docx.oxml.ns import qn
import json
import re

ROOT=Path(__file__).resolve().parents[1]
SOURCE=ROOT/'docs '/'论文工作稿_20261009.md'
TARGET=ROOT/'docs '/'企业制度智能问答系统_论文工作稿_20261009.docx'
QA=Path('/private/tmp/enterprise-qa-thesis-qa')
WIDTHS={1:[3.2,7.8,4.75],2:[1.2,4.2,10.35],3:[3.6,7.4,4.75],4:[4.5,5.2,6.05],5:[2.3,5.1,5.6,2.75],6:[7.05,2.1,2.2,4.4],7:[7.15,4.3,4.3],8:[1.5,7.3,3.5,3.45],9:[1.2,7.9,1.9,4.75],10:[1.15,2.55,3.2,2.8,2.4,3.65]}

def e(tag,text=None):
    x=OxmlElement(tag)
    if text is not None:x.text=text
    return x

def font(run,size=12,bold=False,east='SimSun'):
    run.font.name='Times New Roman';run.font.size=Pt(size);run.font.bold=bold;run.font.color.rgb=RGBColor(0,0,0)
    fonts=run._element.get_or_add_rPr().get_or_add_rFonts()
    for k,v in {'ascii':'Times New Roman','hAnsi':'Times New Roman','eastAsia':east,'cs':'Times New Roman'}.items():fonts.set(qn('w:'+k),v)

def fmt(p,indent=True,size=12):
    f=p.paragraph_format;f.first_line_indent=Pt(24 if indent else 0);f.line_spacing=Pt(22);f.line_spacing_rule=WD_LINE_SPACING.EXACTLY
    f.space_before=Pt(0);f.space_after=Pt(0);f.widow_control=True
    p.alignment=WD_ALIGN_PARAGRAPH.JUSTIFY
    return p

def text_runs(p,text,citations=True,size=12):
    # References are not hyperlinks in the final Word; originals are in the registry.
    text=re.sub(r'\[([^\]]+)\]\(([^)]+)\)',r'\1',text).replace('**','').replace('`','')
    for part in re.split(r'(\[\d+\])',text):
        if not part:continue
        r=p.add_run(part);font(r,size)
        if citations and re.fullmatch(r'\[\d+\]',part):r.font.superscript=True;r.font.size=Pt(9)

def field(p,instr,result):
    r=p.add_run();r._r.append(e('w:fldChar'));r._r[-1].set(qn('w:fldCharType'),'begin')
    r=p.add_run();x=e('w:instrText',instr);x.set(qn('xml:space'),'preserve');r._r.append(x)
    r=p.add_run();r._r.append(e('w:fldChar'));r._r[-1].set(qn('w:fldCharType'),'separate')
    text_runs(p,result,False)
    r=p.add_run();r._r.append(e('w:fldChar'));r._r[-1].set(qn('w:fldCharType'),'end')

def section(sec,front=False):
    sec.page_width=Cm(21);sec.page_height=Cm(29.7)
    sec.left_margin=Cm(2.75);sec.right_margin=Cm(2.5);sec.top_margin=Cm(2.5);sec.bottom_margin=Cm(2.5)
    sec.header_distance=Cm(1.5);sec.footer_distance=Cm(1.5)
    num=e('w:pgNumType');num.set(qn('w:fmt'),'upperRoman' if front else 'decimal');num.set(qn('w:start'),'1');sec._sectPr.append(num)
    sec.footer.is_linked_to_previous=False
    p=sec.footer.paragraphs[0];fmt(p,False);p.alignment=WD_ALIGN_PARAGRAPH.CENTER;field(p,' PAGE ','I' if front else '1')
    for r in p.runs:font(r,10.5)

def mr(s):
    r=e('m:r');r.append(e('m:t',s));return r

def group(*xs):
    # List composition helper for editable equation structures.
    out=[]
    for x in xs:out.extend(x if isinstance(x,list) else [x])
    return out

def frac(num,den):
    f=e('m:f');n=e('m:num');d=e('m:den')
    for x in num:n.append(x)
    for x in den:d.append(x)
    f.extend([n,d]);return f

def sub(base,index):
    s=e('m:sSub');b=e('m:e');b.append(mr(base));i=e('m:sub');i.append(mr(index));s.extend([b,i]);return s

def summation(index,body):
    n=e('m:nary');pr=e('m:naryPr');ch=e('m:chr');ch.set(qn('m:val'),'∑');pr.append(ch)
    loc=e('m:limLoc');loc.set(qn('m:val'),'subSup');pr.append(loc)
    hide=e('m:supHide');hide.set(qn('m:val'),'1');pr.append(hide);n.append(pr)
    low=e('m:sub');low.append(mr(index));n.append(low);n.append(e('m:sup'));body_e=e('m:e')
    for x in body:body_e.append(x)
    n.append(body_e);return n

def equation(doc,n):
    p=doc.add_paragraph();fmt(p,False);p.alignment=WD_ALIGN_PARAGRAPH.CENTER
    p.paragraph_format.line_spacing_rule=WD_LINE_SPACING.AT_LEAST;p.paragraph_format.line_spacing=Pt(34);p.paragraph_format.space_after=Pt(5)
    para=e('m:oMathPara');math=e('m:oMath')
    k1=lambda:sub('k','1')
    if n==1:
        xs=group(mr('IDF(t) = ln(1 + '),frac([mr('N − df(t) + 0.5')],[mr('df(t) + 0.5')]),mr(')'))
    elif n==2:
        a=group(mr('IDF(t) '),frac(group(mr('f(t,d)('),k1(),mr(' + 1)')),group(mr('f(t,d) + '),k1(),mr('(1 − b + b'),frac([mr('|d|')],[mr('avgdl')]),mr(')'))))
        xs=group(mr('BM25(q,d) = '),summation('t∈q',a))
    elif n==3:
        xs=group(mr('cosine(q,d) = '),frac(group(sub('v','q'),mr(' · '),sub('v','d')),group(mr('‖'),sub('v','q'),mr('‖‖'),sub('v','d'),mr('‖'))))
    elif n==4:
        xs=group(mr('RRF(d) = '),summation('L∈ℒ, d∈L',[frac([mr('1')],group(mr('k + '),sub('rank','L'),mr('(d)')))]))
    else:
        xs=group(mr('Recall@K = '),frac(group(mr('|E ∩ '),sub('R','K'),mr('|')),[mr('|E|')]))
    for x in xs:math.append(x)
    math.append(mr('    ('+str(n)+')'));para.append(math);p._p.append(para)

def bookmark(p,key,idx):
    start=e('w:bookmarkStart');start.set(qn('w:id'),str(idx));start.set(qn('w:name'),key)
    end=e('w:bookmarkEnd');end.set(qn('w:id'),str(idx));p._p.insert(1 if p._p.pPr is not None else 0,start);p._p.append(end)

def table(doc,rows,n):
    cols=len(rows[0]);t=doc.add_table(rows=1,cols=cols);t.alignment=WD_TABLE_ALIGNMENT.CENTER;t.autofit=False
    widths=WIDTHS.get(n,[15.75/cols]*cols)
    for col,w in zip(t.columns,widths):col.width=Cm(w)
    for ri,row in enumerate(rows):
        cells=t.rows[0].cells if ri==0 else t.add_row().cells
        pr=t.rows[ri]._tr.get_or_add_trPr();pr.append(e('w:cantSplit'))
        if ri==0:pr.append(e('w:tblHeader'))
        for ci,(cell,value) in enumerate(zip(cells,row)):
            cell.width=Cm(widths[ci]);cell.vertical_alignment=WD_CELL_VERTICAL_ALIGNMENT.CENTER
            tcpr=cell._tc.get_or_add_tcPr();borders=e('w:tcBorders')
            for edge in ['top','left','bottom','right']:
                b=e('w:'+edge);b.set(qn('w:val'),'single');b.set(qn('w:sz'),'4');b.set(qn('w:color'),'D9D9D9');borders.append(b)
            tcpr.append(borders);margins=e('w:tcMar')
            for edge,val in [('top',75),('bottom',75),('left',95),('right',95)]:
                m=e('w:'+edge);m.set(qn('w:w'),str(val));m.set(qn('w:type'),'dxa');margins.append(m)
            tcpr.append(margins)
            if ri==0:
                sh=e('w:shd');sh.set(qn('w:fill'),'F0F0F0');tcpr.append(sh)
            p=cell.paragraphs[0];fmt(p,False);p.paragraph_format.line_spacing=Pt(17)
            p.alignment=WD_ALIGN_PARAGRAPH.CENTER if ri==0 or len(value)<=8 else WD_ALIGN_PARAGRAPH.LEFT
            text_runs(p,value,False,10.5)
            if ri==0:
                for r in p.runs:r.font.bold=True
    doc.add_paragraph().paragraph_format.space_after=Pt(0)

def main():
    lines=SOURCE.read_text().splitlines();doc=Document();section(doc.sections[0],True)
    for name in ['Normal','Title','Heading 1','Heading 2','Heading 3','TOC 1','TOC 2','TOC 3']:
        if name not in doc.styles:doc.styles.add_style(name,1)
        st=doc.styles[name];st.font.name='Times New Roman';st.font.size=Pt(12);st.font.color.rgb=RGBColor(0,0,0)
        fs=st.element.get_or_add_rPr().get_or_add_rFonts();fs.set(qn('w:eastAsia'),'SimHei' if name.startswith('Heading') or name in ['Title','TOC 1'] else 'SimSun')
        pf=st.paragraph_format;pf.line_spacing=Pt(22);pf.space_before=Pt(0);pf.space_after=Pt(0)
        if name.startswith('Heading'):st.font.bold=True;pf.keep_with_next=True;pf.first_line_indent=Pt(0);pf.space_before=Pt(8);pf.space_after=Pt(4)
        if name.startswith('TOC'):pf.first_line_indent=Pt(0);pf.left_indent=Cm((int(name[-1])-1)*.45)
    update=e('w:updateFields');update.set(qn('w:val'),'true');doc.settings.element.append(update)
    headings=[]
    for line in lines:
        m=re.match(r'^(#{2,4}) (\d+(?:\.\d+)* .+)$',line)
        if m:headings.append((len(m[1])-1,m[2],f'_Thesis{len(headings)+1:03d}'))
    pages=json.loads((QA/'toc_pages.json').read_text()) if (QA/'toc_pages.json').exists() else {}
    toc_started=False;body_started=False;references=False;table_n=0;heading_i=0;i=0
    while i<len(lines):
        line=lines[i].strip();i+=1
        if not line:continue
        if line.startswith('# '):
            p=doc.add_paragraph(style='Title');fmt(p,False);p.alignment=WD_ALIGN_PARAGRAPH.CENTER;p.paragraph_format.space_after=Pt(20)
            font(p.add_run(line[2:]),16,True,'SimHei');continue
        if line=='## Abstract':
            doc.add_page_break();p=doc.add_paragraph();fmt(p,False);p.alignment=WD_ALIGN_PARAGRAPH.CENTER;p.paragraph_format.space_after=Pt(20)
            font(p.add_run('Design and Implementation of an Enterprise Question-Answering System Based on Local Large Language Models and Knowledge Bases'),16,True)
            p=doc.add_paragraph();fmt(p,False);font(p.add_run('Abstract'),14,True);continue
        if line=='## 摘要':
            p=doc.add_paragraph();fmt(p,False);font(p.add_run('摘要'),14,True,'SimHei');continue
        if line=='## 1 绪论' and not body_started:
            doc.add_page_break();p=doc.add_paragraph();fmt(p,False);p.alignment=WD_ALIGN_PARAGRAPH.CENTER;font(p.add_run('目  录'),16,True,'SimHei')
            p=doc.add_paragraph();fmt(p,False);p.paragraph_format.line_spacing=Pt(1);p.paragraph_format.space_after=Pt(0)
            r=p.add_run();begin=e('w:fldChar');begin.set(qn('w:fldCharType'),'begin');r._r.append(begin)
            r=p.add_run();r._r.append(e('w:instrText',' TOC \\o "1-3" \\h \\z \\u '))
            r=p.add_run();sep=e('w:fldChar');sep.set(qn('w:fldCharType'),'separate');r._r.append(sep)
            for level,title,key in headings:
                tp=doc.add_paragraph(style='TOC '+str(level));fmt(tp,False);tp.paragraph_format.left_indent=Cm((level-1)*.45);tp.paragraph_format.line_spacing=Pt(20)
                tabs=tp._p.get_or_add_pPr();ts=e('w:tabs');tab=e('w:tab');tab.set(qn('w:val'),'right');tab.set(qn('w:leader'),'dot');tab.set(qn('w:pos'),'8930');ts.append(tab);tabs.append(ts)
                text_runs(tp,title+'\t'+str(pages.get(title,1)),False)
                if level==1:
                    for r in tp.runs:font(r,12,False,'SimHei')
            end=e('w:fldChar');end.set(qn('w:fldCharType'),'end');doc.paragraphs[-1].add_run()._r.append(end)
            sec=doc.add_section(WD_SECTION_START.NEW_PAGE);section(sec,False);body_started=True
        if line=='## 参考文献' or line.startswith('## 附录'):
            references=line=='## 参考文献';doc.add_page_break();p=doc.add_paragraph();fmt(p,False);p.paragraph_format.keep_with_next=True;font(p.add_run(line[3:]),12,True,'SimHei');continue
        m=re.match(r'^(#{2,4}) (\d+(?:\.\d+)* .+)$',line)
        if m:
            level=len(m[1])-1;p=doc.add_paragraph(style='Heading '+str(level));fmt(p,False)
            p.paragraph_format.keep_with_next=True;p.paragraph_format.space_before=Pt(8);p.paragraph_format.space_after=Pt(4)
            font(p.add_run(m[2]),12,True,'SimHei');heading_i+=1;bookmark(p,f'_Thesis{heading_i:03d}',heading_i);continue
        if line.startswith('$$'):
            n=int(re.search(r'\((\d)\)',line)[1]);equation(doc,n);continue
        if line.startswith('|'):
            raw=[line]
            while i<len(lines) and lines[i].strip().startswith('|'):raw.append(lines[i].strip());i+=1
            rows=[[x.strip() for x in row.strip('|').split('|')] for row in raw if not re.fullmatch(r'[| :\-]+',row)]
            table_n+=1;table(doc,rows,table_n);continue
        if line.startswith('表 ') and re.match(r'表 \d+ ',line) and '。' not in line and len(line)<60:
            p=doc.add_paragraph();fmt(p,False);p.alignment=WD_ALIGN_PARAGRAPH.CENTER;p.paragraph_format.keep_with_next=True;p.paragraph_format.space_before=Pt(6);text_runs(p,line,False,10.5);continue
        if line.startswith('关键词：') or line.startswith('Key words:'):
            label,value=line.split('：',1) if '：' in line else line.split(':',1)
            p=doc.add_paragraph();fmt(p,False);p.paragraph_format.space_before=Pt(10);font(p.add_run(label+('：' if '：' in line else ': ')),14,True,'SimHei');text_runs(p,value,False);continue
        p=doc.add_paragraph();fmt(p,not references)
        if references:
            line=re.sub(r' \[原始来源\]\([^)]+\)$','',line);text_runs(p,line,False,10.5);p.paragraph_format.line_spacing=Pt(18);p.paragraph_format.space_after=Pt(5)
            p.paragraph_format.left_indent=Pt(20);p.paragraph_format.first_line_indent=Pt(-20)
        else:
            text_runs(p,line,True,10.5 if line.startswith(('工作稿日期','【待补')) else 12)
            if line.startswith('【待补'):p.paragraph_format.first_line_indent=Pt(0);p.paragraph_format.space_before=Pt(4);p.paragraph_format.space_after=Pt(4)
    doc.core_properties.title=lines[0][2:];doc.core_properties.subject='依据学校要求整理的毕业论文工作稿'
    doc.core_properties.author='';doc.core_properties.keywords='企业制度问答;RAG;工作稿'
    for tree in [doc.element,doc.styles.element]:
        for border in list(tree.iter(qn('w:pBdr'))):border.getparent().remove(border)
    doc.save(TARGET);QA.mkdir(parents=True,exist_ok=True)
    (QA/'heading_bookmarks.json').write_text(json.dumps(headings,ensure_ascii=False,indent=2))
    print(TARGET)

if __name__=='__main__':main()
