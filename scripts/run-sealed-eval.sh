#!/bin/bash
# 运行封存测试集批量评估（需 Ollama + 后端 + 已索引文档）
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
MODE="${1:-hybrid}"
OUT="${2:-/tmp/eqa-sealed-eval-${MODE}.json}"

curl -s -c /tmp/eqa-eval-c.txt -X POST http://127.0.0.1:8080/api/auth/login \
  -H 'Content-Type: application/json' \
  -d '{"username":"admin","password":"admin123"}' >/dev/null

echo "Running sealed eval (retrievalMode=$MODE) ..."
curl -s -b /tmp/eqa-eval-c.txt -X POST http://127.0.0.1:8080/api/eval/run \
  -H 'Content-Type: application/json' \
  -d "{\"retrievalMode\":\"$MODE\"}" | tee "$OUT" | python3 -c "
import sys, json
d = json.load(sys.stdin)
print('version:', d.get('testSetVersion'))
print('mode:', d.get('retrievalMode'))
print('groundedMatch:', d.get('groundedMatchCount'), '/', d.get('totalCases'))
print('refusalMatch:', d.get('refusalMatchCount'), '/', d.get('totalCases'))
print('keywordPass:', d.get('keywordPassCount'), '/', d.get('totalCases'))
print('avgTotalMs:', int(d.get('avgTotalMs', 0)))
print('saved:', '$OUT')
"
