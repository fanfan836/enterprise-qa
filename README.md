# 企业制度智能问答系统

基于本地大模型知识库的企业智能问答系统（毕业设计）。  
当前阶段：**T01–V06 + 混合检索 + 多轮流式 + 封存评估** 已交付。毕设演示可用 `./scripts/start-dev-lan.sh` 做局域网内网模拟，详见 `docs /局域网演示说明.md`。

## 应用与实验范围

主应用面向单个企业，暂以立中集团公开制度为研究样本，正式主企业待新候选比较后冻结；本地 `employee` 演示账号仅授权立中制度库。其他企业资料独立保留为补充实验语料，不混入主企业问答，也不代表实际企业上线。主企业 18 题和补充 32 题仍属待复核的开发草案，正式独立测试尚未完成。详见 [单企业主线执行说明](docs%20/语料扩充/单企业主线_20261010/单企业主线执行说明.md)。授权配置存于本地数据库，重新部署时须按范围配置恢复。

## 技术栈

| 层 | 技术 |
| --- | --- |
| 前端 | Vue 3 + Vite + TypeScript + Element Plus |
| 后端 | Spring Boot 3.4.5（Java 17） |
| 数据库 | PostgreSQL 16 + pgvector（开发用 Compose） |
| 本地模型 | Ollama（后续接入；计划使用 Spring AI 1.0.x） |

## 缺项提示

- **Docker Desktop 已可用**：开发库通过 `deploy/docker-compose.dev.yml` 启动（PostgreSQL 16 + pgvector）。
- **全局 Maven 不必安装**：使用 `backend/mvnw`（Maven Wrapper）。
- **嵌入模型**：Ollama `qwen3-embedding:0.6b`，本机实测维数 **1024**（见 `OLLAMA_EMBEDDING_DIMENSIONS`）。

## 快速启动

### 1. 后端（127.0.0.1:8080）

```bash
cd backend
set -a && source ../.env && set +a
./mvnw spring-boot:run
```

健康检查：<http://127.0.0.1:8080/api/health>  
登录页：<http://127.0.0.1:5173/login>（`admin`/`admin123`，`employee`/`employee123`）

### 2. 前端（127.0.0.1:5173）

```bash
cd frontend
npm install
npm run dev
```

页面：<http://127.0.0.1:5173>  
文档上传：<http://127.0.0.1:5173/documents>  
智能问答：<http://127.0.0.1:5173/qa>  
Vite 将 `/api` 代理到后端。

### 3. 数据库（Docker Desktop 已可用）

```bash
# 若尚无 .env：cp .env.example .env（已有则勿覆盖）
docker compose -f deploy/docker-compose.dev.yml --env-file .env up -d
```

数据库仅绑定 `127.0.0.1:5432`，使用持久化卷 `enterprise-qa-pgdata`。

后端启动前需注入数据源密码等环境变量（Spring Boot **不会**自动读根目录 `.env`）：

```bash
cd backend
set -a; source ../.env; set +a
./mvnw spring-boot:run
```

### 4. 后端测试（独立数据库）

测试配置使用 `enterprise_qa_test`，文档写入 `target/test-data`，避免测试记录混入开发数据库。首次运行需创建测试库：

```bash
docker exec enterprise-qa-postgres createdb -U enterprise_qa enterprise_qa_test
cd backend
./mvnw test
```

测试库已存在时跳过创建。若修改了数据库凭据，同步调整 `backend/src/test/resources/application-test.yml`。

## 配置说明（环境变量）

Spring Boot **不会**自动加载仓库根目录的 `.env`。  
请通过 `export` / IDE 环境变量 / `source .env` 注入，或依赖 `application.yml` 中的 `${ENV:default}`。

详见：`docs /开发环境与启动说明.md`

## 目录结构

```
backend/          Spring Boot 后端 + Maven Wrapper
frontend/         Vue 3 前端
deploy/           开发用 Docker Compose（PostgreSQL + pgvector）
data/             本地运行数据（PDF 原文件 + JSON 元数据，已 gitignore）
docs /            毕业设计文档与启动说明
.env.example      环境变量示例（勿提交真实 .env）
```

## 存储方案（T04 / T05）

| 数据 | 存储 | 说明 |
| --- | --- | --- |
| 文档元数据与按页正文 | 本地 JSON | `data/files/`、`data/metadata/`（`DocumentRepository`） |
| 分块与向量 | PostgreSQL + pgvector | `document_chunks`（`ChunkRepository` / `PgVectorChunkRepository`） |

文档与片段通过稳定 `document_id` 关联；本轮不做全面存储迁移。

启动数据库：

```bash
docker compose -f deploy/docker-compose.dev.yml --env-file .env up -d
```

启动后端前注入环境变量（Spring Boot **不会**自动读根目录 `.env`）：

```bash
set -a; source ../.env; set +a   # 在 backend 目录时
./mvnw spring-boot:run
```

## 文档 / 索引 API

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| POST | `/api/documents/upload` | 上传 PDF |
| GET | `/api/documents` | 文档列表 |
| GET | `/api/documents/{id}` | 文档详情 |
| PUT | `/api/documents/{id}/index-range` | 保存入库页码范围 |
| POST | `/api/documents/{id}/index` | 建立索引（分块 + 嵌入 + pgvector） |
| GET | `/api/documents/{id}/chunks` | 有效片段列表 |
| POST | `/api/documents/search` | 检索（默认 hybrid：向量 + BM25 + RRF） |
| POST | `/api/documents/{id}/ask/stream` | 流式 RAG 问答（SSE） |
| POST | `/api/eval/run` | 封存测试集批量评估（管理员） |

## 检索配置（阶段 B）

| 环境变量 | 默认 | 说明 |
| --- | --- | --- |
| `APP_RAG_RETRIEVAL_MODE` | `hybrid` | `vector` / `bm25` / `hybrid` |
| `APP_RAG_RRF_K` | `60` | RRF 融合常数 |
| `APP_RAG_CANDIDATE_MULTIPLIER` | `3` | 混合检索每路召回倍数 |
| `APP_RAG_TOP_K` | `5` | 最终送入模型的证据条数 |
| `APP_RAG_MAX_DISTANCE` | `0.75` | 纯向量模式距离上限 |
| `APP_RAG_MULTI_TURN_ENABLED` | `true` | 多轮追问改写检索并带入历史 |
| `APP_RAG_MAX_CONTEXT_TURNS` | `3` | 多轮带入的最近对话轮数 |

修改 Java 代码后须重启后端生效。

## 构建

```bash
cd backend && ./mvnw -DskipTests package
cd frontend && npm run build
```
