#!/usr/bin/env python3
from __future__ import annotations

import json
import time
import urllib.error
import urllib.request
from pathlib import Path
from typing import Optional

DOC_ID = "7f0b8389-13ff-4475-b536-905538fc5c41"
OUT = Path("/tmp/rag-qa")
OUT.mkdir(parents=True, exist_ok=True)

QUESTIONS = [
    ("q1", "员工出差回来后，应在多少个工作日内办理报销？"),
    ("q2", "各部门负责人出差需要谁审批？员工出差报销需要提交什么审批结果？"),
    ("q3", "出差没有住宿发票，还能不能拿住宿包干补助？"),
    ("q4", "公司年终奖发放标准和计算公式是什么？"),
]


def ask(key: str, question: str) -> Optional[dict]:
    print(f"==== {key} ====")
    print("Q:", question)
    payload = json.dumps({"question": question, "topK": 5}).encode("utf-8")
    req = urllib.request.Request(
        f"http://127.0.0.1:8080/api/documents/{DOC_ID}/ask",
        data=payload,
        headers={"Content-Type": "application/json"},
        method="POST",
    )
    t0 = time.time()
    try:
        with urllib.request.urlopen(req, timeout=300) as resp:
            raw = resp.read()
    except urllib.error.HTTPError as ex:
        raw = ex.read()
        print("HTTP", ex.code, raw.decode("utf-8", errors="replace")[:500])
        return None
    except Exception as ex:
        print("ERROR", ex)
        return None
    wall = int((time.time() - t0) * 1000)
    path = OUT / f"{key}.json"
    path.write_bytes(raw)
    text = raw.decode("utf-8", errors="replace")
    try:
        data = json.loads(text)
    except json.JSONDecodeError:
        data = json.loads(text, strict=False)
    data["_wall_ms"] = wall
    path.write_text(json.dumps(data, ensure_ascii=False, indent=2), encoding="utf-8")
    print("wall_ms", wall)
    print("status", data.get("status"), "grounded", data.get("grounded"))
    print(
        "api_total",
        data.get("totalMs"),
        "retrieval",
        data.get("retrievalMs"),
        "generation",
        data.get("generationMs"),
        "candidates",
        data.get("candidateCount"),
        "cited",
        data.get("citedCount"),
        "index",
        f"{data.get('indexStartPage')}-{data.get('indexEndPage')}",
    )
    print("ANSWER:")
    print(data.get("answer"))
    print("CITED:")
    for evidence in data.get("evidences") or []:
        print(
            f"  [{evidence['citation']}] page={evidence['pageNumber']} "
            f"chunk=#{evidence['chunkIndex']} dist={evidence['distance']:.4f}"
        )
        preview = (evidence.get("text") or "").replace("\n", " ")
        print("   ", preview[:160])
    print("CANDIDATES:")
    for evidence in data.get("candidates") or []:
        print(
            f"  [{evidence['citation']}] page={evidence['pageNumber']} "
            f"chunk=#{evidence['chunkIndex']} dist={evidence['distance']:.4f}"
        )
    print()
    return data


def main() -> None:
    for key, question in QUESTIONS:
        ask(key, question)


if __name__ == "__main__":
    main()
