# 签名与 Release

## 铁律

**签名私钥不要放进公开仓库的任何 CI 产物。** GitHub Actions artifact、日志、Release assets 在公开仓库里
都按公开处理；base64 只是编码，不是加密。生成 keystore 只在本地、Codespace 终端或私有仓库里做。

仓库里已有的 `release.yml` 只**读取** GitHub Secrets，不会生成或上传私钥。

## 方案 A：本地 keytool（推荐）

本机没有 JDK 时先装一个（二选一）：

```powershell
winget install --id Microsoft.OpenJDK.17 -e
# 或
winget install --id EclipseAdoptium.Temurin.17.JDK -e
```

新开一个终端确认：

```powershell
keytool -version
```

生成 keystore（会提示输入两次密码；PKCS12 的 key password 与 store password 相同，直接回车即可）：

```powershell
keytool -genkeypair -v `
  -keystore "$env:USERPROFILE\astrbot-release.p12" `
  -storetype PKCS12 `
  -alias astrbot `
  -keyalg RSA -keysize 4096 -validity 10000 `
  -dname "CN=AstrBot Remote, OU=Mobile, O=lingyun14, C=CN"
```

检查并记下证书指纹：

```powershell
keytool -list -v -keystore "$env:USERPROFILE\astrbot-release.p12" -alias astrbot
```

把 `astrbot-release.p12` 和密码存进密码管理器 + 离线备份。**丢失后无法再给已安装用户升级。**

### 添加 GitHub Secrets

1. 生成本地 base64（只放进 Secret 输入框，不要提交、不要发聊天）：

   ```powershell
   [Convert]::ToBase64String([IO.File]::ReadAllBytes("$env:USERPROFILE\astrbot-release.p12")) | Set-Clipboard
   ```

2. 仓库 Settings → Secrets and variables → Actions，添加：

   | Secret | 值 |
   |---|---|
   | `RELEASE_KEYSTORE_BASE64` | 上一步剪贴板里的 base64 |
   | `RELEASE_STORE_PASSWORD` | keystore 密码 |
   | `RELEASE_KEY_ALIAS` | `astrbot` |
   | `RELEASE_KEY_PASSWORD` | keystore 密码（PKCS12 相同） |

3. 清空剪贴板/临时文件，确认 `astrbot-release.p12` 不在仓库目录里。

### 本地出正式包（可选）

```bash
cp android/keystore.properties.example android/keystore.properties
# 填绝对路径和密码；keystore.properties 已被 .gitignore 忽略
```

没有 `keystore.properties` 时 release 走 debug 签名，只适合自测。

## 方案 B：GitHub Codespaces（没有本地 JDK 时）

Codespace 的终端是私有的，不会产生公开 artifact：

1. 仓库 Code → Codespaces → 新建（分支 `main`）
2. 在终端里跑上面的 `keytool` 命令（镜像里通常自带 Java；没有就 `sudo apt-get install -y openjdk-17-jdk-headless`）
3. 直接把值写进 Secrets（Codespaces 里的 `gh` 通常已登录）：

   ```bash
   base64 -w0 ~/astrbot-release.p12 > ~/keystore.base64
   gh secret set RELEASE_KEYSTORE_BASE64 < ~/keystore.base64
   gh secret set RELEASE_STORE_PASSWORD --body '你的密码'
   gh secret set RELEASE_KEY_ALIAS --body astrbot
   gh secret set RELEASE_KEY_PASSWORD --body '你的密码'
   ```

4. 把 `astrbot-release.p12` 下载到本地备份，然后删除 Codespace

## 方案 C：临时私有仓库

如果一定要用 CI 的 keytool：新建一个**私有**仓库，只放生成脚本（`workflow_dispatch`），跑完下载 artifact，
然后删除仓库。不要在原公开仓库里生成。

## 版本号

`release.yml` 从 tag 推出 `versionName`，从 semver 推出 `versionCode`：

- `v0.1.0` → `0.1.0` / `100`
- `v0.2.0` → `0.2.0` / `200`
- `v0.2.1` → `0.2.1` / `201`

规则：`major * 10000 + minor * 100 + patch`。必须递增，否则设备不让覆盖安装。

普通 push 构建的 release APK 没配置 Secrets 时仍是 debug 签名，versionCode 默认 `1`。
**对外只发 tag Release 里的签名 APK。**

## 发一个版本

```bash
git tag v0.1.0
git push origin v0.1.0
```

`release.yml` 会：

1. 从 `RELEASE_KEYSTORE_BASE64` 解出 keystore
2. 用正式签名跑 `assembleRelease`（R8）
3. `apksigner verify --print-certs` 验签
4. APK 命名为 `astrbot-remote-0.1.0.apk`
5. 创建 GitHub Release，自动生成 release notes

也可以在 Actions → **release** → Run workflow 手动填 tag。

## 升级注意

- 之前从 CI artifact 装过的包是 debug keystore 签名，**不能覆盖升级到正式签名包**，需要卸载一次。
- 之后每个版本用同一把 release keystore 签，才能正常覆盖升级。
- 首次发版后建议装 v0.1.0 → 再装 v0.1.1，确认覆盖安装成功、数据还在。
- `applicationId` 不要改；改了等于新 App。
