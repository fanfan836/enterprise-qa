#!/usr/bin/env python3
"""Wait for an autonomous comparison, then prepare its retained scoring artifacts."""
import json
import time
from pathlib import Path

from prepare_frozen_results import prepare

ROOT = Path(__file__).resolve().parents[1]
DIRECTORY = ROOT / 'docs /实验留证/正式对比_20261010'


def main():
    progress_path = DIRECTORY / 'progress.json'
    while True:
        state = json.loads(progress_path.read_text())
        if state.get('finished_at'):
            break
        time.sleep(15)
    if state['status'] != 'completed_pending_manual_scoring' or state.get('restoration') != 'verified':
        (DIRECTORY / '自动收尾状态.json').write_text(json.dumps({
            'status': 'needs_debugging', 'run': state}, ensure_ascii=False, indent=2) + '\n')
        return
    summary = prepare(DIRECTORY)
    note = ['# 正式实验运行完成，等待人工评分', '',
            '四组共960条计划输出已保留，索引恢复已核验。以下仅为运行完整性及成本，不能当作问答准确率。', '',
            '|组|计划输出|实际保存|接口错误|实际模型调用|墙钟中位数（秒）|',
            '|---|---:|---:|---:|---:|---:|']
    for gid, item in summary.items():
        note.append(f"|{gid}|{item['planned']}|{item['retained']}|{item['run_errors']}|{item['model_calls']}|{item['wall_seconds_median']:.3f}|")
    note += ['', '人工评分材料：人工评分/目录下80个题目包，每题包含四组各三轮盲化输出；'
             '评分记录.json保留空白质量字段，组别映射文件在评分后再查看。', '',
             '本次采用单企业历史公开制度，顺序执行A—D；时延受运行顺序、设备状态及缓存影响，'
             '只作描述性成本分析。跨页与复杂表格专项能力未由本题集验证。', '',
             '下一人工节点：作者对盲化输出评分；正式质量指标在评分完成后计算。']
    (DIRECTORY / '运行完成说明.md').write_text('\n'.join(note) + '\n')
    plan = ROOT / 'docs /连续开发执行计划_20261010.md'
    content = plan.read_text().replace('|自主流程运行中|', '|960条运行完成，索引恢复已核验|')
    content = content.replace('|自动生成工具已准备|', '|盲化材料已生成，等待人工评分|')
    plan.write_text(content)
    debug = ROOT / 'docs /研发调试记录.md'
    with debug.open('a') as stream:
        stream.write('\n正式A—D自主运行收尾：960条输出及诊断全部保留，原fixed索引已恢复核验；'
                     '自动生成80个盲化题目评分包，未自动填写质量分数。详见正式对比_20261010/运行完成说明.md。\n')
    (DIRECTORY / '自动收尾状态.json').write_text(json.dumps({
        'status': 'ready_for_manual_scoring', 'summary': summary}, ensure_ascii=False, indent=2) + '\n')


if __name__ == '__main__':
    main()
