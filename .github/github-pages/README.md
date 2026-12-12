# LingChat 纯静态版（GitHub Pages）

浏览器直连 OpenAI 兼容接口，模型配置、会话与消息全部保存在本机 IndexedDB，**不需要任何后端**。
本目录与仓库根目录的 Spring Boot / `frontend` 完全独立，互不影响。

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
2. 推送到 `master` 分支（或手动触发 workflow）后，`.github/workflows/deploy-github-pages.yml` 会构建并发布。
3. 访问 `https://<用户名>.github.io/<仓库名>/`。

构建使用 `base: './'`，因此用户主页仓库（`<用户名>.github.io`）与项目仓库都能直接使用，无需改配置。

## 使用前提

- 目标模型服务必须允许浏览器跨域（CORS），可用下面的代码在控制台自测：
  ```js
  fetch('https://api.example.com/v1/models', {
    headers: { Authorization: 'Bearer 你的key' }
  }).then(r => console.log(r.status)).catch(console.error)
  ```
  能拿到状态码说明可直连；报 CORS 错误则需要改用转发服务（如 Cloudflare Worker）。
- 接口地址需兼容 OpenAI `POST /chat/completions`。

## 数据与安全

- 配置和会话保存在 IndexedDB（库名 `lingchat-pages`），清除浏览器数据会丢失。
- **API Key 以明文保存在本机浏览器**：不要使用公共电脑，注意浏览器扩展与 XSS 风险。
- 页面本身不包含任何密钥，请勿把密钥写进代码或提交到仓库。
- 更换浏览器或设备不会同步数据；如需迁移，可手动导出 IndexedDB 或后续补充导入导出功能。
