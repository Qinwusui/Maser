# Maser 的 GitHub Actions

## 测试和构建

推送 `master`、向 `master` 提 PR 或在 Actions → Maser CI → Run workflow 手动运行。普通检查不需要签名密钥。它执行单元测试，构建 Debug APK 和设备测试 APK，检查宿主没有内置 VPN 引擎，并验证 N2N 插件的 DEX、JNI、依赖和 16 KiB ELF 对齐。编译设备测试不等于真机运行。

在对应运行的 Artifacts 下载 `maser-debug-and-n2n` 或 `maser-unit-tests`（保留 7 天）。Debug 默认使用 `https://example.invalid`，不是线上客户端。Tailcat AAR 和 `maser-tailcat-plugin` 在 `anki-tailcat` 仓库的 CI 生成，不向本仓库提供其访问凭据。`.mvpn` 是待签名上传包，使用工作流运行号作为测试版本；投放前确认版本高于注册表已有版本，按 [VPN.md](VPN.md) 走后台签名与发布流程。

## 一次性设置正式签名

在仓库 Settings → Environments 创建 `android-release`，只放行受保护的 `v*` 标签并设置人工审批。限制谁能创建和修改版本标签。请只在该环境配置以下值，不写入仓库、日志或 PR：

| 类型 | 名称 | 值 |
| --- | --- | --- |
| Secret | `MASER_KEYSTORE_B64` | 正式 Android 签名库的单行 Base64 |
| Secret | `MASER_STORE_PASSWORD` | 签名库密码 |
| Secret | `MASER_KEY_ALIAS` | 签名别名 |
| Secret | `MASER_KEY_PASSWORD` | 签名密钥密码 |
| Variable | `MASER_API_BASE_URL` | HTTPS 源地址，不含路径或末尾斜杠 |
| Variable | `MASER_PATCH_PUBLIC_KEY` | 更新签名公钥（32 字节的 Base64） |
| Variable | `MASER_VPN_PUBLIC_KEY` | 插件签名公钥（32 字节的 Base64） |
| Variable | `MASER_CERTIFICATE_SHA256` | 已发行 APK 签名证书的 SHA-256，64 位十六进制，无冒号 |

无需上传服务器私钥、更新或插件签名私钥、管理员令牌。若不允许 GitHub 托管 Android 签名库，请保留本地签名；缺少任意配置时标签构建会失败，不会降级为调试签名。

## 生成候选版本

1. 提高 `app/build.gradle.kts` 的 `versionCode` 和 `versionName`，合并到 `master`。确认 CI 通过后才推送与 `versionName` 一致的新标签，例如下一版为 `1.4.2` 时用 `v1.4.2`。不要重打已发行版本的标签。
2. 标签任务重新运行 CI，检查提交属于 `master` 并验证版本。审批后构建签名 APK，校验证书、签名方案、包名和 16 KiB 对齐。签名 APK 会作为 Actions 产物保留 7 天，草稿并不限制有权下载 Actions 产物的用户。
3. 如果已有正式 GitHub Release，任务下载上一版 `Maser-vX.Y.Z-arm64-v8a.apk`，验证签名和版本递增，生成 BSDIFF，再用客户端补丁代码还原并逐字节对比。首次仅生成全量 APK。已有正式版但基包缺失或校验失败时会停止。
4. 在 Releases 检查草稿及 `SHA256SUMS`，确认后人工发布。差分基准是 GitHub 上一正式版，不一定等于生产服务器版本。原始 `.bsdiff` 不是已签名的在线更新包；上线前必须核对基包哈希，单独执行服务端签名和投放。工作流不连接生产服务器。
