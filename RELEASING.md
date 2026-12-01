# 发布与更新流程

Keep-Screen-On 在 LSPosed 官方模块仓库发布新版本的完整流程。

## 0. 关键地址

| 用途 | 地址 |
| --- | --- |
| 源码仓库 | https://github.com/H1DDENADM1N/Keep-Screen-On |
| 模块仓库（只放文档和 Release） | https://github.com/Xposed-Modules-Repo/io.github.h1ddenadm1n.keepscreenon |
| LSPosed 模块页 / 全部版本 | https://modules.lsposed.org/module/io.github.h1ddenadm1n.keepscreenon/#releases |
| 新模块申请 / 申诉入口 | https://github.com/Xposed-Modules-Repo/submission/issues |

模块仓库不存放源码，只存放 `README.md`、`README_en.md`（如有 `LICENSE`、`SUMMARY` 一并同步）与各版本 Release；源码始终在本节第一行的源码仓库。

## 1. 不可变项

以下内容一旦改变，会被当成另一个模块，老用户无法覆盖升级：

| 项目 | 当前值 | 说明 |
| --- | --- | --- |
| applicationId | `io.github.h1ddenadm1n.keepscreenon` | 模块仓库名必须与之一致 |
| 签名密钥 | `keystore.properties` 指向的 JKS | 不入库；丢失后只能换包名或让用户卸载重装 |
| Java 包 / 入口 | `com.keepscreenon` / `com.keepscreenon.ModuleMain` | 与 `java_init.list` 中的入口类对应 |
| Xposed 元数据格式 | libxposed API 102 | `module.prop` 只保留 `minApiVersion`/`targetApiVersion`/`staticScope`，不要加旧字段 |
| 模块仓库 Description | `Keep-Screen-On` | 为空不会被收录 |

签名密钥请离线备份（密码管理器或加密介质），并与源码仓库分开保管。

## 2. 版本号与 tag 规则

- `versionCode` 必须严格递增（整数）。
- `versionName` 使用语义化版本，如 `1.0.1`。
- Release tag 必须是 **`versionCode-versionName`**：

| versionCode | versionName | tag |
| --- | --- | --- |
| 1 | 1.0.0 | `1-1.0.0`（首个版本） |
| 2 | 1.0.1 | `2-1.0.1` |
| 3 | 1.1.0 | `3-1.1.0` |

标签中的空格会被官方机器人替换为下划线，但不要主动使用空格。

## 3. 首次发布（一次性）

1. **申请模块仓库**：源码已发布，但 `Xposed-Modules-Repo/io.github.h1ddenadm1n.keepscreenon` 尚不存在。到 [submission](https://github.com/Xposed-Modules-Repo/submission/issues) 开 issue，附上包名（applicationId）、源码仓库地址、一句话描述；获得模块仓库的 maintain 权限后继续。
2. **备份签名密钥**：`C:/Users/user0/Documents/Keep-Screen-On-signing/keep-screen-on-release.jks`（别名 `keepscreen`，密码在未入库的 `keystore.properties`）。
3. **设置模块仓库 Description**（网页手动填写，必须非空）；如需模块页一句话摘要，再维护 `SUMMARY` 文件。

## 4. 每次发版步骤

### 4.1 准备构建环境

本机默认 Java 版本可能过低，Gradle 会失败；使用仓库外的 JDK 17：

```bash
export JAVA_HOME="C:/Users/user0/Documents/Keep-Music-Playing/.tools/jdk-17.0.21.1+2"
export PATH="$JAVA_HOME/bin:$PATH"
```

macOS / Linux 换成已安装的 JDK 17 路径即可。

### 4.2 修改版本并构建

编辑 `app/build.gradle`：

```groovy
versionCode 1
versionName "1.0.0"
```

构建：

```bash
./gradlew :app:assembleRelease :app:lintRelease
```

产物：`app/build/outputs/apk/release/app-release.apk`，签名读取未提交的 `keystore.properties`。

### 4.3 构建后自检

```bash
SDK=/c/Users/user0/AppData/Local/Android/Sdk
"$SDK/build-tools/36.0.0/aapt2.exe" dump badging app/build/outputs/apk/release/app-release.apk | head -2
unzip -l app/build/outputs/apk/release/app-release.apk | grep META-INF/xposed
"$SDK/build-tools/36.0.0/apksigner.bat" verify --print-certs app/build/outputs/apk/release/app-release.apk
```

预期：

- `package` 为 `io.github.h1ddenadm1n.keepscreenon`，`versionCode`/`versionName` 与本次版本一致；
- 包含 `META-INF/xposed/module.prop`、`scope.list`、`java_init.list`；
- 签名证书与上一版本相同。

约 2 MB 的体积是正常的：`libxposed:api` 为 `compileOnly`，运行时由框架提供；`service` 依赖与未开启 R8 会让包体偏大。

### 4.4 真机验证（必做）

```bash
adb install -r app/build/outputs/apk/release/app-release.apk
adb reboot
```

重启并重新连接 ADB 后验证：

1. LSPosed 中模块仍启用，作用域包含「系统框架」与「System UI」；
2. 打开模块，模式/亮度仍为上次配置（同包名升级会保留配置）；
3. 按 README 第 9 节验证矩阵测试：常亮不超时息屏、亮度滑条随动、极限模式吞电源键、锁屏不弹出、关闭后亮度还原；
4. 日志正常：

```bash
adb logcat -s KSO KSO-System KSO-Keyguard KSO-Bright
```

未通过验证不要发布。

### 4.5 提交源码

只提交与本次发版相关的文件，不要引入 `keystore.properties`、JKS、构建产物：

```bash
git status
git add app/build.gradle README.md README_en.md RELEASING.md release/vX.Y.Z.md
git commit -m "Release X.Y.Z"
git push origin main
```

### 4.6 同步模块仓库文档（仅当文档有改动）

模块仓库不放源码。该仓库的 `git push` 在本机经常出现 HTTP/2 中断，推荐用 GitHub Contents API：

```bash
for f in README.md README_en.md; do
  name=$(basename "$f")
  node -e "const fs=require('fs');const c=fs.readFileSync(process.argv[1]).toString('base64');fs.writeFileSync('release/.body.json',JSON.stringify({message:'Update '+process.argv[2],content:c}))" "$f" "$name"
  gh api --method PUT "repos/Xposed-Modules-Repo/io.github.h1ddenadm1n.keepscreenon/contents/$name" --input release/.body.json --jq '.commit.sha'
done
rm -f release/.body.json
```

如后续新增 `LICENSE`/`SUMMARY`，把文件名加入上面的循环即可。

### 4.7 创建 Release

把 APK 重命名后再上传：

```bash
mkdir -p release
cp app/build/outputs/apk/release/app-release.apk release/Keep-Screen-On-X.Y.Z.apk
```

准备更新日志（参考本仓库的 `release/v1.0.0.md` 结构），然后发布：

```bash
gh release create {versionCode}-{versionName} release/Keep-Screen-On-X.Y.Z.apk \
  --repo Xposed-Modules-Repo/io.github.h1ddenadm1n.keepscreenon \
  --title "X.Y.Z" \
  --notes-file release/vX.Y.Z.md \
  --latest
```

例如首个版本：

```bash
gh release create 1-1.0.0 release/Keep-Screen-On-1.0.0.apk \
  --repo Xposed-Modules-Repo/io.github.h1ddenadm1n.keepscreenon \
  --title "1.0.0" --notes-file release/v1.0.0.md --latest
```

也可以在网页手动创建：tag 填 `{versionCode}-{versionName}`，标题填版本名，正文填更新日志，附加 APK。

规则：

- **每次更新都必须新建 Release 并附上新 APK**；
- 只替换已有 Release 的 asset 不会触发机器人重新索引，版本不会更新；
- `versionCode` 未递增的 APK 即使发布，客户端也不会提示升级。

### 4.8 收录与验证

- 模块仓库更新后约 **3 个工作日**出现在 [modules.lsposed.org](https://modules.lsposed.org)；
- 验证 Release 内容：

```bash
gh api repos/Xposed-Modules-Repo/io.github.h1ddenadm1n.keepscreenon/releases \
  --jq '.[] | {tag_name,name,assets:[.assets[].name]}'
```

- 超过 3 个工作日未生效，到 submission 仓库开 issue 反馈，不要重复提交新模块。

## 5. 升级对用户的影响

| 场景 | 行为 |
| --- | --- |
| 同 applicationId + 同签名 | 可覆盖安装；LSPosed 启用状态、作用域、模块内配置保留 |
| APK 更新后 | 需要重启手机，system_server / System UI Hook 才会加载新代码 |
| 更换签名或 applicationId | 视为新模块，用户必须卸载重装并重新授权，尽量永不发生 |

## 6. 常见问题

| 现象 | 原因 / 处理 |
| --- | --- |
| 常亮不生效 | 未启用模块、未勾选「系统框架」作用域，或安装/改作用域后未重启 |
| 锁屏仍会弹出 | 未勾选「System UI」作用域，或未切到「极限实验」、未开启「忽略锁屏信号」 |
| 电源键仍能熄屏 | 需「极限实验」+「忽略物理按键」，且仅在屏幕点亮时吞键；黑屏时放行为逃生通道 |
| 亮度滑条不生效 | 「系统框架」作用域未生效，或模块未启用；个别 OEM 自适应策略会反复覆盖，模块会持续矫正 |
| 关闭模块后亮度没还原 | 确认已等待约 1.5 秒；状态文件 `/data/system/kso_brightness_original` 需 system_server 运行才能还原 |
| APK 体积偏大 | 正常，service 依赖与未开启 R8 所致；API 运行时由框架提供 |
| Release 发了但版本没变 | 未递增 `versionCode`，或只替换了旧 asset |
| 收录页 404 | 需要 Description 非空 + 含 APK 的 Release，且等待约 3 个工作日 |

## 7. 交接清单

- [ ] GitHub 账号能访问模块仓库（maintain 权限）；首次需在 submission 申请，权限不足时联系 Xposed-Modules-Repo 管理员
- [ ] 拿到发布签名密钥和 `keystore.properties` 密码，并确认可成功构建签名 Release
- [ ] 拿到 JDK 17、Android SDK 37（build-tools 36）构建环境说明
- [ ] 确认模块仓库 Description 非空、README / SUMMARY 与源码一致
- [ ] 按第 4.2～4.4 节完整走一次构建 + 真机验证
- [ ] 按第 4.7 节发布一个测试版本（或用下一正式版本）确认 Release 流程可用

## 8. 每次发版检查清单

- [ ] `versionCode` 已递增，`versionName` 已更新
- [ ] `applicationId`、签名密钥、`META-INF/xposed/*` 未变
- [ ] `assembleRelease` + `lintRelease` 通过
- [ ] APK 自检：包名、版本、Xposed 元数据、签名证书
- [ ] 真机验证通过，日志正常
- [ ] 源码已提交并推送
- [ ] 模块仓库 README / SUMMARY 已同步（如有改动）
- [ ] Release 已创建：tag 为 `{versionCode}-{versionName}`，附带签名 APK
- [ ] 3 个工作日后确认模块页版本已更新
