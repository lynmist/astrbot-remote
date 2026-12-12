# 签名与 Release

## 一次性准备正式签名

本机没有 JDK 时用仓库里的 `generate-keystore` workflow 生成（JDK/keytool 由 GitHub Runner 提供）：

1. GitHub → Actions → **generate-keystore** → Run workflow。
2. 等运行完成，下载 artifact `astrbot-release-keystore`（保留 1 天）。
3. 把下面两样东西存进密码管理器/离线备份：
   - `release.p12`（keystore）
   - `password.txt`（store/key 密码，alias 默认 `astrbot`）
4. 在仓库 Settings → Secrets and variables → Actions 添加 4 个 secret：

   | Secret | 值 |
   |---|---|
   | `RELEASE_KEYSTORE_BASE64` | `keystore.base64` 文件内容 |
   | `RELEASE_STORE_PASSWORD` | `password.txt` |
   | `RELEASE_KEY_ALIAS` | `astrbot` |
   | `RELEASE_KEY_PASSWORD` | `password.txt` |

5. **删掉这次 workflow run 和 artifact**，本地也不要提交 keystore/密码。

> keystore 丢了就再也无法给已安装用户升级；只能换 applicationId 重发。备份优先级高于代码。

## 版本号

`release.yml` 从 tag 推出 `versionName`，从 semver 推出 `versionCode`：

- `v0.1.0` → versionName `0.1.0`，versionCode `100`
- `v0.2.0` → versionName `0.2.0`，versionCode `200`
- 补丁版 `v0.2.1` → versionCode `201`

规则：`major * 10000 + minor * 100 + patch`。必须递增，否则设备不让覆盖安装。

普通 push 构建的 release APK 仍用 debug keystore（本地/CI 没配置 secrets 时），versionCode 默认 `1`。**对外分发只发 tag Release 里的签名 APK。**

## 发一个版本

```bash
git tag v0.1.0
git push origin v0.1.0
```

`release.yml` 会：

1. 解出 keystore（`RELEASE_KEYSTORE_BASE64`）
2. 用正式签名跑 `assembleRelease`（R8）
3. `apksigner verify --print-certs` 验签
4. 把 APK 命名为 `astrbot-remote-0.1.0.apk`
5. 创建 GitHub Release，自动生成 release notes

也可以在 Actions → **release** → Run workflow 手动填 tag。

## 升级注意

- 之前从 CI artifact 装过的包是 debug keystore 签名，**不能覆盖升级到正式签名包**，需要卸载一次。
- 之后每个版本都用同一把 release keystore 签，就能正常覆盖升级。
- 首次发版后建议：装 v0.1.0 → 再装 v0.1.1，确认覆盖安装成功、数据还在。
- `applicationId` 不要改；改了等于新 App。

## 本地出正式包

```bash
cp android/keystore.properties.example android/keystore.properties
# 填绝对路径和密码；keystore.properties 已被 .gitignore 忽略
cd android && gradle :app:assembleRelease
```

没有 `keystore.properties` 时 release 走 debug 签名，只适合自用测试。
