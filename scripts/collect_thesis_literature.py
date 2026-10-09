"""Save primary-source literature metadata and a dated OpenAlex citation snapshot.

Citation counts are provider-specific and are never treated as download counts.
Run with the Codex bundled Python runtime. No credentials are required.
"""
from pathlib import Path
from concurrent.futures import ThreadPoolExecutor, as_completed
from datetime import datetime, timezone
from difflib import SequenceMatcher
import json
import re
import unicodedata
import urllib.parse
import urllib.request

ROOT = Path(__file__).resolve().parents[1]
OUT = ROOT / 'docs ' / '论文文献'
DATE = datetime.now(timezone.utc).astimezone().isoformat(timespec='seconds')

def paper(n, key, title, authors, year, venue, doi, url, role, boundary, bib):
    return dict(number=n, key=key, title=title, authors=authors, year=year,
                venue=venue, doi=doi, primary_url=url, use=role,
                boundary=boundary, bibliography=bib, download_count=None)

PAPERS = [
paper(1,'rag','Retrieval-Augmented Generation for Knowledge-Intensive NLP Tasks','Lewis P, Perez E, Piktus A, et al.',2020,'NeurIPS','10.48550/arXiv.2005.11401','https://proceedings.neurips.cc/paper_files/paper/2020/hash/6b493230205f780e1bc26945df7481e5-Abstract.html','外部知识与参数知识结合；绪论与 RAG 技术基础','原论文联合微调检索与生成；本系统采用固定预训练模型，不能称完整复现。','LEWIS P, PEREZ E, PIKTUS A, et al. Retrieval-augmented generation for knowledge-intensive NLP tasks[C]//Advances in Neural Information Processing Systems. 2020, 33: 9459-9474.'),
paper(2,'survey','Retrieval-Augmented Generation for Large Language Models: A Survey','Gao Y, Xiong Y, Gao X, et al.',2023,'arXiv（预印本）','10.48550/arXiv.2312.10997','https://arxiv.org/abs/2312.10997','检索、增强与生成的综述；研究现状分类','预印本；2024 年修订。不能把综述作者归纳的方法写成自己的原创。','GAO Y, XIONG Y, GAO X, et al. Retrieval-augmented generation for large language models: a survey[EB/OL]. (2023-12-18)[2026-10-09]. https://arxiv.org/abs/2312.10997.'),
paper(3,'yuan','大语言模型检索增强生成优化技术研究综述','袁乐, 刘绍华, 王禹, 等',2026,'计算机学报','10.11897/SP.J.1016.2026.00383','https://cjc.ict.ac.cn/online/onlinepaper/008_yl-2026227143149.pdf','中文研究现状；索引、检索与生成的优化路线','2026 年新文献；被引积累时间较短，不标为高被引经典。','袁乐, 刘绍华, 王禹, 等. 大语言模型检索增强生成优化技术研究综述[J]. 计算机学报, 2026, 49(2): 383-422.'),
paper(4,'liu','面向大语言模型生成能力提升的检索增强生成研究进展','刘澳迪, 奚雪峰, 周国栋',2026,'软件学报（优先出版）','10.13328/j.cnki.jos.007684','https://www.jos.org.cn/jos/article/abstract/7684','中文研究进展；检索目标与生成增强路线','期刊官网为优先出版，无确定卷期，使用 J/OL，不杜撰正式卷期。','刘澳迪, 奚雪峰, 周国栋. 面向大语言模型生成能力提升的检索增强生成研究进展[J/OL]. 软件学报, 2026: 1-30[2026-10-09]. https://doi.org/10.13328/j.cnki.jos.007684.'),
paper(5,'bm25','The Probabilistic Relevance Framework: BM25 and Beyond','Robertson S, Zaragoza H',2009,'Foundations and Trends in Information Retrieval','10.1561/1500000019','https://www.nowpublishers.com/article/Details/INR-019','BM25 概率相关框架、词频饱和与长度归一化','BM25 是已有算法；需说明本系统采用的具体 IDF 变体与参数。','ROBERTSON S, ZARAGOZA H. The probabilistic relevance framework: BM25 and beyond[J]. Foundations and Trends in Information Retrieval, 2009, 3(4): 333-389.'),
paper(6,'sbert','Sentence-BERT: Sentence Embeddings using Siamese BERT-Networks','Reimers N, Gurevych I',2019,'EMNLP-IJCNLP','10.18653/v1/D19-1410','https://aclanthology.org/D19-1410/','句向量独立编码与余弦相似度的技术基础','实际嵌入模型是 Qwen3 Embedding，不是 SBERT。','REIMERS N, GUREVYCH I. Sentence-BERT: sentence embeddings using siamese BERT-networks[C]//Proceedings of EMNLP-IJCNLP. Hong Kong: Association for Computational Linguistics, 2019: 3982-3992.'),
paper(7,'dpr','Dense Passage Retrieval for Open-Domain Question Answering','Karpukhin V, Oguz B, Min S, et al.',2020,'EMNLP','10.18653/v1/2020.emnlp-main.550','https://aclanthology.org/2020.emnlp-main.550/','稠密段落召回；稀疏与稠密检索比较','论文训练双编码器；本系统不训练 DPR，结果不能迁移为本系统结果。','KARPUKHIN V, OGUZ B, MIN S, et al. Dense passage retrieval for open-domain question answering[C]//Proceedings of EMNLP. Association for Computational Linguistics, 2020: 6769-6781.'),
paper(8,'rrf','Reciprocal rank fusion outperforms Condorcet and individual rank learning methods','Cormack G V, Clarke C L A, Buettcher S',2009,'SIGIR','10.1145/1571941.1572114','https://research.google/pubs/reciprocal-rank-fusion-outperforms-condorcet-and-individual-rank-learning-methods/','RRF 融合公式；双路召回的现有实现','k=60 为既有方案，不是本系统创新；改善幅度要本地验证。','CORMACK G V, CLARKE C L A, BUETTCHER S. Reciprocal rank fusion outperforms Condorcet and individual rank learning methods[C]//Proceedings of SIGIR. New York: ACM, 2009: 758-759.'),
paper(9,'beir','BEIR: A Heterogeneous Benchmark for Zero-shot Evaluation of Information Retrieval Models','Thakur N, Reimers N, Rücklé A, et al.',2021,'NeurIPS Datasets and Benchmarks','10.48550/arXiv.2104.08663','https://datasets-benchmarks-proceedings.neurips.cc/paper_files/paper/2021/hash/65b9eea6e1cc6bb9f0cd2a47751a186f-Abstract-round2.html','保留 BM25 基线、跨领域检索与成本对照','本系统未运行 BEIR；公开基准表现不能代替制度问答实验。','THAKUR N, REIMERS N, RÜCKLÉ A, et al. BEIR: a heterogeneous benchmark for zero-shot evaluation of information retrieval models[C/OL]//NeurIPS Datasets and Benchmarks. 2021[2026-10-09]. https://arxiv.org/abs/2104.08663.'),
paper(10,'densex','Dense X Retrieval: What Retrieval Granularity Should We Use?','Chen T, Wang H, Chen S, et al.',2024,'EMNLP','10.18653/v1/2024.emnlp-main.845','https://aclanthology.org/2024.emnlp-main.845/','检索粒度研究；条款与固定分块对照的依据','原方法使用命题粒度；本系统拟按制度条款和父子块组织，二者不同。','CHEN T, WANG H, CHEN S, et al. Dense X retrieval: what retrieval granularity should we use?[C]//Proceedings of EMNLP. Miami: Association for Computational Linguistics, 2024: 15159-15177.'),
paper(11,'fid','Leveraging Passage Retrieval with Generative Models for Open Domain Question Answering','Izacard G, Grave E',2021,'EACL','10.18653/v1/2021.eacl-main.74','https://aclanthology.org/2021.eacl-main.74/','多段证据组合；候选数量和生成上下文数量分别控制','FiD 编码解码架构与当前提示拼接不同，不声称实现 FiD。','IZACARD G, GRAVE E. Leveraging passage retrieval with generative models for open domain question answering[C]//Proceedings of EACL. Association for Computational Linguistics, 2021: 874-880.'),
paper(12,'lost','Lost in the Middle: How Language Models Use Long Contexts','Liu N F, Lin K, Hewitt J, et al.',2024,'TACL','10.1162/tacl_a_00638','https://aclanthology.org/2024.tacl-1.9/','上下文位置与长度的影响；限制父条款展开预算','论文现象不能直接证明 qwen3:4b 出现同等影响，需预算匹配实验。','LIU N F, LIN K, HEWITT J, et al. Lost in the middle: how language models use long contexts[J]. Transactions of the Association for Computational Linguistics, 2024, 12: 157-173.'),
paper(13,'alce','Enabling Large Language Models to Generate Text with Citations','Gao T, Yen H, Yu J, Chen D',2023,'EMNLP','10.18653/v1/2023.emnlp-main.398','https://aclanthology.org/2023.emnlp-main.398/','答案正确性、引用支撑与引用完整性的区分','引用编号有效不等于语义受到支持；本系统尚需逐事实验证。','GAO T, YEN H, YU J, et al. Enabling large language models to generate text with citations[C]//Proceedings of EMNLP. Singapore: Association for Computational Linguistics, 2023: 6465-6488.'),
paper(14,'selfrag','Self-RAG: Learning to Retrieve, Generate, and Critique through Self-Reflection','Asai A, Wu Z, Wang Y, et al.',2024,'ICLR','10.48550/arXiv.2310.11511','https://proceedings.iclr.cc/paper_files/paper/2024/hash/25f7be9694d7b32d5cc670927b8091e1-Abstract-Conference.html','检索与生成批判机制；证据约束设计的相关工作','Self-RAG 包括反思 token 训练，规则验证不是完整 Self-RAG。','ASAI A, WU Z, WANG Y, et al. Self-RAG: learning to retrieve, generate, and critique through self-reflection[C/OL]//International Conference on Learning Representations. 2024[2026-10-09]. https://arxiv.org/abs/2310.11511.'),
paper(15,'crag','Corrective Retrieval Augmented Generation','Yan S Q, Gu J C, Zhu Y, et al.',2024,'arXiv（预印本）','10.48550/arXiv.2401.15884','https://arxiv.org/abs/2401.15884','检索质量检查与纠正策略','仅确认 arXiv 版本；其网页搜索扩展不适合当前仅用授权资料的设计。','YAN S Q, GU J C, ZHU Y, et al. Corrective retrieval augmented generation[EB/OL]. (2024-01-29)[2026-10-09]. https://arxiv.org/abs/2401.15884.'),
paper(16,'ragas','RAGAs: Automated Evaluation of Retrieval Augmented Generation','Es S, James J, Espinosa Anke L, et al.',2024,'EACL System Demonstrations','10.18653/v1/2024.eacl-demo.16','https://aclanthology.org/2024.eacl-demo.16/','检索、忠实性和回答质量分开评价','未集成 RAGAs；自动裁判不能取代关键制度事实的人工复核。','ES S, JAMES J, ESPINOSA ANKE L, et al. RAGAs: automated evaluation of retrieval augmented generation[C]//Proceedings of EACL: System Demonstrations. St. Julian’s: Association for Computational Linguistics, 2024: 150-158.'),
paper(17,'exam','Automated Evaluation of Retrieval-Augmented Language Models with Task-Specific Exam Generation','Guinet G, Omidvar-Tehrani B, Deoras A, et al.',2024,'ICML/PMLR','10.48550/arXiv.2405.13622','https://proceedings.mlr.press/v235/guinet24a.html','领域评价集构造；自动生成问题与质量复核','原文采用选择题和 IRT；本系统的开放问答标注不等于采用其完整评价方法。','GUINET G, OMIDVAR-TEHRANI B, DEORAS A, et al. Automated evaluation of retrieval-augmented language models with task-specific exam generation[C]//Proceedings of ICML. PMLR, 2024, 235: 16773-16801.'),
paper(18,'qwen','Qwen3 Technical Report','Yang A, Li A, Yang B, et al.',2025,'arXiv（技术报告）','10.48550/arXiv.2505.09388','https://arxiv.org/abs/2505.09388','实际生成模型来源；思考与非思考模式','模型报告的公开基准不能作为本系统准确率；本地量化版本要单独冻结。','YANG A, LI A, YANG B, et al. Qwen3 technical report[EB/OL]. (2025-05-14)[2026-10-09]. https://arxiv.org/abs/2505.09388.'),
paper(19,'embedding','Qwen3 Embedding: Advancing Text Embedding and Reranking Through Foundation Models','Zhang Y, Li M, Long D, et al.',2025,'arXiv（技术报告）','10.48550/arXiv.2506.05176','https://arxiv.org/abs/2506.05176','实际嵌入模型与尺寸来源','本系统使用 0.6b 嵌入模型，未部署同系列重排模型。','ZHANG Y, LI M, LONG D, et al. Qwen3 embedding: advancing text embedding and reranking through foundation models[EB/OL]. (2025-06-05)[2026-10-09]. https://arxiv.org/abs/2506.05176.')
]

def get(url):
    req=urllib.request.Request(url,headers={'User-Agent':'enterprise-qa-thesis-literature-review/1.0'})
    with urllib.request.urlopen(req,timeout=25) as r:
        return json.loads(r.read())

def norm(s):
    s=unicodedata.normalize('NFKD',s).lower()
    return re.sub(r'[^a-z0-9\u4e00-\u9fff]','',s)

def collect(p):
    rawdir=OUT/'元数据原始响应'; rawdir.mkdir(parents=True,exist_ok=True)
    url='https://api.openalex.org/works/https://doi.org/'+p['doi']
    report={'queried_at':DATE,'provider':'OpenAlex','query_url':url}
    try:
        raw=get(url)
        (rawdir/(p['key']+'.json')).write_text(json.dumps(raw,ensure_ascii=False,indent=2))
        score=SequenceMatcher(None,norm(p['title']),norm(raw.get('title',''))).ratio()
        report.update(matched_title=raw.get('title'),matched_year=raw.get('publication_year'),title_similarity=round(score,3),work_id=raw.get('id'),matched_doi=raw.get('doi'))
        if score>=.84 and abs(raw.get('publication_year',p['year'])-p['year'])<=2:
            report.update(status='matched',citation_count=raw.get('cited_by_count'),provider_record_type=raw.get('type'))
        else:
            report.update(status='needs_manual_identity_review',citation_count=None)
    except Exception as e:
        report.update(status='unavailable',citation_count=None,error=str(e))
    return p|{'citation_snapshot':report}

def main():
    OUT.mkdir(parents=True,exist_ok=True)
    completed=[]
    with ThreadPoolExecutor(max_workers=4) as pool:
        for f in as_completed([pool.submit(collect,p) for p in PAPERS]):
            p=f.result();completed.append(p)
            print(p['number'],p['key'],p['citation_snapshot']['status'],p['citation_snapshot']['citation_count'],flush=True)
    completed.sort(key=lambda x:x['number'])
    result={'query_date':DATE,'scope':'19 篇；2 篇中文，17 篇英文。计数仅为 OpenAlex 对匹配版本的统计，不合并不同版本；下载量未获得可核验数据。','papers':completed}
    (OUT/'文献登记与被引快照_20261009.json').write_text(json.dumps(result,ensure_ascii=False,indent=2))
    lines=['# 论文文献检索与引用位置（2026-10-09）','','共 19 篇：17 篇英文、2 篇中文。发表信息以原论文或出版方为准。OpenAlex 被引次数只反映该数据库、该匹配版本；不是 Google Scholar 或知网总被引数，也不是下载量。查询时间：'+DATE+'。','',
           '## 选文依据','','经典文献用于支撑方法来源；2023—2026 年文献用于研究进展、粒度设计、引用验证和评价方法。不能要求每篇新论文同时具备多年积累的高被引数。高被引是筛选证据之一，正文相关性和方法是否可靠更重要。','',
           '下载量：原文页面未提供可统一核验的公开下载统计，全部登记为“未公开/未核验”。网页浏览次数、访问排行与被引次数不代替下载次数。','',
           '|编号|文献简称|年份/发表来源|OpenAlex 被引|正文用途|','|---|---|---|---|---|']
    for p in completed:
        s=p['citation_snapshot'];count=s['citation_count'] if s['citation_count'] is not None else '未取得'
        lines.append(f"|[{p['number']}]|[{p['title']}]({p['primary_url']})|{p['year']} / {p['venue']}|{count}|{p['use']}|")
    lines+=['','## 每篇文献怎样使用','']
    for p in completed:
        s=p['citation_snapshot'];lines += [f"### [{p['number']}] {p['title']}",'',f"作者：{p['authors']}。原始来源：[{p['venue']}]({p['primary_url']})。DOI：{p['doi']}。",'',f"写作位置：{p['use']}。",'',f"使用边界：{p['boundary']}",'',f"被引核对：{s['status']}；匹配题名：{s.get('matched_title','无')}；记录：[OpenAlex]({s.get('work_id',s['query_url'])})。",'',f"参考文献条目：{p['bibliography']}",'']
    lines+=['## 精读顺序','','先读 [10] 检索粒度、[13] 引用评价、[12] 上下文预算，再读 [5][8] 现有算法原理和 [16][17] 评价方案。以上是设计与阅读的入口，不代表已经复现这些论文的模型和完整实验。','',
           '## 检索记录与来源强度','','英文主要使用 ACL Anthology、NeurIPS/ICLR/PMLR 官方论文页和作者 arXiv 版本；中文使用《计算机学报》《软件学报》官网。预印本、模型技术报告和优先出版论文在登记中单独标明，不冒充已正式刊出的期刊论文。文献编号与工作稿首次出现顺序一致，后续增删正文时需同步重新编号。']
    (OUT/'文献检索与引用位置_20261009.md').write_text('\n'.join(lines))

if __name__=='__main__':main()
