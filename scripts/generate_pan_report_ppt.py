#!/usr/bin/env python3
"""潘老师汇报 PPT — 精简结构 + 自定义视觉。"""
from __future__ import annotations

from pathlib import Path

from pptx import Presentation
from pptx.dml.color import RGBColor
from pptx.enum.shapes import MSO_SHAPE
from pptx.enum.text import MSO_ANCHOR, PP_ALIGN
from pptx.util import Inches, Pt

ROOT = Path(__file__).resolve().parents[1]
OUT = ROOT / "docs " / "潘老师汇报_企业智能问答_20261009.pptx"

# 配色：深蓝 + 青绿点缀（偏学术/科技）
C_PRIMARY = RGBColor(0x0F, 0x3D, 0x6E)
C_PRIMARY_LIGHT = RGBColor(0x1E, 0x5A, 0x96)
C_ACCENT = RGBColor(0x0D, 0x94, 0x88)
C_BG = RGBColor(0xF4, 0xF7, 0xFB)
C_CARD = RGBColor(0xFF, 0xFF, 0xFF)
C_TITLE = RGBColor(0xFF, 0xFF, 0xFF)
C_TEXT = RGBColor(0x1E, 0x29, 0x3B)
C_MUTED = RGBColor(0x64, 0x74, 0x8B)
C_LINE = RGBColor(0xE2, 0xE8, 0xF0)

SLIDE_W = Inches(13.333)
SLIDE_H = Inches(7.5)
MARGIN_L = Inches(0.72)
CONTENT_W = Inches(11.9)


def _rect(slide, left, top, width, height, fill: RGBColor, line=False):
    sh = slide.shapes.add_shape(MSO_SHAPE.RECTANGLE, left, top, width, height)
    sh.fill.solid()
    sh.fill.fore_color.rgb = fill
    if not line:
        sh.line.fill.background()
    return sh


def _textbox(slide, left, top, width, height):
    return slide.shapes.add_textbox(left, top, width, height)


def _set_para(tf, text: str, *, size=18, bold=False, color=C_TEXT, align=PP_ALIGN.LEFT, space_after=6):
    p = tf.paragraphs[0] if not tf.text else tf.add_paragraph()
    if not tf.text and p.text == "":
        pass
    elif tf.text and p.text:
        p = tf.add_paragraph()
    if len(tf.paragraphs) == 1 and tf.paragraphs[0].text == "":
        p = tf.paragraphs[0]
    else:
        if tf.paragraphs[-1].text != "" or len(tf.paragraphs) > 1:
            p = tf.add_paragraph() if tf.paragraphs[0].text else tf.paragraphs[0]
    # simplify: always clear and set
    return p


def _write_lines(box, lines: list[str], *, size=20, color=C_TEXT, bullet="▸ ", line_space=1.25):
    tf = box.text_frame
    tf.clear()
    tf.word_wrap = True
    tf.vertical_anchor = MSO_ANCHOR.TOP
    for i, line in enumerate(lines):
        p = tf.paragraphs[0] if i == 0 else tf.add_paragraph()
        p.text = f"{bullet}{line}" if bullet else line
        p.font.size = Pt(size)
        p.font.name = "PingFang SC"
        p.font.color.rgb = color
        p.space_after = Pt(10)
        p.line_spacing = line_space
        p.level = 0


def _slide_bg(slide):
    _rect(slide, Inches(0), Inches(0), SLIDE_W, SLIDE_H, C_BG)
    _rect(slide, Inches(0), Inches(0), Inches(0.12), SLIDE_H, C_ACCENT)


def _header(slide, title: str):
    _rect(slide, Inches(0.12), Inches(0), SLIDE_W - Inches(0.12), Inches(1.05), C_PRIMARY)
    _rect(slide, Inches(0.12), Inches(1.05), SLIDE_W - Inches(0.12), Inches(0.06), C_ACCENT)
    box = _textbox(slide, MARGIN_L, Inches(0.22), CONTENT_W, Inches(0.7))
    tf = box.text_frame
    tf.clear()
    p = tf.paragraphs[0]
    p.text = title
    p.font.size = Pt(28)
    p.font.bold = True
    p.font.name = "PingFang SC"
    p.font.color.rgb = C_TITLE


def _content_card(slide, top=Inches(1.35)):
    card = _rect(slide, MARGIN_L, top, CONTENT_W, Inches(5.75), C_CARD, line=False)
    card.shadow.inherit = False
    _rect(slide, MARGIN_L, top, Inches(0.08), Inches(5.75), C_ACCENT)


def add_cover(prs: Presentation):
    slide = prs.slides.add_slide(prs.slide_layouts[6])
    _rect(slide, Inches(0), Inches(0), SLIDE_W, SLIDE_H, C_PRIMARY)
    _rect(slide, Inches(0), Inches(4.2), SLIDE_W, Inches(3.3), C_PRIMARY_LIGHT)
    _rect(slide, Inches(0), Inches(0), Inches(0.18), SLIDE_H, C_ACCENT)

    t1 = _textbox(slide, Inches(1.0), Inches(1.85), Inches(11.5), Inches(1.2))
    tf = t1.text_frame
    p = tf.paragraphs[0]
    p.text = "阶段汇报"
    p.font.size = Pt(44)
    p.font.bold = True
    p.font.name = "PingFang SC"
    p.font.color.rgb = C_TITLE

    t2 = _textbox(slide, Inches(1.0), Inches(2.95), Inches(11.5), Inches(1.0))
    tf = t2.text_frame
    p = tf.paragraphs[0]
    p.text = "个人情况 · 毕业设计 · 方向与规划"
    p.font.size = Pt(22)
    p.font.name = "PingFang SC"
    p.font.color.rgb = RGBColor(0xCB, 0xE5, 0xF5)

    chip = _rect(slide, Inches(1.0), Inches(4.55), Inches(11.2), Inches(2.35), RGBColor(0xFF, 0xFF, 0xFF))
    chip.fill.transparency = 0.08
    info = _textbox(slide, Inches(1.35), Inches(4.85), Inches(10.5), Inches(1.8))
    tf = info.text_frame
    lines = [
        ("吕英豪", 26, True, C_PRIMARY),
        ("天津师范大学 · 信息管理与信息系统 · 2023 级", 18, False, C_TEXT),
        ("指导教师：潘老师    |    2026 年 10 月 9 日 · 腾讯会议", 16, False, C_MUTED),
    ]
    for i, (txt, sz, bold, col) in enumerate(lines):
        p = tf.paragraphs[0] if i == 0 else tf.add_paragraph()
        p.text = txt
        p.font.size = Pt(sz)
        p.font.bold = bold
        p.font.name = "PingFang SC"
        p.font.color.rgb = col
        p.space_after = Pt(8)


def add_content(prs: Presentation, title: str, lines: list[str], *, size=21):
    slide = prs.slides.add_slide(prs.slide_layouts[6])
    _slide_bg(slide)
    _header(slide, title)
    _content_card(slide)
    box = _textbox(slide, Inches(1.05), Inches(1.55), Inches(11.0), Inches(5.4))
    _write_lines(box, lines, size=size, bullet="▸ ")


def add_content_grid(prs: Presentation, title: str, blocks: list[tuple[str, list[str]]]):
    """两列卡片（用于荣誉等）。"""
    slide = prs.slides.add_slide(prs.slide_layouts[6])
    _slide_bg(slide)
    _header(slide, title)
    w = Inches(5.65)
    for idx, (subtitle, items) in enumerate(blocks):
        col = idx % 2
        row = idx // 2
        left = MARGIN_L + col * (w + Inches(0.35))
        top = Inches(1.35) + row * Inches(2.85)
        _rect(slide, left, top, w, Inches(2.65), C_CARD)
        _rect(slide, left, top, Inches(0.06), Inches(2.65), C_ACCENT)
        st = _textbox(slide, left + Inches(0.2), top + Inches(0.15), w - Inches(0.35), Inches(0.45))
        p = st.text_frame.paragraphs[0]
        p.text = subtitle
        p.font.size = Pt(17)
        p.font.bold = True
        p.font.name = "PingFang SC"
        p.font.color.rgb = C_PRIMARY_LIGHT
        body = _textbox(slide, left + Inches(0.2), top + Inches(0.55), w - Inches(0.35), Inches(1.95))
        _write_lines(body, items, size=16, bullet="• ", line_space=1.15)


def add_thesis_flow(prs: Presentation, title: str, steps: list[tuple[str, str]]):
    """毕设流程：标题 + 编号步骤。"""
    slide = prs.slides.add_slide(prs.slide_layouts[6])
    _slide_bg(slide)
    _header(slide, title)
    y = Inches(1.45)
    for i, (head, desc) in enumerate(steps):
        num = _rect(slide, MARGIN_L, y, Inches(0.52), Inches(0.52), C_ACCENT)
        num_tf = num.text_frame
        num_tf.clear()
        p = num_tf.paragraphs[0]
        p.text = str(i + 1)
        p.font.size = Pt(18)
        p.font.bold = True
        p.font.color.rgb = C_TITLE
        p.alignment = PP_ALIGN.CENTER
        num_tf.vertical_anchor = MSO_ANCHOR.MIDDLE

        hbox = _textbox(slide, Inches(1.45), y - Inches(0.02), Inches(11.0), Inches(0.45))
        p = hbox.text_frame.paragraphs[0]
        p.text = head
        p.font.size = Pt(19)
        p.font.bold = True
        p.font.name = "PingFang SC"
        p.font.color.rgb = C_PRIMARY

        dbox = _textbox(slide, Inches(1.45), y + Inches(0.42), Inches(11.0), Inches(0.55))
        p = dbox.text_frame.paragraphs[0]
        p.text = desc
        p.font.size = Pt(16)
        p.font.name = "PingFang SC"
        p.font.color.rgb = C_MUTED
        y += Inches(1.05)


def add_end(prs: Presentation):
    slide = prs.slides.add_slide(prs.slide_layouts[6])
    _rect(slide, Inches(0), Inches(0), SLIDE_W, SLIDE_H, C_PRIMARY)
    _rect(slide, Inches(0), Inches(0), Inches(0.18), SLIDE_H, C_ACCENT)
    t = _textbox(slide, Inches(1.0), Inches(2.8), Inches(11.5), Inches(1.5))
    tf = t.text_frame
    p = tf.paragraphs[0]
    p.text = "谢谢潘老师指导"
    p.font.size = Pt(40)
    p.font.bold = True
    p.font.name = "PingFang SC"
    p.font.color.rgb = C_TITLE
    p.alignment = PP_ALIGN.CENTER
    p2 = tf.add_paragraph()
    p2.text = "欢迎提问 · 可共享屏幕演示系统"
    p2.font.size = Pt(20)
    p2.font.name = "PingFang SC"
    p2.font.color.rgb = RGBColor(0xCB, 0xE5, 0xF5)
    p2.alignment = PP_ALIGN.CENTER
    p2.space_before = Pt(16)


def main() -> None:
    prs = Presentation()
    prs.slide_width = SLIDE_W
    prs.slide_height = SLIDE_H

    add_cover(prs)

    add_content(
        prs,
        "自我介绍",
        [
            "吕英豪 · 信管 2023 级 · 中共预备党员",
            "GPA 3.6/4.0 · 专业排名 7/48（前 15%）· 英语 CET-4/6",
            "方向：AI 应用 × 数据与知识管理 × 治理场景",
            "18276017532 · lyh25566@163.com",
        ],
        size=22,
    )

    add_content(
        prs,
        "竞赛经历",
        [
            "2025 首届「新道杯」智能体大赛 · 队长 · 全国三等奖",
            "税务合规多智能体：1 主控 + 3 领域 Agent 协同分析",
            "负责需求拆分、Workflow 设计、Prompt 迭代与模拟数据 API",
            "由被动问答扩展为定时巡检的风险提示原型",
        ],
    )

    add_content(
        prs,
        "课程设计",
        [
            "《系统开发方法与工具》综合设计 · Web 信息系统",
            "需求分析 → 数据库设计 → 前后端实现 → 联调与文档",
            "技术栈：Java Web / Spring + MySQL",
            "（如与实际课设不符，请改本页标题与课程名）",
        ],
        size=20,
    )

    add_content_grid(
        prs,
        "荣誉奖项",
        [
            (
                "奖学金与荣誉",
                [
                    "2024—2025 一等奖学金、院级三好学生",
                    "2023—2024 国家励志奖学金、专业奖学金",
                ],
            ),
            (
                "竞赛与证书",
                [
                    "2025 新道杯智能体大赛 三等奖",
                    "计算机三级（网络技术）、四级（网络工程师）",
                ],
            ),
        ],
    )

    add_content(
        prs,
        "兴趣与方向",
        [
            "大模型 / Agent 在公共治理与企业场景中的可信应用",
            "公共数据治理、风险识别、可解释与证据化输出",
            "研究生阶段希望补强公共管理与研究方法训练",
            "目标：「能落地的系统」+「治理问题意识」交叉能力",
        ],
        size=20,
    )

    add_thesis_flow(
        prs,
        "毕业设计 · 选题与目标",
        [
            ("题目", "基于本地大模型知识库的企业智能问答系统设计与实现"),
            ("问题", "制度分散、口语提问难检索；回答需可核对；资料有版本与权限"),
            ("路线", "RAG + 本机 Ollama，数据不出内网，适合企业制度场景"),
            ("产出", "可运行 Web 系统 + 毕业论文 + 封存测试集评价"),
        ],
    )

    add_thesis_flow(
        prs,
        "毕业设计 · 系统能力",
        [
            ("架构", "Vue 3 前端 + Spring Boot + PostgreSQL / pgvector"),
            ("资料", "PDF 入库、按页索引、确认发布、知识库授权"),
            ("问答", "混合检索（向量 + BM25 + RRF）、SSE 流式、多轮追问"),
            ("可信", "证据 [n] 追溯、反馈闭环、管理员批量评估"),
        ],
    )

    add_content(
        prs,
        "毕业设计 · 工程亮点",
        [
            "本地 Qwen3 易长篇「分析」→ Ollama JSON 结构化作答 + 引用拼接",
            "拒答与引用校验，降低误报「依据不足」",
            "检索模式可配置，支撑论文 BM25 / 向量 / 混合对照",
            "不硬编码业务答案，便于制度更新后长期维护",
        ],
        size=19,
    )

    add_content(
        prs,
        "毕业设计 · 进展与演示",
        [
            "原型已完成：本机 / 局域网可演示（脚本一键启动）",
            "论文初稿已按代码修订；第 6 章实验数据填充中",
            "Demo 示例：「出差几天报销」→ 10 个工作日内 + 来源 [1]",
            "代码：github.com/fanfan836/enterprise-qa",
            "恳请老师指导：创新点表述、实验深度、与推免材料如何衔接",
        ],
        size=18,
    )

    add_end(prs)

    OUT.parent.mkdir(parents=True, exist_ok=True)
    prs.save(OUT)
    print(f"Wrote {OUT} ({len(prs.slides)} slides)")


if __name__ == "__main__":
    main()
