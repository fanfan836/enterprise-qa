#!/usr/bin/env python3
"""Local live smoke check: same question, two companies, strict scope and session checks.

This verifies routing/access boundaries, not answer correctness or research performance.
"""
from datetime import datetime
import json
import os
from pathlib import Path
import urllib.error
import urllib.request

from import_corpus_batch import ROOT, LocalApi, write_json

FOLDER = ROOT / "docs /语料扩充/阶段A执行"


def login(api, username, password):
    api.call("POST", "/api/auth/login", {"username": username, "password": password})


def ask(api, question, kb_id, session_id=None):
    payload = {"question": question, "topK": 5, "knowledgeBaseId": kb_id, "sessionId": session_id}
    request = urllib.request.Request(api.base + "/api/qa/ask/stream",
            data=json.dumps(payload, ensure_ascii=False).encode("utf-8"), method="POST",
            headers={"Content-Type": "application/json", "Accept": "text/event-stream"})
    final = None
    with api.opener.open(request, timeout=180) as response:
        event = "message"
        for line in response:
            text = line.decode("utf-8").rstrip("\r\n")
            if text.startswith("event:"):
                event = text[6:].strip()
            elif text.startswith("data:"):
                value = text[5:].lstrip(" ")
                if event == "error":
                    raise RuntimeError("SSE error: " + value)
                if event == "done":
                    final = json.loads(value)
                    break
    if final is None:
        raise AssertionError("Stream ended without a done event")
    return final


def expected_http_error(api, payload, expected_status):
    request = urllib.request.Request(api.base + "/api/qa/ask/stream", method="POST",
            data=json.dumps(payload, ensure_ascii=False).encode("utf-8"),
            headers={"Content-Type": "application/json", "Accept": "text/event-stream"})
    try:
        with api.opener.open(request, timeout=10) as response:
            raise AssertionError(f"Expected HTTP {expected_status}; got {response.status}")
    except urllib.error.HTTPError as error:
        payload = json.loads(error.read())
        assert error.code == expected_status, (error.code, payload.get("message"))
        return {"http_status": error.code, "message": payload.get("message"), "passed": True}


def main():
    checkpoint = json.loads((FOLDER / "导入检查点.json").read_text())["sources"]
    admin = LocalApi("http://127.0.0.1:8080")
    login(admin, os.environ.get("EQA_ADMIN_USERNAME", "admin"), os.environ.get("EQA_ADMIN_PASSWORD", "admin123"))
    docs = admin.call("GET", "/api/documents")
    kb_to_docs = {}
    for doc in docs:
        if doc["publishStatus"] == "PUBLISHED" and doc["indexStatus"] == "INDEXED":
            kb_to_docs.setdefault(doc["knowledgeBaseId"], set()).add(doc["id"])
    report = {"checked_at": datetime.now().astimezone().isoformat(),
              "purpose": "企业范围、真实检索候选、会话隔离及授权冒烟；不是正式论文性能结果或答案正确性判定。", "checks": []}
    question = "出差回来多久报销？"
    first = None
    for cid in ["C04", "C06"]:
        kb_id = checkpoint[cid]["knowledge_base_id"]
        result = ask(admin, question, kb_id)
        actual = {ev["documentId"] for ev in result["candidates"] + result["evidences"]}
        assert actual <= kb_to_docs[kb_id], (cid, actual)
        assert set(result.get("sourceDocumentIds") or []) <= kb_to_docs[kb_id]
        assert result["documentId"] == "__KB__:" + kb_id
        report["checks"].append({"case": "same_question_separate_company", "corpus_id": cid,
                                 "passed": True, "answer_semantic_review": "not_scored", "response": result})
        if first is None:
            first = result
        write_json(FOLDER / "范围隔离与问答冒烟验收.json", report)
        print(json.dumps({"case": cid, "scope_passed": True, "answer": result["answer"],
                          "candidate_count": len(result["candidates"])}, ensure_ascii=False), flush=True)

    checks = [
        ("ambiguous_company_requires_selection", admin, {"question": question}, 400),
        ("changing_company_cannot_reuse_session", admin,
         {"question": question, "knowledgeBaseId": checkpoint["C06"]["knowledge_base_id"],
          "sessionId": first["sessionId"]}, 400),
        ("held_out_company_remains_unavailable", admin,
         {"question": "范围权限检查", "knowledgeBaseId": checkpoint["C08"]["knowledge_base_id"]}, 400),
    ]
    employee = LocalApi("http://127.0.0.1:8080")
    login(employee, "employee", os.environ.get("EQA_EMPLOYEE_PASSWORD", "employee123"))
    checks.append(("unauthorized_company_rejected_before_generation", employee,
                   {"question": question, "knowledgeBaseId": checkpoint["C07"]["knowledge_base_id"]}, 403))
    for label, api, payload, status in checks:
        outcome = expected_http_error(api, payload, status)
        report["checks"].append({"case": label, **outcome})
        print(label + ": passed", flush=True)
    report["passed"] = True
    write_json(FOLDER / "范围隔离与问答冒烟验收.json", report)


if __name__ == "__main__":
    main()
