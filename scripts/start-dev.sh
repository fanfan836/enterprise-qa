#!/bin/bash
# 在独立进程会话中启动前后端，避免随 Cursor Agent shell 退出而被杀死。
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
LOGDIR="${EQA_LOGDIR:-/tmp/eqa-logs}"
mkdir -p "$LOGDIR"

if [ -x /usr/libexec/java_home ]; then
  export JAVA_HOME="$(/usr/libexec/java_home)"
  export PATH="$JAVA_HOME/bin:$PATH"
fi
export PATH="/opt/homebrew/bin:/usr/local/bin:$PATH"

python3 - "$ROOT" "$LOGDIR" <<'PY'
from __future__ import annotations

import os
import subprocess
import sys
import time
import urllib.request
from typing import Dict, List, Optional

root, logdir = sys.argv[1], sys.argv[2]
env = os.environ.copy()

def listening(port: int) -> bool:
    import socket
    with socket.socket(socket.AF_INET, socket.SOCK_STREAM) as s:
        s.settimeout(0.3)
        return s.connect_ex(("127.0.0.1", port)) == 0

def start(name: str, args: List[str], cwd: str, log_path: str, extra_env: Optional[Dict[str, str]] = None):
    if listening(8080 if name == "backend" else 5173):
        print(f"{name} already listening")
        return
    child_env = env.copy()
    if extra_env:
        child_env.update(extra_env)
    log = open(log_path, "ab", buffering=0)
    # start_new_session=True：脱离父进程会话，Agent shell 结束时不会被连带杀掉
    proc = subprocess.Popen(
        args,
        cwd=cwd,
        env=child_env,
        stdin=subprocess.DEVNULL,
        stdout=log,
        stderr=subprocess.STDOUT,
        start_new_session=True,
    )
    print(f"{name} started pid={proc.pid} log={log_path}")

# load .env for backend
backend_env = {}
env_file = os.path.join(root, ".env")
if os.path.isfile(env_file):
    with open(env_file, encoding="utf-8") as f:
        for line in f:
            line = line.strip()
            if not line or line.startswith("#") or "=" not in line:
                continue
            k, v = line.split("=", 1)
            backend_env[k.strip()] = v.strip().strip('"').strip("'")

start(
    "backend",
    ["./mvnw", "spring-boot:run"],
    os.path.join(root, "backend"),
    os.path.join(logdir, "backend.log"),
    backend_env,
)
start(
    "frontend",
    ["npm", "run", "dev", "--", "--host", "127.0.0.1", "--port", "5173"],
    os.path.join(root, "frontend"),
    os.path.join(logdir, "frontend.log"),
    None,
)

ok_b = ok_f = False
for i in range(60):
    try:
        with urllib.request.urlopen("http://127.0.0.1:8080/api/health", timeout=1) as r:
            ok_b = r.status == 200
    except Exception:
        ok_b = False
    try:
        with urllib.request.urlopen("http://127.0.0.1:5173/", timeout=1) as r:
            ok_f = r.status == 200
    except Exception:
        ok_f = False
    if ok_b and ok_f:
        print("READY")
        print(urllib.request.urlopen("http://127.0.0.1:8080/api/health", timeout=2).read().decode())
        print("frontend:200")
        try:
            code = urllib.request.urlopen("http://127.0.0.1:5173/api/health", timeout=2).status
            print(f"proxy:{code}")
        except Exception as ex:
            print(f"proxy:fail {ex}")
        sys.exit(0)
    time.sleep(1)

print("FAILED")
for name in ("backend.log", "frontend.log"):
    path = os.path.join(logdir, name)
    print(f"--- {name} ---")
    try:
        with open(path, "rb") as f:
            data = f.read()[-4000:]
        print(data.decode("utf-8", errors="replace"))
    except Exception as ex:
        print(ex)
sys.exit(1)
PY
