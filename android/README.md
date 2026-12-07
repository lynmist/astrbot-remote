# AstrBot 远程控制 · Android

原生 Compose 客户端。设计取自 `design/prototype`（endfield / minimal），接口按 AstrBot OpenAPI v1。

## 决策

| 项 | 取值 |
|---|---|
| 包名 | `app.lingyun.astrbot.remote` |
| 应用名 | AstrBot远程控制 |
| 桌面短名 | Astr远程控制 |
| minSdk / targetSdk | 29 / 35 |
| 范围 | 全量（API Key + 管理员 JWT） |
| 构建 | GitHub Actions |
| 分发 | GitHub Releases |

## 结构

```
android/
  app/                       单 Activity + Compose
    src/main/java/app/lingyun/astrbot/remote/
      MainActivity.kt
      AstrBotRemoteApp.kt
      ui/AstrBotApp.kt       4 个 tab 的导航壳
      ui/theme/              endfield 令牌与字体
```

后续按 `core:data`、`core:design`、`feature:*` 拆分；M0 先保证 CI 出包。

## 构建

CI 在 `.github/workflows/android.yml`，push 产出 debug APK artifact。

本地需要 JDK 17 + Android SDK，或直接用 GitHub Actions。

## 路线

- M0 骨架 + CI 出包（当前）
- M1 连接 / Key+JWT / 真实 `/plugins` 冒烟
- M2 总览、适配器、提供商
- M3 插件、人格、MCP、Skills
- M4 聊天（WS 流式、思考/工具、附件）
- M5 系统页（更新/备份/日志/任务/知识库/管理行为）
- M6 插件 WebView、通知、签名发布

## 许可

本仓库（含 App 与设计原型）以 **GNU Affero General Public License v3.0** 发布，全文见仓库根目录 `LICENSE`。

- SPDX：`AGPL-3.0-only`
- 允许自用、修改、分发（含商用），前提是保留版权声明、以同一协议开放衍生作品源码，并且**通过网络提供服务时也要向使用者提供源码**（AGPL 第 13 条，因此 App 内「关于 → 开源许可」必须能拿到对应源码）。
- 非官方客户端：AstrBot 本体是独立项目，按自己的协议发布；本 App 与它没有隶属关系。

