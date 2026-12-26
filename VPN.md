# Maser VPN · 构建、联调与发布

Maser 的 Android 宿主和插件各自构建。`vpn-api` 是唯一共享的 Java 接口，`app` 的 `vpn` 包包含插件管理器、签名检查、Binder 控制器和 `:vpn` 前台服务。`vpnlib` 保留 BSDIFF；N2N 的原始 C 代码由 `plugins/n2n` 单独链接。Tailcat 使用 `tailcat-network` 的 gomobile 绑定，原版 Tailcat 的账户、聊天和 UI 不进入 Maser。

## 本机联调

从 GitHub 检出 `Qinwusui/anki-tailcat` 后，`tailcat-network` 的源码位于该仓库的 `tailcat-network/` 子目录。可用 `TAILCAT_NETWORK_ROOT` 指定它，或将其单独检出为下述同级目录。

下列命令在 Maser 项目根目录执行。需要 JDK 25、Android SDK、ARM64 NDK 27.3（N2N）和 26.1（Tailcat）、Go、Homebrew PostgreSQL 17、Redis 与 OpenSSL。默认将三个服务端/网络项目放在 `~/projects` 下；服务端的 Go `replace` 要求 `maser-server` 与 `tailcat-network` 为同级目录。

```bash
export JAVA_HOME=/opt/homebrew/opt/openjdk@25
export ANDROID_HOME="$HOME/Library/Android/sdk"
M="$PWD"; S="$HOME/projects/maser-server"; T="$HOME/projects/tailcat-network"
# 已准备且运行时，先用 "$S/tools/vpn/check.sh" 检查，不必重做初始化。
# 只停止本套隔离进程，保留数据、开发 CA 和密钥。
"$S/tools/vpn/stop.sh"
"$S/tools/vpn/prepare.sh"
"$S/tools/vpn/start.sh" --emulator
plugins/n2n/build.sh 1
"$T/scripts/gomobile-bind.sh" --android-only
plugins/tailcat/build.sh 1
# 以下两步只为调试：把单独的本地 CA 加入 Go DERP 的开发信任链。
MASER_DEV_DERP_CA="$S/data/vpn-dev/tls/ca.crt" "$T/scripts/gomobile-bind.sh" --android-only
TAILCAT_ENGINE_AAR="$T/dist/dev/tailcatengine.aar" plugins/tailcat/build.sh 2
"$S/tools/vpn/smoke.sh" --dev-revision "$M/build/plugins/n2n-1.mvpn" "$M/build/plugins/dev/tailcat-2.mvpn"
tools/build-vpn-dev.sh
```

- 首次在全新机器运行 `prepare` 前需提供独立的开发用 `signing.key` 和 `signing.pub`，详见服务端 `docs/VPN_DEV.md`。本机已有，勿重新生成。`--dev-revision` 仅在本地重复构建导致相同版本内容冲突时生成新版本，绝不用于生产。
- 管理端 `https://localhost:18443/admin`；TLS 使用开发 CA。隔离管理员凭据在 `~/projects/maser-server/data/vpn-dev/settings.json`，不要复制到项目或日志。访问 API 可用 `curl --cacert "$S/data/vpn-dev/tls/ca.crt" https://localhost:18443/health`，无需更改系统信任设置。
- 运行 `smoke.sh` 会在隔离环境上传、激活插件，切换新建房间默认值，创建并清理测试房，最后保留 Tailcat 和最低版本号 10。初始代理游戏白名单为空；实际联机前在「动态配置与游戏」添加已安装游戏的包名。未命中白名单时 Tailcat 不允许加入；N2N 可以仅获取 EasyN2N 参数，均不建立全局隧道。
- `app/build/outputs/apk/debug/app-debug.apk` 使用模拟器主机别名 `10.0.2.2:18443`，仅 Debug 信任该地址的本地 CA。它不是公网或真机版本。`tools/vpn/stop.sh` 在服务端目录下按进程身份停止这套服务。

## 运行约束

- 创建页从 `GET /api/v1/vpn/room-engines` 读取预选项和可用状态，房主选择 N2N（1–100 人，兼容电脑版 EasyN2N）或 Tailcat（2–40 人，仅 Maser）。`POST /rooms` 的 `engineId` 缺省固定使用 N2N；后台预选不会覆盖明确选择，也不会更改已有房间。加入/邀请先查询房间实际底座。下载与验证安排在退出旧房之前。房间底座和协议固定，插件按下次连接时服务器批准的版本更新；升级或切换时需先等旧 VPN 进程退出。没有可用版本时不跨底座降级。
- 服务端签名覆盖整个 `.mvpn` 的 SHA-256 和独立签名域。发布包包含 `manifest.json`、`plugin.jar` 与 `lib/arm64-v8a/*.so`。下载使用同源 HTTPS、ETag/Range、完整性校验。先在私有临时目录只读写入，再原子安装；加载时重新验签并逐文件核对。`development:true` 只允许隔离注册表与 Debug 宿主。
- `DexClassLoader` 只继承平台和 `VpnEngine`、`VpnHost`，不借用宿主的第三方库。入口类需要 public 无参构造器，插件自行加载 JNI。D8 目标 API 24；若引入混淆，必须保留入口、Java SPI 和 JNI 类型/回调名称。不得将私钥或连接配置写入日志、文件、Intent 或插件清单。
- 两次连续加载故障将按摘要隔离该版本。只有服务端通过 `previousOf` 明确批准、曾成功联机且本机仍通过验证的直接上一版本才可回退。撤销、未激活或不同底座的包不会作为候选。进程隔离解决生命周期与原生崩溃问题，**不是权限沙箱**；能签发插件等同于能分发应用权限下的代码。

## 自动化验证

```bash
./gradlew testDebugUnitTest
python3 plugins/n2n/tests/verify-package.py
# 需要启动上面的本机服务及完成 smoke。测试后自动删除临时 AVD；仅卸载脚本自行新增且未被共享的镜像。
tools/test-16k.sh --local
```

`tools/test-plugins.sh <临时模拟器序列号>` 用一次性测试密钥构建隔离测试包。`--local` 使用 smoke 返回的真实签名清单，通过 HTTPS 下载两个包。两种模式均以独立进程运行真实 JNI 自检。N2N/Tailcat 的引擎测试通过 socketpair 测试数据接口，不代表已验证双真机和真实游戏。原生库页兼容必须以设备 `getconf PAGE_SIZE` 实测为准。

## 生产准备

1. 参考服务端 `docs/VPN_DEPLOY.md`、`docs/API_CONTRACT.md`。生产使用独立持久化 Ed25519 密钥；只将 32 字节公钥的标准 Base64 传给 Gradle。普通 APK 更新公钥、插件公钥、开发公钥不可混用。
2. 上传 **非 dev** 的 N2N 和 Tailcat 插件，确认签名、运行时和节点健康；使用真实生产公钥构建 `./gradlew -Pmaser.vpnPublicKey="$(cat /secure/vpn/signing.pub)" assembleRelease`，执行 `tools/verify-release.sh`。禁止分发测试密钥构建或开发 AAR。
3. 本版建房协议有变更，服务端与 APK 1.4.1（版本号 11）须配套上线。上线前确认两种底座均可用，先发布可下载的更新，再由管理员设置最低版本为 11。修改预选项不等于停用另一种联机方式。回滚时保留仍有开放房间的服务。
4. 上线前另验 API 24/34/37、VPN 授权及撤销、双机跨网、候选直连、真实 DERP 回退、白名单游戏发现、后台稳定性和 40 人负载。部署与 DNS 变更需单独授权。
