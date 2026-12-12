# LingChat 纯静态版（GitHub Pages）

浏览器直连 OpenAI 兼容接口，模型配置、会话与消息全部保存在本机 IndexedDB，**不需要任何后端**。
本目录与仓库根目录的 Spring Boot / `frontend` 完全独立，互不影响。

## 功能

- 模型配置：Base URL、API Key、模型名、温度、最大 Token、系统提示词，支持直连测试
- 多轮对话：流式输出、中途停止（保留已生成内容并标记「已停止生成」）、自动跟随底部
- 会话管理：按时间分组、删除会话；已被会话使用的模型配置禁止删除
- 阅读体验：Markdown、代码高亮与复制、token 用量、右侧问题定位、多套主题配色
- 本地数据：首次进入弹出使用须知；头部支持一键清除全部本地数据

## 本地开发

```bash
cd .github/github-pages
npm install
npm run dev
```

## 本地构建预览

```bash
npm run build
npm run preview
```

## 部署到 GitHub Pages

1. 仓库 Settings → Pages → Build and deployment → Source 选择 **GitHub Actions**。
2. 推送到 `main` 分支（或手动触发 workflow）后，`.github/workflows/deploy-github-pages.yml` 会构建并发布。
3. 访问 `https://<用户名>.github.io/<仓库名>/`。

构建使用 `base: './'`，直接适用于项目仓库 `https://<用户名>.github.io/<仓库名>/`，无需修改配置。

## 使用前提

- 目标模型服务必须允许浏览器跨域（CORS），可用下面的代码在控制台自测：
  ```js
  fetch('https://api.example.com/v1/models', {
    headers: { Authorization: 'Bearer 你的key' }
  }).then(r => console.log(r.status)).catch(console.error)
  ```
  能拿到状态码说明可直连；报 CORS 错误则需要改用转发服务（如 Cloudflare Worker）。
- 接口地址需兼容 OpenAI `POST /chat/completions`（通常以 `/v1` 结尾）。

## 数据与安全

- 配置和会话保存在 IndexedDB（库名 `lingchat-pages`），清除浏览器数据会丢失；可点击头部「清除本地数据」一次性删除全部会话与配置。
- **API Key 以明文保存在本机浏览器**：仅适合个人使用，不要使用公共电脑，注意浏览器扩展与 XSS 风险。
- 页面本身不包含任何密钥，请勿把密钥写进代码或提交到仓库。
- 更换浏览器或设备不会同步数据；目前没有云端同步或导出功能。
