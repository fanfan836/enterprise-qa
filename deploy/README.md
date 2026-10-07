# 部署相关文件

| 文件 | 说明 |
| --- | --- |
| `docker-compose.dev.yml` | 本机开发用 PostgreSQL + pgvector |
| `postgres/init/` | 数据库首次初始化脚本 |

## 本机开发数据库

```bash
# 1. 确认已安装并启动 Docker
docker --version
docker info

# 2. 从仓库根目录复制环境变量并修改密码
cp .env.example .env

# 3. 启动数据库（端口仅绑定 127.0.0.1:5432）
docker compose -f deploy/docker-compose.dev.yml --env-file .env up -d
```

若提示 `docker: command not found` 或无法连接 Docker daemon，请先安装并启动 [Docker Desktop for Mac](https://www.docker.com/products/docker-desktop/)。

当前后端健康检查不依赖数据库，未安装 Docker 时仍可先做前后端联调。

## 后续

- GitHub 管理源码版本
- 构建 Docker 镜像并部署到 Sealos（配置见后续补充）
