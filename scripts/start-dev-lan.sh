#!/bin/bash
# 局域网演示模式：前端监听 0.0.0.0:5173，后端/数据库/Ollama 仍仅本机 127.0.0.1
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
export EQA_LAN_DEMO=1

LAN_IP=""
if command -v ipconfig >/dev/null 2>&1; then
  LAN_IP="$(ipconfig getifaddr en0 2>/dev/null || ipconfig getifaddr en1 2>/dev/null || true)"
fi
if [ -z "$LAN_IP" ] && command -v hostname >/dev/null 2>&1; then
  LAN_IP="$(hostname -I 2>/dev/null | awk '{print $1}' || true)"
fi

echo "=== 局域网演示模式 ==="
echo "本机开发：http://127.0.0.1:5173"
if [ -n "$LAN_IP" ]; then
  echo "局域网访问：http://${LAN_IP}:5173 （另一台设备需与本机同一热点/Wi‑Fi）"
else
  echo "局域网访问：http://<本机局域网IP>:5173 （请在本机「系统设置 → 网络」查看 IP）"
fi
echo "后端/数据库/Ollama 不暴露公网，仅经 Vite 代理 /api"
echo ""

# 复用 start-dev.sh，但覆盖前端 host
LOGDIR="${EQA_LOGDIR:-/tmp/eqa-logs}"
mkdir -p "$LOGDIR"

if [ -x /usr/libexec/java_home ]; then
  export JAVA_HOME="$(/usr/libexec/java_home)"
  export PATH="$JAVA_HOME/bin:$PATH"
fi
export PATH="/opt/homebrew/bin:/usr/local/bin:$PATH"

python3 - "$ROOT" "$LOGDIR" <<'PY'
import os, subprocess, sys, time, urllib.request, socket
from typing import Dict, List, Optional

root, logdir = sys.argv[1], sys.argv[2]
env = os.environ.copy()
env["EQA_LAN_DEMO"] = "1"

def listening(port: int, host: str = "127.0.0.1") -> bool:
    with socket.socket(socket.AF_INET, socket.SOCK_STREAM) as s:
        s.settimeout(0.3)
        return s.connect_ex((host, port)) == 0

def start(name, args, cwd, log_path, extra_env=None):
    port = 8080 if name == "backend" else 5173
    if listening(port):
        print(f"{name} already listening")
        return
    child_env = env.copy()
    if extra_env:
        child_env.update(extra_env)
    log = open(log_path, "ab", buffering=0)
    subprocess.Popen(
        args, cwd=cwd, env=child_env, stdin=subprocess.DEVNULL,
        stdout=log, stderr=subprocess.STDOUT, start_new_session=True,
    )
    print(f"{name} started log={log_path}")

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

start("backend", ["./mvnw", "spring-boot:run"], os.path.join(root, "backend"),
      os.path.join(logdir, "backend.log"), backend_env)
start("frontend", ["npm", "run", "dev", "--", "--host", "0.0.0.0", "--port", "5173"],
      os.path.join(root, "frontend"), os.path.join(logdir, "frontend.log"))

for _ in range(60):
    ok_b = ok_f = False
    try:
        with urllib.request.urlopen("http://127.0.0.1:8080/api/health", timeout=1) as r:
            ok_b = r.status == 200
    except Exception:
        pass
    try:
        with urllib.request.urlopen("http://127.0.0.1:5173/", timeout=1) as r:
            ok_f = r.status == 200
    except Exception:
        pass
    if ok_b and ok_f:
        print("READY")
        sys.exit(0)
    time.sleep(1)
print("FAILED — see /tmp/eqa-logs/")
sys.exit(1)
PY
