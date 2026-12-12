# LingChat

基于 Spring Boot、LangChain4j、MyBatis-Plus、MySQL 和 Vue 3（JavaScript）的多轮对话应用。

## 功能

- 管理任意 OpenAI 兼容模型：Base URL、API Key、模型名、温度和最大 Token
- 测试模型连接，API Key 不会完整返回前端
- 新建会话、查看及删除历史会话
- 基于 SSE 的流式回复，前端逐字展示生成过程
- 持久化多轮对话，默认携带最近 20 条消息作为上下文
- Markdown 回复、消息复制和移动端布局

## 启动后端

需要 JDK 17、Maven 和 MySQL 8。默认连接 `localhost:3306`，用户名和密码为 `root`，数据库名为 `langchain4j_demo`，连接参数可在 `src/main/resources/application.yml` 中修改。

后端不会自动初始化数据库。首次运行前请在 MySQL 客户端完整执行一次 `sql/schema.sql`，脚本会创建并选择 `langchain4j_demo` 数据库，然后创建全部数据表。

然后启动后端：

```powershell
mvn spring-boot:run
```

后端地址：`http://localhost:8080`。

## 启动前端

```powershell
cd frontend
npm install
npm run dev
```

访问 `http://localhost:5173`，在“模型配置”中添加模型后即可对话。开发服务器已将 `/api` 代理到后端。

## 构建

```powershell
mvn clean package
npm --prefix frontend run build
```
