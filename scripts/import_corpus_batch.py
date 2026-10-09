#!/usr/bin/env python3
"""Import a reviewed local corpus manifest through the authenticated application API.

Dry-run is the default. Checkpoints make reruns safe; credentials/cookies are never saved.
Existing document grants are preserved. A held-out source is indexed but kept unpublished.
"""
from __future__ import annotations

import argparse
import hashlib
import http.cookiejar
import json
import os
from pathlib import Path
import time
import urllib.error
import urllib.parse
import urllib.request
import uuid
from datetime import datetime

ROOT = Path(__file__).resolve().parents[1]


def write_json(path: Path, value):
    path.parent.mkdir(parents=True, exist_ok=True)
    temp = path.with_suffix(path.suffix + ".tmp")
    temp.write_text(json.dumps(value, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    temp.replace(path)


class LocalApi:
    def __init__(self, base: str):
        parsed = urllib.parse.urlsplit(base)
        if parsed.scheme != "http" or parsed.hostname not in {"127.0.0.1", "localhost"}:
            raise ValueError("This importer is restricted to the local application")
        self.base = base.rstrip("/")
        self.opener = urllib.request.build_opener(
            urllib.request.HTTPCookieProcessor(http.cookiejar.CookieJar()))

    def call(self, method: str, path: str, payload=None, *, body=None, content_type=None, timeout=300):
        headers = {}
        if payload is not None:
            body = json.dumps(payload, ensure_ascii=False).encode("utf-8")
            content_type = "application/json"
        if content_type:
            headers["Content-Type"] = content_type
        request = urllib.request.Request(self.base + path, data=body, headers=headers, method=method)
        try:
            with self.opener.open(request, timeout=timeout) as response:
                data = response.read()
                return json.loads(data) if data else None
        except urllib.error.HTTPError as error:
            raw = error.read().decode("utf-8", errors="replace")
            try:
                message = json.loads(raw).get("message", "request failed")
            except ValueError:
                message = "request failed"
            raise RuntimeError(f"{method} {path}: HTTP {error.code}: {message}") from None

    def upload(self, source, kb_id):
        boundary = "EqaCorpus" + uuid.uuid4().hex
        filename = source["upload_filename"]
        header = (
            f"--{boundary}\r\nContent-Disposition: form-data; name=\"file\"; "
            f"filename=\"{filename}\"\r\nContent-Type: application/pdf\r\n\r\n"
        ).encode("utf-8")
        body = header + (ROOT / source["local_pdf"]).read_bytes() + f"\r\n--{boundary}--\r\n".encode()
        path = "/api/documents/upload?knowledgeBaseId=" + urllib.parse.quote(kb_id, safe="")
        return self.call("POST", path, body=body, content_type=f"multipart/form-data; boundary={boundary}")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("manifest", type=Path)
    parser.add_argument("--base-url", default="http://127.0.0.1:8080")
    parser.add_argument("--apply", action="store_true")
    parser.add_argument("--demo-admin", action="store_true", help="Use this project's seeded local demo account")
    args = parser.parse_args()
    manifest = json.loads(args.manifest.read_text(encoding="utf-8"))
    sources = manifest["sources"]
    hashes = set()
    for source in sources:
        path = ROOT / source["local_pdf"]
        digest = hashlib.sha256(path.read_bytes()).hexdigest()
        if digest != source["sha256"] or digest in hashes:
            raise ValueError(f"{source['corpus_id']}: source hash mismatch or duplicate")
        hashes.add(digest)
        start, end = source["selected_range"]
        if not 1 <= start <= end <= source["pages"]:
            raise ValueError(f"{source['corpus_id']}: invalid range")
    print(json.dumps({"mode": "apply" if args.apply else "dry_run", "sources": len(sources),
                      "selected_pdf_pages": sum(s["selected_range"][1] - s["selected_range"][0] + 1 for s in sources)},
                     ensure_ascii=False), flush=True)
    if not args.apply:
        return

    password = os.environ.get("EQA_ADMIN_PASSWORD")
    username = os.environ.get("EQA_ADMIN_USERNAME", "admin")
    if not password and args.demo_admin:
        password = "admin123"
    if not password:
        raise ValueError("Set EQA_ADMIN_PASSWORD or explicitly use --demo-admin")
    api = LocalApi(args.base_url)
    api.call("POST", "/api/auth/login", {"username": username, "password": password})
    password = None
    output_dir = args.manifest.parent
    checkpoint_path = output_dir / "导入检查点.json"
    checkpoint = json.loads(checkpoint_path.read_text()) if checkpoint_path.exists() else {"sources": {}}
    checkpoint["manifest_sha256"] = hashlib.sha256(args.manifest.read_bytes()).hexdigest()
    bases = api.call("GET", "/api/knowledge-bases")
    existing = api.call("GET", "/api/documents")
    details = [api.call("GET", "/api/documents/" + item["id"]) for item in existing]
    by_hash = {item["fileHash"]: item for item in details}

    for source in sources:
        cid = source["corpus_id"]
        started = time.monotonic()
        state = checkpoint["sources"].setdefault(cid, {})
        try:
            kb_id = source.get("existing_knowledge_base_id")
            if kb_id:
                kb = next((b for b in bases if b["id"] == kb_id), None)
                if kb is None:
                    raise ValueError(f"{cid}: configured knowledge base no longer exists")
            else:
                kb = next((b for b in bases if b["name"] == source["knowledge_base_name"]), None)
                if kb is None:
                    kb = api.call("POST", "/api/knowledge-bases", {
                        "name": source["knowledge_base_name"],
                        "description": source["knowledge_base_description"],
                        "status": "ENABLED" if source["publish"] else "DISABLED",
                    })
                    bases.append(kb)
                kb_id = kb["id"]
            state["knowledge_base_id"] = kb_id
            write_json(checkpoint_path, checkpoint)

            detail = by_hash.get(source["sha256"])
            if detail is None:
                detail = api.upload(source, kb_id)
                by_hash[source["sha256"]] = detail
            if detail["knowledgeBaseId"] != kb_id or detail["fileHash"] != source["sha256"]:
                raise ValueError(f"{cid}: existing document company/hash mismatch")
            if source.get("existing_document_id") and detail["id"] != source["existing_document_id"]:
                raise ValueError(f"{cid}: source unexpectedly maps to a different document")
            doc_id = detail["id"]
            state.update({"document_id": doc_id, "parse_status": detail["parseStatus"], "stage": "parsed"})
            write_json(checkpoint_path, checkpoint)
            if detail["parseStatus"] != "PARSED" or detail["totalPages"] != source["pages"]:
                raise ValueError(f"{cid}: PDF parse or page-count mismatch")
            start, end = source["selected_range"]
            if (detail["indexStartPage"], detail["indexEndPage"]) != (start, end):
                detail = api.call("PUT", f"/api/documents/{doc_id}/index-range", {"startPage": start, "endPage": end})
            index = api.call("POST", f"/api/documents/{doc_id}/index")
            state.update({"stage": "indexed", "index": index})
            write_json(checkpoint_path, checkpoint)
            if source["publish"]:
                detail = api.call("GET", f"/api/documents/{doc_id}")
                if detail["publishStatus"] != "PUBLISHED":
                    api.call("POST", f"/api/documents/{doc_id}/publish")
            detail = api.call("GET", f"/api/documents/{doc_id}")
            chunks = api.call("GET", f"/api/documents/{doc_id}/chunks")
            if not chunks or len(chunks) != detail["chunkCount"]:
                raise ValueError(f"{cid}: active chunk count mismatch")
            if any(not start <= chunk["pageNumber"] <= end or not chunk["hasEmbedding"]
                   or chunk["embeddingDimensions"] != detail["embeddingDimensions"] for chunk in chunks):
                raise ValueError(f"{cid}: invalid page or embedding in active chunks")
            if detail["publishStatus"] != ("PUBLISHED" if source["publish"] else "DRAFT"):
                raise ValueError(f"{cid}: unexpected publication state")
            if not source["publish"] and kb["status"] != "DISABLED":
                raise ValueError(f"{cid}: held-out knowledge base must remain disabled")
            state.update({"stage": "verified", "selected_range": [start, end],
                          "chunk_count": len(chunks), "index_version_key": detail["indexVersionKey"],
                          "publish_status": detail["publishStatus"], "sha256": detail["fileHash"],
                          "checked_at": datetime.now().astimezone().isoformat(),
                          "elapsed_seconds": round(time.monotonic() - started, 3)})
            write_json(output_dir / "运行元数据" / f"{cid}.json", detail)
            write_json(output_dir / "活动分块" / f"{cid}.json", chunks)
            write_json(checkpoint_path, checkpoint)
            print(json.dumps({"corpus_id": cid, "stage": "verified", "chunks": len(chunks),
                              "range": [start, end], "publish_status": detail["publishStatus"]}, ensure_ascii=False), flush=True)
        except Exception as error:
            state["error"] = str(error)
            state["failed_at"] = datetime.now().astimezone().isoformat()
            write_json(checkpoint_path, checkpoint)
            raise

    documents = api.call("GET", "/api/documents")
    write_json(output_dir / "运行文档清单.json", documents)
    write_json(output_dir / "运行知识库清单.json", api.call("GET", "/api/knowledge-bases"))
    print("Batch verified; grants were not changed.", flush=True)


if __name__ == "__main__":
    main()
