# LingChat

基于 Spring Boot、LangChain4j、MyBatis-Plus、MySQL 和 Vue 3（JavaScript）的多轮 AI 对话应用。

同一仓库提供两种运行形态：

| 形态 | 目录 | 数据存储 | 适用场景 |
| --- | --- | --- | --- |
| 完整版 | `src/` + `frontend/` | MySQL + 后端接口 | 多人使用、需要持久化与密钥托管 |
| 纯静态版 | `.github/github-pages/` | 浏览器 IndexedDB | 个人使用、零后端、可直接部署 GitHub Pages |

## 功能

- 管理任意 OpenAI 兼容模型：Base URL、API Key、模型名、温度、最大 Token 与系统提示词
- 测试模型连接，API Key 不会完整返回前端
- 新建会话、查看及删除历史会话，已被会话使用的模型配置禁止删除
- 基于 SSE 的流式回复，前端逐字展示生成过程，支持中途停止并保留已生成内容
- 流式期间自动跟随底部，用户上滚后停止；提供「回到底部」悬浮按钮
- 对话定位：右侧问题导航轨道，可跳转到任意提问
- 持久化多轮对话，默认携带最近 20 条消息作为上下文
- Markdown 回复、代码高亮与复制、token 用量展示、多套主题配色、移动端布局

## 目录结构

```
src/                      Spring Boot 后端
frontend/                 Vue 3 前端（调用后端 API）
sql/schema.sql            数据库建表脚本
.github/github-pages/     纯静态版（浏览器直连模型，无需后端）
.github/workflows/        GitHub Pages 构建与部署
```

## 方式一：完整版（Spring Boot + MySQL）

需要 JDK 17、Maven 和 MySQL 8。默认连接 `localhost:3306`，用户名和密码为 `root`，数据库名为 `langchain4j_demo`，连接参数可在 `src/main/resources/application.yml` 中修改（支持 `DB_URL`、`DB_USERNAME`、`DB_PASSWORD`、`PORT` 环境变量覆盖）。

后端不会自动初始化数据库。首次运行前请在 MySQL 客户端完整执行一次 `sql/schema.sql`，脚本会创建并选择 `langchain4j_demo` 数据库，然后创建全部数据表。

已有数据库升级时执行：

```sql
ALTER TABLE model_config ADD COLUMN system_prompt VARCHAR(2000) NULL AFTER max_tokens;
ALTER TABLE chat_message ADD COLUMN stopped TINYINT(1) NOT NULL DEFAULT 0 AFTER duration_ms;
```

启动后端：

```powershell
mvn spring-boot:run
```

后端地址：`http://localhost:8080`。

启动前端：

```powershell
cd frontend
npm install
npm run dev
```

访问 `http://localhost:5173`，在「模型配置」中添加模型后即可对话。开发服务器已将 `/api` 代理到后端。

## 方式二：纯静态版（GitHub Pages）

不需要后端与数据库，模型请求由浏览器直接发往兼容 OpenAI 的服务，配置与会话保存在本机 IndexedDB。

```powershell
cd .github/github-pages
npm install
npm run dev
```

部署方式、跨域要求与安全注意事项见 [`.github/github-pages/README.md`](.github/github-pages/README.md)。

## 构建

完整版：

```powershell
mvn clean package
npm --prefix frontend run build
```

纯静态版：

```powershell
npm --prefix .github/github-pages run build
```
