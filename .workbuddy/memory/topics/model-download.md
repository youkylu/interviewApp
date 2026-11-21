# 端侧模型下载：断点续传 / 自动重试 / 前台保活

涉及文件：
- `core/data/src/commonMain/.../chat/ModelDownloader.kt`（`HttpModelDownloader`，全部逻辑）
- `core/data/src/commonMain/.../chat/DownloadForeground.kt`（`expect class`，三端各自的保活）
- `core/data/src/androidMain/.../chat/DownloadForeground.android.kt`（拉起/停止服务 + 引用计数 + 状态）
- `core/data/src/androidMain/.../chat/ModelDownloadService.kt`（前台服务 + 进度通知）
- `core/data/src/androidMain/AndroidManifest.xml`（权限 + service 声明）
- `androidApp/.../MainActivity.kt`（`POST_NOTIFICATIONS` 运行时申请）

上层调用链：`ChatViewModel.downloadModel()` → `ModelDownloader.download(url, path)`（Flow）→ 流式进度。
TTS / STT 兜底路径（`TtsPlayer.android` / `VoiceInput.android` 的 `ensureModelFiles`）也直接
`HttpModelDownloader()` 下载语音模型 tar.bz2 —— **同一个下载器**，所以保活/续传对它们同样生效。

## 一、三条能力各自解决什么（别混）

| 能力 | 解决的问题 | 解决不了的 |
|---|---|---|
| 断点续传 | 中断后不必从 0 重下 | 不会让中断不发生 |
| 自动重试 | 单轮读超时/断流不必用户手动重来 | 彻底不通的链路 |
| 前台服务保活 | 熄屏/后台时进程不被冻结，下载能继续 | 用户强杀、进程被杀 |

**典型误判**：看到 `Socket timeout has expired [url=us.gcp.cdn.hf.co/...]` 就以为「熄屏导致」⇒ 上
「保持屏幕常亮」方案。实际上那是**传输中途连续 30s 没数据**，屏幕亮着照样发生；真正需要的是重试。
反过来，「熄屏后就停」才是保活该管的。判据：报错时**屏幕是否亮着**用户最清楚，别靠猜。

## 二、断点续传（续传契约）

- `.part` 临时文件 + `.part.meta`（三行：`url\n etag\n total`）；完成后 `atomicMove` 成正式文件。
- 失败 / 取消 **保留** `.part`（旧实现 `fs.delete(tmp)` 是双重不做：注释写着不做续传，catch 里还删）。
- 续传请求 `Range: bytes=N-` + `If-Range: <etag>`：
  - 回 **206** ⇒ 追加写（`fs.sink(tmp, append = true)`）；
  - 回 **200** ⇒ 服务器忽略 Range 或 ETag 变了 ⇒ **截断重写**（`append = false`），否则拼出新旧混血文件；
  - 回 **416** ⇒ Range 越界（本地 meta 丢了但文件其实完整）⇒ 清掉 `.part`/`.meta` 重来**一次**
    （`rangeReset` 标志防「清了又 416」死循环）。
- `.part.meta` 里的 URL 与当前 URL 不同 ⇒ **弃用半截文件**：设置页允许改下载地址，两个不同文件的
  字节拼起来可能是「大小恰好对得上、内容全错」的模型，加载时才炸。
- 续传点一律取 **`fs.metadataOrNull(tmp)?.size`（磁盘真实字节）**，不用内存计数器：
  读超时是异步炸的，最后一块可能只在缓冲区未落盘，按计数会越界。
- `resumeFrom == knownTotal` ⇒ 上次写满但没来得及改名 ⇒ 直接 `finish`，否则永远发
  `Range: bytes=<size>-` 被 416 卡死。

## 三、自动重试（判据是「有没有进展」，不是「失败几次」）

`download()` 外层 `while (true)`；每轮失败后：

```
onDisk > resumeFrom  ⇒ 这一轮多下了字节 ⇒ failures = 0（续传有效，链路只是慢）
否则                  ⇒ failures++
failures > MAX_RETRIES(4) ⇒ 抛错
```

- 好处：慢而不稳的链路（HF 境外 CDN 典型）能一直续；彻底断网几轮原地踏步后快速失败，
  不会留一个假装在下的进度条。最坏 ~2.5 分钟（4×30s 超时 + 退避 29s）。
- 退避 `1000 shl n`，n ∈ 1..4，封顶 15s。
- `isRetryable`：`ResponseException` 4xx ⇒ **不重试**（路径错/无权限，重试没意义）；5xx ⇒ 重试；
  其余（`SocketTimeoutException`/连接重置/DNS 抖动/`IncompleteTransfer`）⇒ 重试。
- `IncompleteTransfer`（连接被静默掐断、`transferred != expectedTotal`）原来会**删文件重下**，
  现在改为可续传重试 —— 删了等于把续传能力白扔。
- `out.close()` 必须 `runCatching`：超时中断时 close 自身也会炸，不能盖掉真正的错误；但它要把
  缓冲区那几 KB 刷下去，否则下一轮续传点会偏小（偏小无害，偏大才越界）。

### 关键取证：`Range` 能穿过 302
`huggingface.co/.../resolve/...` 会 302 到 `us.gcp.cdn.hf.co/xet-bridge-us/...?Expires=...`。
Ktor 的 `HttpRedirect.kt:77-78` 用 `takeFromWithExecutionContext(requestBuilder)` **整体复制请求头**
（只在跨 host 时移除 `Authorization`）⇒ `Range`/`If-Range` 跟着跳过去，**续传在 HF 上真实生效**。
报错信息里出现的是**跳转后的 CDN 地址**，这本身就是「已成功跟随 302」的证据。

## 四、前台保活（Android）

- `DownloadForeground`（`expect class`）只暴露 `start(total)` / `update(done,total)` / `stop()`；
  - android：`startForegroundService` 拉起 `ModelDownloadService`；
  - jvm：空实现（桌面不会冻结网络读，也没有前台服务概念）；
  - iOS：空实现（只允许 ~30s 的 `beginBackgroundTask`，撑不住几百 MB；要做得上 Background URLSession）。
- 接线方式：`flow{...}.onStart{ start(-1) }.onCompletion{ stop() }.flowOn(io)`。
  **不要**改成 flow 体内 try/finally —— `onCompletion` 对「取消」这条出口语义更准，也不会被
  `return@flow` 绕过。三种出口（成功/失败/取消）都会停服务。
- **引用计数**（`KeepAlive`）：`ModelDownloadService` 是系统单例，而下载器可多实例
  （聊天模型 + TTS/STT 语音模型）⇒ 没有计数就会「第一个结束 ⇒ 停服务 ⇒ 第二个失去保护且通知被撤」。
  0→1 才真起服务，1→0 才真停。
- **停止时不要 `state = null`**：收集器会先画一帧「0 / 总量未知」的骨架通知，紧接着才被
  `stopForeground` 撤掉 —— 用户看到通知闪一下归零。服务销毁时通知本来就会消失。
- 服务**不搬运数据**，下载仍在调用方协程：断点续传/重试/节流全都不用跨进程重做。
- 通知进度：`DownloadForegroundState`（进程内 `StateFlow`）→ 服务 `collect` → `notify`。
  用 StateFlow 不用 Intent extra（每秒一次，走 Binder 太贵）。下载侧按 **1s** 收敛
  （`NOTIFY_INTERVAL_MS`），265MB 若按 1MB 步长会刷 265 次。
- `startForeground` 必须在 `onCreate` 里**立刻**调：`startForegroundService` 拉起后 5s 不调会抛
  `ForegroundServiceDidNotStartInTimeException`。所以先用「总量未知」的骨架进前台，再靠收集器刷新。
- 三参 `startForeground(id, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)` 是 API 29+，
  需 `Build.VERSION` 分支；清单里的 `foregroundServiceType="dataSync"` 必须与之一致，否则 API 34+ 崩。
- API 35 对 `dataSync` 有每日 6 小时上限，到点回调 `Service.onTimeout(startId)` ⇒ 主动 `stopSelf()`
  （下载协程仍在跑，只是失去保护），别让系统按「超时未停」处理。
- 保活失败（后台启动受限 / 组件未声明 / 厂商拦截）一律 `runCatching` 降级为「不保活」，
  **绝不让保活失败升级成下载失败**。

### 清单与权限放在哪（可复用结论）
`core/data/src/androidMain/AndroidManifest.xml` 会被 **AGP KMP 库插件合并进 App**（实测：
`androidApp/build/intermediates/merged_manifests/debug/.../AndroidManifest.xml` 里能看到
`ModelDownloadService` 与三条权限）。所以 KMP 库模块可以自带清单，服务/权限不必写进宿主 App。

需要三条：
- `FOREGROUND_SERVICE`
- `FOREGROUND_SERVICE_DATA_SYNC`（API 34+ 必须与 `foregroundServiceType` 配套）
- `POST_NOTIFICATIONS`（API 33+ 运行时；**未授权服务照跑、下载不受影响**，只是通知不显示）

`POST_NOTIFICATIONS` 在 `MainActivity.onCreate` 申请：真实下载入口在 commonMain 的 data 层，
那里拿不到 Activity，而按 Android 规矩申请权限本就该由 Activity 发起。拒绝不阻塞任何功能。

通知文案目前**硬编码中文**：`AppStrings` 在 `core:ui`，data 层不能反向依赖。要 i18n 得把文案
从 UI 层传进 `DownloadForeground.start()`。

## 五、仍未做 / 边界
- 进程被用户强杀（或厂商清理）⇒ 下载停止，下次启动靠断点续传继续。要扛住这点得上 WorkManager
  （数据层下沉成 Worker + `setForeground`），代价是整套进度/取消契约重做。
- iOS 后台下载、桌面「关窗口继续下」都没做。
- `POST_NOTIFICATIONS` 在冷启动时申请，可能显得突兀；更精细的做法是「点下载时再问」，
  但那需要把 Activity 能力透传到 UI 层（feature/chat 目前拿不到 `androidx.activity.compose`）。
