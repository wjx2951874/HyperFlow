# HyperFlow 1.2.0-beta1 交接文档

> 写给下一个接手这个项目的 AI / 人。本文只写**当前真实状态**与**下一步该动哪里**，不写客套话。
> 上一版交接停在 beta60，中间的 1.1.0 正式版（versionCode 201）已发布闭环，本文从 1.2.0 起算。

---

## 1. 仓库与构建

| 项 | 值 |
| --- | --- |
| 仓库 | `https://github.com/wjx2951874/HyperFlow`（公开） |
| 当前开发分支 | **`beta`**（`main` 是旧线，不要再往 main 直接推） |
| 本地路径 | 仓库根 `…/hyperflow-miuix`，**Android 工程在下一层** `…/hyperflow-miuix/hyperflow-miuix` |
| 版本事实源（两处必须同改） | `app/build.gradle.kts`（versionCode/versionName）、`ksu-module/module.prop`（version/versionCode/updateJson） |
| 当前版本 | **1.2.0-beta1 / versionCode 202** |

**编译命令（禁 `assembleRelease`，会 OOM，出包一律走 CI）：**

```bash
cd hyperflow-miuix
export JAVA_HOME=/home/user/tools/jdk-21.0.12.1+1
export ANDROID_HOME=/home/user/Android/Sdk
/home/user/tools/gradle-9.7.1/bin/gradle \
  :app:compileReleaseKotlin :app:compileReleaseJavaWithJavac \
  --no-daemon --console=plain
```

本地只做编译验证，出包用 GitHub Actions：`POST /repos/wjx2951874/HyperFlow/actions/workflows/build.yml/dispatches -d '{"ref":"beta"}'`，产物 artifact 名 `HyperFlow-flashable`。

---

## 2. 本期（1.2.0）要做的五项，逐项状态

| # | 需求 | 状态 |
| --- | --- | --- |
| 1 | 接入 Demu 激活（关注可用 + 实时上传） | ✅ 代码完成，编译通过 |
| 2 | 接入国内 COS 的在线更新 | ✅ 代码完成，**COS 端对象尚未上传**（见 §4） |
| 3 | 优化界面显示 | ⬜ **未动**，等用户给具体点位 |
| 4 | 优化短信页面 | ⬜ **未动**，等用户给具体点位 |
| 5 | 完善使用协议 | ✅ 重写为 v1.0 全 10 章 |

追加的两条要求：

- **引导页推翻重做**为「Demu 互联那种全屏大卡片」→ ✅ 已重写为整屏四步。
- **协议全新升级**（因为开始联网上传设备数据）→ ✅ 已重写，并删除旧「App 不联网不上传」的错误表述。

---

## 3. 交付物清单（改了什么、在哪）

### 3.1 激活与上报（新增）

- `app/src/main/kotlin/com/hyperflowplus/demu/DemuActivation.kt`
  唯一实现。常量：`SITE = https://demu.handemu.com`、`PREFS = "hyperflow_demu"`、
  `AGREEMENT_VERSION = "1.0"`、`TEST_ACCOUNT = "sun2951874"`（校验时跳过粉丝门禁）。
  - 关注校验：`GET {SITE}/api/verify?name=|uid=&fresh=&dev=&aid=`，纯数字≥5 位按 UID 查，否则按昵称。
    返回 `{known, found, count, match:{uid,name}, key, account:{uid,name,source}}`。
  - 使用事件：`POST {SITE}/api/collect`，body 为 JSON。
  - 关键行为：断网校验失败时 `markPending` 先放行，下次启动 `recheck()` 复核；
    启动时 `reportDaily()` 上报一次日活。
- 与 **Demu 提权项目共用同一后端部署**（`/api/verify` 是无状态纯查询，官方集成文档明确说多项目共用一个部署是推荐用法），所以不用另建服务。

### 3.2 协议（新增）

- `app/src/main/kotlin/com/hyperflowplus/demu/AgreementDoc.kt`：`HyperFlowAgreement`（VERSION 1.0 / DATE 2026-12-31）+ 10 章全文 + 3 条 highlights。
- `app/src/main/kotlin/com/hyperflowplus/ui/AgreementScreen.kt`：协议全文页。
- 协议正文严格按 `DemuActivation.snapshot()` 实际会上报的字段来写，**改了上报字段就必须同步改协议第 4、5 章**。

### 3.3 引导页（整文件重写）

- `app/src/main/kotlin/com/hyperflowplus/ui/OnboardingScreen.kt`
  从「底部半屏弹窗（0.62 屏高）」改为 **整屏四步**：0 欢迎 → 1 协议 → 2 激活 → 3 完成。
  签名未变，仍是 `OnboardingScreen(state: HFState)`。
  旧的 `OB_LEGAL` / `OB_PRIVACY` 常量随文本迁移已删除。

### 3.4 设置页

- `SettingsScreen.kt`：删掉旧「隐私说明」弹窗（含虚假陈述），改为：
  - `ArrowPreference("用户协议与隐私政策", summary="v1.0 · 查看完整条款与数据说明")` → 跳协议页
  - `ArrowPreference("激活状态", summary="已激活：<昵称>"/"未激活")` → 弹确认框，可本地取消激活
  - `MainHolder` 新增 `onOpenAgreement`。

### 3.5 导航

- `navigation/Routes.kt`：新增 `Route.Agreement`
- `navigation/AppNavigation.kt`：`entry<Route.Agreement>(swipeDismiss = swipeBackDirection)`
- `MainActivity.kt`：挂 `MainHolder.onOpenAgreement`，并在启动时 `reportDaily()` + `recheck()`

### 3.6 更新通道

- `app/src/main/java/com/hyperflowplus/Config.java`：新增 `COS_BASE`，`updateJsonUrls()` 与 `updateJsonUrlsBeta()` 的首位都改成 COS，GitHub raw + 三个 ghproxy 镜像保留兜底。
- `ksu-module/module.prop`：`updateJson` 指向 COS。

---

## 4. COS 分发（**这一步还没做**）

- 桶：`demuconn-dist-1321312347`（ap-shanghai，公开读，DemuConnect 分发共用）
- 前缀：`https://demuconn-dist-1321312347.cos.ap-shanghai.myqcloud.com/hyperflow`
- 需要上传的对象：
  - `hyperflow/update.json`（正式通道）
  - `hyperflow/update-beta.json`（beta 通道，当前 1.2.0-beta1 走这个）
  - `hyperflow/HyperFlow-1.2.0-beta1-flashable.zip`
- 参照同桶里 DemuConnect 的 `desktop/latest.json` 结构：
  `{version, build, notes, url, size, sha256}`
- 传完后必须实测 `curl -I` 公开可读，再发版。

---

## 5. 已知坑（本期踩过的，别重踩）

1. **Kotlin 字符串里的中文引号**：协议正文用手写脚本批量生成时容易混进 ASCII `"` 把字符串截断，报错形如
   `Unresolved reference '本模块' on receiver of type 'String'` + `Literals must be surrounded by whitespace`。
   正文里的引号必须是全角 `“ ”`（U+201C/201D）。批量替换时也会误伤 `"标题" to "正文"` 这种 Pair 写法，改完要复核。
2. **`URL(url).openConnection()`**：`url` 已经是 `URL` 时再包一次会报 `actual type is 'URL', but 'String!' was expected`。
3. **`TimeZone` 要显式 import**（`java.util.TimeZone`），本项目没开全量自动导入。
4. 不要本地 `assembleRelease`，内存不够，一律 CI 出包。
5. **不要把 GitHub PAT 写进任何仓库文件**（历史上有一次被 Push Protection 拒推）。

---

## 6. 下一步（按优先级）

1. 等用户给出第 3 项（界面显示）、第 4 项（短信页面）的**具体优化点位**，再动代码；不要凭空改 UI。
2. CI 出包 → 下载 artifact → 上传 COS 三个对象 → 实测更新链路。
3. 确认「跳过激活」是否保留（当前实现允许"稍后再说"，且不解锁/不限制任何功能）。
4. 复核协议第 7.1 条「设置 → 关于 → 取消激活」与设置页实际层级文案是否完全一致。

---

## 7. 用户硬性偏好（务必遵守）

- **零自绘 UI**，设置项统一用 Miuix 原生组件。
- 每完成一步先用文字说明「为什么这么做、结果如何」，不要沉默连调工具。
- 不要反复轮询 CI 当进度汇报。
- **每次代码/服务器改动都必须 commit 并 push 到 GitHub**。
- 发布口径：本次明确是 **1.2.0-beta1，不是正式版**。
