# 小鱼 Xiaoyu

> 只聊天，就够了。

小鱼（Xiaoyu）是一个只保留聊天功能的 Android 应用：不登录 QQ、不读取 QQ 密码，用**邮箱账号**在本机登录，通过 **SnowLuma 的 OneBot v11 正向 WebSocket** 收发 QQ 文本、图片和普通文件；聊天记录默认只保存在本机，也可以**自动加密备份到你自己的 Nextcloud 云盘**。

它刻意不做动态、钱包、游戏、小程序、推荐流、直播和广告，只把“找一个人 / 一个群，安静地说句话、传张图、发个文件”这件事做好。

> 版本说明：1.0.0 原名“简聊 / JianLiao”；1.1.0 全量更名为“小鱼 / Xiaoyu”（桌面文件夹 `Xiaoyu`、包名 `com.xiaoyu.app`、数据库 `xiaoyu.db`），并新增 Nextcloud 自动加密备份；1.2.0 新增图片与普通文件（文档、压缩包等）的发送与接收，数据库升级到 v2（提供 1→2 迁移，旧版小鱼可直接覆盖安装，聊天记录保留）。由于 1.0.0“简聊”包名不同，仍无法直接覆盖升级，请先卸载旧版再安装小鱼。

| 登录 | 会话 | 聊天 |
| --- | --- | --- |
| ![登录](docs/screenshots/login.png) | ![会话](docs/screenshots/conversations.png) | ![聊天](docs/screenshots/chat.png) |

| SnowLuma 连接 | 发起聊天 | 我 |
| --- | --- | --- |
| ![连接](docs/screenshots/connection.png) | ![发起聊天](docs/screenshots/new-chat.png) | ![我](docs/screenshots/profile.png) |

| 图片与文件消息（1.2.0） |
| --- |
| ![图片与文件](docs/screenshots/media.png) |

| Nextcloud 备份 | 自动加密备份成功 | 从云端恢复确认 |
| --- | --- | --- |
| ![Nextcloud 备份](docs/screenshots/nextcloud.png) | ![备份成功](docs/screenshots/nextcloud-backup.png) | ![恢复确认](docs/screenshots/nextcloud-restore.png) |

> 预览图中的 Nextcloud 成功状态来自自动化测试，地址为本地假服务端；图片与文件消息截图同样来自自动化测试（图片为测试用纯色 PNG，文件打开时因测试环境没有可处理该类型的应用而出现底部提示，真机会交给系统应用打开）。实际使用时请填写你自己的 Nextcloud 地址与 SnowLuma 地址。

---

## 1. 交付物与快速开始

### 交付清单

| 内容 | 位置 |
| --- | --- |
| 开发文件夹（全部源码与本文档） | `D:\Users\langu\Desktop\Xiaoyu` |
| 可直接安装的 APK | `dist\Xiaoyu-1.2.0-debug.apk`（旧版 `dist\Xiaoyu-1.1.0-debug.apk` 仍保留） |
| 中文说明文档 | `README.md`（本文件） |
| 界面预览图 | `docs\screenshots\` |
| 源码 | `app/`、`core/`、`feature/` 共 11 个 Gradle 模块 |

### APK 信息

| 项目 | 值 |
| --- | --- |
| 应用名 | 小鱼 |
| 包名 | `com.xiaoyu.app` |
| 版本 | `1.2.0`（versionCode 3） |
| minSdk / targetSdk / compileSdk | 26 / 34 / 34（Android 8.0 及以上） |
| 大小 | 18,787,953 字节（约 17.9 MB） |
| SHA-256 | `A1D283BF24A79F8550CF3D22FDE533201B63E1AD986D19FFA498C04ACEB54E82` |
| 签名 | Android Debug 证书（CN=Android Debug，证书 SHA-256 `b6c697aada8d25035bce93f7362c8aa6ef8407a700af65ca898e30536eba85b9`） |
| 权限 | 仅 `INTERNET`（另有 AndroidX 自动生成的内部权限 `DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`）；选图 / 选文件使用系统选择器，不需要存储权限 |
| 文件共享 | 内置 `androidx.core.content.FileProvider`（authority `com.xiaoyu.app.files`），仅用于把 App 私有目录里的图片/文件临时授权给系统应用打开 |

> 这是 **debug 签名** 的体验包，可直接安装到手机测试；正式分发请按第 9.3 节配置自己的 release 签名。

### 四步开始聊天

1. **安装 APK**：把 `dist\Xiaoyu-1.2.0-debug.apk` 传到手机安装，或执行 `adb install -r dist\Xiaoyu-1.2.0-debug.apk`。
2. **注册本机邮箱账号**：首次打开点“注册”，填一个邮箱和 6–64 位密码，创建账号并自动登录。
3. **连接 SnowLuma**：在电脑上按第 5 节配置好 SnowLuma 的正向 WebSocket 服务端，然后在“消息”页点“去连接”，填 `ws://电脑局域网IP:3001/`，保存并连接。连接成功后点右上角 `+` 选择好友或群，开始聊天；聊天输入框左侧的 `+` 可以发送图片和文件（文档、压缩包等）。
4. **（可选）开启 Nextcloud 备份**：进入“我 → Nextcloud 备份”，按第 6 节填写 Nextcloud 地址、用户名、应用密码和备份密码；保存后聊天记录会自动加密上传到你的 Nextcloud 云盘。

---

## 2. 产品观：张小龙视角的取舍

张小龙谈产品时常被引用的是几个朴素的词：**克制、简单、自然、尊重用户**。小鱼把这几条当作功能取舍的标准，而不是口号。

| 原则 | 小鱼的做法 | 刻意不做 |
| --- | --- | --- |
| **克制** | 只有聊天：消息、会话、文本/图片/普通文件收发、未读。一个版本只把“好好聊天”这一件事做顺；云备份也只做“加密备份 / 恢复”，不做多端实时同步。 | 不做动态、钱包、游戏、小程序、推荐流、直播、会员等级、广告、皮肤商城、花哨启动页。 |
| **简单** | 登录后只有“消息 / 我”两个 Tab；发起聊天是一个底部弹层，搜索、点选、进入对话；Nextcloud 备份只有一个配置页。 | 不做复杂侧边栏、消息分组规则、几十项开关。 |
| **自然** | 微信式青绿配色、左右气泡、自己绿色对方白色；不显示每条消息的发送时间，只有间隔超过 5 分钟才插入时间分隔；会话按最新消息排序；时间显示为“刚刚 / 22:50 / 昨天 / 12月25日”。 | 不堆叠已读回执、在线状态、输入中动画等制造焦虑的“小功能”。 |
| **尊重用户** | 账号、聊天记录、配置默认只保存在本机；没有埋点、广告、推荐和后台上传；只有你主动配置并开启 Nextcloud 后，才会把**加密后的备份**上传到**你自己的云盘**；访问令牌、Nextcloud 应用密码与备份密码用 Android Keystore 加密；退出登录保留本机记录；发送先乐观显示，失败可点按重试；断线自动重连。 | 不索取通讯录、位置、设备识别码；不要求 QQ 密码；不把数据同步到任何第三方服务器。 |

### 为什么是“邮箱登录 + SnowLuma + 可选 Nextcloud”

- **不登录 QQ**：小鱼不接触 QQ 账号、密码、验证码，也不模拟 QQ 客户端登录。QQ 登录只发生在用户自己的电脑端 SnowLuma 上。
- **邮箱只是本机身份**：没有远端账号服务器，邮箱用来做本机身份、密码校验和数据隔离键；不验证邮箱归属、不发验证码。
- **SnowLuma 是消息通道**：SnowLuma 把 QQ 消息转成 OneBot v11 协议，小鱼只做“安静的聊天前端”。
- **Nextcloud 是你自己的保险箱**：云端备份完全可选，只发往你自己填写的 Nextcloud 地址；云盘里保存的是用备份密码加密的密文，小鱼团队（如果存在的话）看不到你的聊天内容，也不需要任何中心服务器。

> 说明：这里的“张小龙视角”是作者对公开产品理念的类比与设计参考，不代表腾讯或微信官方观点。

---

## 3. 聊天记录存在哪里？

| 状态 | 位置 | 说明 |
| --- | --- | --- |
| 默认 | **只保存在手机本机** | Room 数据库 `xiaoyu.db` 保存账号、会话、消息元数据和联系人；聊天图片/文件的副本保存在 App 私有目录 `filesDir/media/<账号哈希>/`。不经过任何服务器，卸载或清除应用数据即消失。 |
| 可选 | **你的 Nextcloud 云盘** | 在“我 → Nextcloud 备份”配置并开启后，当前邮箱账号的会话、消息（含图片/文件元数据）、联系人会先加密再通过 WebDAV 上传到你的 Nextcloud（默认 `Xiaoyu/xiaoyu-<账号哈希>.xybak`）。 |

- 云端保存的是**整个当前账号的加密快照**，不是实时多端同步；Nextcloud 里只有密文，必须用你设置的“备份密码”才能解密恢复。
- 图片/文件二进制**不包含在 Nextcloud 备份里**，备份只保存元数据（类型、文件名、大小、MIME、远端下载地址 / `file_id` 等）。换手机恢复后，接收到的图片/文件会在打开或进入聊天时重新从远端下载；自己发出的文件若已没有可用远端地址，恢复后只能看到文件卡片，原文件不在新手机上。
- 备份**不包含**：本机登录密码哈希、SnowLuma 访问令牌、Nextcloud 应用密码；也不包含其他邮箱账号的数据。
- 详细配置步骤见第 6 节。

---

## 4. 功能范围

### 已实现

**账号与登录**
- 本机邮箱注册、登录、退出登录；重启 App 自动恢复上次会话。
- 邮箱规范化（去空格 + 转小写）、格式校验；密码 6–64 位且不能全为空格。
- 同一台设备可注册多个邮箱账号，数据按邮箱隔离；同时只保持一个在线会话。
- 密码使用 PBKDF2-HMAC-SHA256（120,000 次迭代、16 字节随机盐）保存哈希，不保存明文密码；校验使用常量时间比较。

**SnowLuma 连接**
- 支持 `ws://` 与 `wss://`；可省略协议头（自动补 `ws://`），支持 `http(s)://` 自动转 `ws(s)://`；校验主机、IPv6、端口 1–65535。
- 可选访问令牌：按 SnowLuma SDK 约定放在 `access_token` 查询参数，并附带 `Authorization: Bearer` 请求头；落盘前经 Android Keystore AES-256-GCM 加密。
- 连接状态：未配置、连接中、已连接、重连中、已断开；界面用中文说明当前状态与同步进度。
- 断线自动重连：1s → 2s → 4s → 8s → 15s → 30s 退避；手动断开后可点“重新连接”恢复。
- 错误提示中文化：401/403 鉴权失败、超时、协议错误、API 错误码、网络不可达等。
- 连接成功后自动同步好友、群资料，并补拉最近 20 个会话各 20 条历史消息。

**聊天**
- 实时私聊、群聊文本消息；群聊显示发送者昵称。
- 发送采用乐观更新：先本地落库并显示“发送中”，成功变为已发送，失败显示感叹号可点按重试；用 `remoteId` 去重处理服务端回显竞态。
- 进入聊天页拉取最近 30 条；向上可点“加载更早消息”翻页（以最旧远端消息 ID 为锚点、`reverse_order=true`）；最近一页不足 30 条时不显示翻页按钮。
- 会话列表显示最新消息、时间、未读数；底部“消息”Tab 显示总未读角标（超过 99 显示 `99+`）。
- 正在阅读的会话不计未读；进入会话清零未读；离开聊天页（返回或去连接页）后到达的消息会重新计入未读，再次进入时清零。
- 发起聊天：右上角 `+` 打开底部弹层，可搜索好友 / 群聊 / QQ 号；无消息时也可从空状态点“发起聊天”。
- 消息长按可选择文本；输入上限 2000 字；每条消息按 5 分钟间隔插入时间分隔。
- 兼容 SnowLuma 推荐的 `array` 消息格式，也兼容字符串 CQ 码；同时处理 `message` 与 `message_sent` 事件；`@` 会渲染为 `@昵称` 或 `@全体成员`，表情、语音、视频、卡片、合并转发等暂不支持的消息段仍会显示 `[表情]`、`[语音]`、`[视频]` 等可读占位。

**图片与普通文件（1.2.0 新增）**
- **发送图片**：点输入框左侧 `+` → “图片”，调用系统 Photo Picker 从相册选图（无需存储权限）；导入 App 私有目录后通过 SnowLuma 的 `upload_file_stream` 分块上传，再以 OneBot `image` 消息段发送到私聊/群聊。
- **发送文件**：点 `+` → “文件”，用系统文件选择器选择文档、压缩包等任意类型文件；同样分块上传后通过 `upload_private_file` / `upload_group_file` 发送。单个文件上限 **100 MB**（同时受 QQ / SnowLuma 自身限制）。
- **接收图片**：解析 `image` 消息段；进入聊天页后自动下载并内联显示，点击可全屏预览；加载失败显示占位，点按重试。
- **接收文件**：解析 `file` 消息段；显示文件名、大小和状态的卡片，点击下载到 App 私有目录后通过 `FileProvider` 交给系统应用打开（PDF、文档、压缩包等取决于手机已安装的应用）；下载失败可点按重试。
- **下载地址解析**：优先使用消息段里的 HTTP(S) `url`；没有时依次尝试 OneBot 动作 `get_image`（图片）、`get_group_file_url` / `get_private_file_url`（文件）、`get_file` 兜底。
- **发送状态与去重**：图片/文件与文本一样先乐观落库，成功标记已发送、失败可点感叹号重试；图片用 `message_id`、文件用 `file_id` 与服务端回显对齐，避免重复气泡。
- **本地存储与安全**：文件放在 `filesDir/media/<账号哈希>/`，文件名用 UUID + 扩展名生成，不把远端文件名拼进路径；导入/下载均为流式写入，不整文件读入内存；大小上限 100 MB。
- **测试环境说明**：真实收发依赖 SnowLuma 2.4+ 支持 `upload_file_stream` 与对应文件动作；若你的 SnowLuma 版本较旧，图片/文件发送会提示失败，文本聊天不受影响。

**Nextcloud 加密自动备份（1.1.0 新增）**
- 每个邮箱账号独立配置：服务器地址、用户名、应用密码、远程目录（默认 `Xiaoyu`）、备份密码（至少 8 位）、自动备份开关。
- **自动备份**：开启后监听当前账号的会话与联系人变化，防抖 3 秒后把整个账号的会话、消息、联系人导出并加密上传；App 启动时也会自动备份一次；失败按 15s → 30s → 60s → 120s → 300s 重试，鉴权失败则暂停自动重试并提示更新配置。
- **手动备份**：随时点“立即备份”。
- **从云端恢复**：下载、解密并校验备份归属当前登录邮箱后，覆盖恢复当前账号的会话、消息、联系人；恢复前有二次确认；恢复中“发送中”的消息会降级为“失败”以便重试。
- **加密**：备份密码经 PBKDF2-HMAC-SHA256（120,000 次、16 字节随机盐）派生 AES-256 密钥，再用 AES-GCM（12 字节随机 IV、128 位认证标签）加密；每次备份使用新的盐与 IV。外层 JSON 只含格式、版本、时间与加密参数，账号与聊天内容全在密文里；文件名使用账号哈希，不暴露邮箱。
- **WebDAV**：路径为 `<服务器>/remote.php/dav/files/<用户名>/<远程目录>/xiaoyu-<账号哈希>.xybak`；上传前逐级 `MKCOL` 自动创建目录，再 `PUT` 上传；恢复时 `GET` 下载；使用 HTTP Basic 鉴权（用户名 + 应用密码）。
- 应用密码与备份密码先经 Android Keystore 加密再落盘；界面默认隐藏，可点眼睛图标查看。
- “我”页与备份页实时显示状态：未配置、等待自动备份、正在加密备份、正在恢复、已备份、失败原因、最近备份 / 恢复时间、云端文件路径。

**界面与体验**
- Jetpack Compose + Material 3；微信式青绿配色与气泡；亮色 / 暗色主题跟随系统。
- 自适应启动图标（双气泡品牌标）；边缘到边缘布局，正确处理状态栏、导航栏与输入法安全区域。
- 退出登录二次确认，并明确告知“聊天记录保留在本机”。

### 非目标（1.2 不做）

- QQ 号 / 扫码登录，输入 QQ 密码，或任何形式的 QQ 账号托管。
- 动态、钱包、游戏、小程序、推荐流、直播、广告、会员、等级。
- 语音、视频、表情包发送；撤回、引用、回复、转发、@、拍一拍。
- 文件管理器能力：不内置 Office/PDF 阅读器、不自动解压压缩包、不把接收文件自动写入公共“下载”目录（由系统应用打开后自行另存）；不支持断点续传与后台下载。
- 好友管理、群管理、消息搜索、聊天记录导出文件、云同步、多端实时同步。
- Nextcloud 实时双向合并同步（当前是账号级加密快照的备份 / 覆盖恢复），以及图片/文件二进制备份。
- 离线推送、通知栏提醒、后台常驻前台服务。
- 端到端加密聊天、SQLCipher 数据库加密。
- 多账号同时在线。

---

## 5. SnowLuma 接入

SnowLuma 运行在电脑上，负责登录 QQ 并把消息转成 OneBot v11 协议；小鱼只作为 OneBot 客户端连接它，**不需要也不会索取 QQ 账号密码**。

### 5.1 在 SnowLuma 中配置正向 WebSocket

1. 在电脑上启动 SnowLuma，并确认 SnowLuma 里的 QQ 已登录在线。
2. 打开 SnowLuma 面板 → **OneBot 网络配置** → 新建 **正向 WebSocket 服务端**（`wsServers` 条目）。
3. 启用该条目，并按下表填写：

| 配置项 | 建议值 | 说明 |
| --- | --- | --- |
| 启用 | 开 | 不启用不会监听端口 |
| 主机 | `0.0.0.0` | 监听所有网卡，手机才能通过局域网访问 |
| 端口 | `3001`（或其它未占用端口） | 需与 App 中填写的端口一致 |
| 角色 | `Universal` | 同时支持事件推送与动作请求（收发消息都需要） |
| 消息格式 | `array` | 小鱼也兼容字符串 CQ 码，但推荐 `array` |
| accessToken | 可选 | 如果设置了，必须与 App 的“访问令牌”完全一致 |

> 注意：SnowLuma 管理面板的登录密码不是 `accessToken`，不要填错。若没有设置 `accessToken`，App 里“访问令牌”留空即可。
>
> 发送图片/文件需要 SnowLuma 支持 `upload_file_stream` 分块上传以及 `upload_private_file` / `upload_group_file`（本项目按 `@snowluma/sdk` 2.4.2 的协议实现）。接收文件时下载地址优先取消息段 `url`，否则调用 `get_image` / `get_group_file_url` / `get_private_file_url` / `get_file`；具体支持度取决于你的 SnowLuma 版本与 QQ 协议端。

### 5.2 在小鱼中连接

1. 让手机和电脑连在**同一个 Wi-Fi / 局域网**。
2. 查电脑的局域网 IPv4 地址（Windows 可在终端执行 `ipconfig`，例如 `192.168.1.10`）。
3. 确认电脑防火墙放行 TCP `3001`（或你使用的端口）。
4. 打开小鱼，在“消息”页点“去连接”，或进入“我 → SnowLuma 连接”。
5. 填写 WebSocket 地址，例如 `ws://192.168.1.10:3001/`（也可以只填 `192.168.1.10:3001`，App 会自动补 `ws://`）。
6. 如果 SnowLuma 设置了 `accessToken`，在“访问令牌”中原样填入；没设置则留空。
7. 点“保存并连接”。状态变为“已连接”并显示机器人昵称后，会自动同步好友、群和最近会话。
8. 回到“消息”页，点右上角 `+`，搜索并选择好友或群聊即可开始对话；聊天页输入框左侧的 `+` 用于发送图片和普通文件。

### 5.3 常见问题排查

| 现象 | 可能原因与处理 |
| --- | --- |
| “地址格式不正确” | 检查 IP、端口与空格；IPv6 需写成 `[地址]:端口`；端口需在 1–65535。 |
| “连接 SnowLuma 超时” / 无法连接 | 手机和电脑是否同一网段；SnowLuma 的 `wsServers` 是否启用；主机是否为 `0.0.0.0`；电脑防火墙是否放行端口；电脑是否休眠。 |
| “WebSocket 握手失败（HTTP 401/403，鉴权失败）” | `accessToken` 不一致，或把管理面板密码误当成访问令牌。 |
| 已连接但收不到历史消息 | SnowLuma 的 QQ 登录状态、历史接口支持情况、消息格式；实时消息通常不受影响。 |
| 收消息正常但发送失败 | 检查 SnowLuma 角色是否为 `Universal`；QQ 是否被风控 / 下线；看聊天页底部提示。 |
| 图片/文件发送失败 | 确认 SnowLuma 版本支持 `upload_file_stream`（2.4+）；文件是否超过 100 MB 或 QQ 限制；查看聊天页底部具体错误提示；文本消息是否正常可帮助判断是否为协议端限制。 |
| 收到图片显示“图片加载失败”或文件“点击下载”失败 | 图片/文件下载地址可能已过期或无法从手机直接访问；确认手机能访问对应 URL，或升级 SnowLuma 让其提供 `get_file` / `get_group_file_url` / `get_private_file_url` 解析；点按占位或文件卡片可重试。 |
| 文件下载成功但提示“没有可打开此文件的应用” | 手机没有安装能打开该类型的应用（例如 PDF 阅读器、解压软件）；安装对应应用后再点文件卡片即可。 |
| 电脑休眠或切网后断开 | App 会按退避自动重连；重连后会补拉最近 20 个会话各 20 条，不会拉取全部历史。 |
| 想跨公网使用 | 不要直接把明文 `ws://` 暴露到公网。优先用 WireGuard / Tailscale 等组网；或用反向代理提供带证书的 `wss://`，App 支持填写 `wss://域名/路径`。 |

---

## 6. Nextcloud 自动加密备份：怎么做

小鱼通过 **Nextcloud 的文件 WebDAV** 上传备份，不需要在 Nextcloud 里安装额外插件（WebDAV 是 Nextcloud 默认自带的能力）。

### 6.1 第一步：在 Nextcloud 生成应用密码

1. 用浏览器登录你的 Nextcloud 网页端。
2. 点右上角头像 → **个人设置** → **安全** → **应用密码**（部分版本在“安全 → 设备与应用密码”）。
3. 输入一个名称（例如 `Xiaoyu`），点生成，复制生成的随机密码。
4. 这个密码通常只显示一次；**不要使用你的 Nextcloud 网页登录密码**，开启了两步验证时也必须使用应用密码。

> 如果你部署的是自建 Nextcloud：确认站点地址可从手机访问，`/remote.php/dav/` 没有被反向代理拦截，`MKCOL` / `PUT` / `GET` 方法没有被禁用，上传大小限制大于你的备份文件（个人聊天记录一般远小于默认限制）。建议使用受信任的 HTTPS 证书；自签名证书可能被 Android 拒绝。

### 6.2 第二步：在小鱼里配置

打开小鱼 → 底部“我” → **Nextcloud 备份**，填写：

| 字段 | 填什么 | 示例 |
| --- | --- | --- |
| 服务器地址 | Nextcloud 根地址；安装在子目录时带上路径 | `https://cloud.example.com` 或 `https://example.com/nextcloud` |
| Nextcloud 用户名 | Nextcloud 登录名（不是邮箱显示名） | `alice` |
| 应用密码 | 6.1 生成的应用密码 | 随机字符串 |
| 远程目录 | 备份保存的目录，App 会自动创建 | `Xiaoyu`（默认） |
| 备份密码 | **独立**的加密密码，至少 8 位，请务必自己记住 | 只有你知道 |
| 自动备份 | 推荐开启 | 开 |

点“保存配置”：

- 顶部状态卡会先显示“已开启自动备份”，随后约 3 秒后变成“正在加密备份…”，成功显示“已加密备份到 Nextcloud”、最近备份时间与云端文件路径（如 `Xiaoyu/xiaoyu-997d187b3c656f9b.xybak`）。
- 打开你的 Nextcloud 文件页，进入 `Xiaoyu` 目录，就能看到这个 `.xybak` 文件；它是密文，直接打开只能看到格式与加密参数，看不到聊天内容。
- 之后每次当前账号的聊天记录变化（收发消息、已读清零、历史同步等），约 3 秒后会自动重新加密上传；App 每次启动也会检查并备份一次。
- 如果上传失败，状态卡会显示原因（如鉴权失败、超时、证书错误）并自动重试；鉴权失败会暂停自动重试，更新配置并保存后恢复。
- 关闭“自动备份”并保存后，仍可随时点“立即备份”或“从云端恢复”。

### 6.3 第三步：换手机 / 重装后从云端恢复

1. 在新手机安装小鱼，用**同一个邮箱**在“注册”里创建一个本机账号并登录（本机登录密码只在本机校验，可以重新设置；关键是登录邮箱必须与备份所属账号一致）。
2. 进入“我 → Nextcloud 备份”，填写**同样的** Nextcloud 地址、用户名、应用密码和**备份密码**，保存配置。
3. 点“从云端恢复”，确认弹窗提示会覆盖当前邮箱在本机的会话、消息和联系人；点“恢复”。
4. 恢复成功后返回“消息”页，会话与消息会重新出现。恢复之后在旧手机上产生、但尚未备份的新消息不会包含在云端快照里。
5. 恢复后图片/文件消息会保留类型与元数据，但本机副本路径会被清空：接收到的图片/文件会在打开或进入聊天时按远端地址重新下载；自己发出且已没有远端地址的文件只保留文件卡片，原文件不会随备份恢复。

### 6.4 备份文件里有什么、怎么加密

- **范围**：只包含当前登录邮箱账号的会话（conversations）、消息（messages，含图片/文件元数据）、联系人（contacts）。
- **不包含**：图片/文件二进制、本机媒体绝对路径、账号密码哈希、SnowLuma 访问令牌、Nextcloud 应用密码、备份密码、其他邮箱账号的数据。
- **文件名**：`xiaoyu-<账号邮箱小写后的 SHA-256 前 16 位>.xybak`，不暴露邮箱。
- **外层 JSON**：`format: "xiaoyu-backup"`、`version`、`createdAt`、`kdf: "PBKDF2-HMAC-SHA256"`、`iterations`、`salt`、`iv`、`ciphertext`；不含账号与聊天内容。
- **内层明文 JSON**（只在加密前存在于内存）：格式版本、账号邮箱、导出时间、会话 / 消息 / 联系人列表。
- **加密**：备份密码 → PBKDF2-HMAC-SHA256（120,000 次、16 字节随机盐）→ AES-256 密钥 → AES-GCM（12 字节随机 IV、128 位认证标签）。每次备份重新生成盐与 IV；密码错误或密文被篡改都会在解密时失败，并提示“备份密码不正确，或备份文件已损坏”。
- **恢复校验**：解密后校验备份里的账号邮箱是否等于当前登录邮箱，不一致会拒绝恢复并提示属于哪个账号。
- **覆盖语义**：恢复是“用云端快照覆盖当前账号在本机的数据”，不是合并；恢复前请确认备份之后的新消息是否还需要保留。

### 6.5 Nextcloud 常见问题排查

| 现象 | 可能原因与处理 |
| --- | --- |
| 提示“Nextcloud 鉴权失败，请检查用户名和应用密码” | 用户名写错；用了网页登录密码而不是应用密码；应用密码被撤销；Nextcloud 开启了两步验证。重新生成应用密码并保存配置。 |
| 提示“找不到 Nextcloud 服务器” / “无法连接” / “超时” | 手机无法访问该地址；域名解析、端口、防火墙、反向代理或 VPN 问题；可先用手机浏览器打开你的 Nextcloud 地址确认。 |
| 提示“Nextcloud HTTPS 证书校验失败” | 服务器使用自签名证书或证书链不完整；请换受信任证书，或先用浏览器确认证书有效。 |
| 提示“创建 Nextcloud 远程目录失败” / “远程目录不可用” | 反向代理拦截了 WebDAV 的 `MKCOL` / `PUT` 方法，或远程目录包含非法字符（不能含 `..` 或用 `\` 分隔）。 |
| 提示“备份密码不正确，或备份文件已损坏” | 备份密码与生成该备份时不一致；或云端文件被改动。请使用当时的备份密码；忘记后无法解密。 |
| 提示“这个备份属于另一个邮箱账号” | 当前登录邮箱与备份账号不一致；请登录备份所属邮箱后再恢复。 |
| 提示“云端还没有备份文件” | 该账号还没有成功上传过备份；先点“立即备份”。 |
| 提示“Nextcloud 存储空间不足” | Nextcloud 账户配额已满，清理空间或调大配额。 |
| 备份文件在哪里 | 你的 Nextcloud 文件页 → 配置的远程目录（默认 `Xiaoyu`）→ `xiaoyu-<16位哈希>.xybak`。 |

### 6.6 安全提醒

- 应用密码与备份密码会经 Android Keystore 加密后保存在本机，用于自动备份；请给手机设置锁屏，不要在不可信设备上保存。
- **备份密码必须自己记住**：它不保存在云端，也不包含在备份文件里；忘记后小鱼无法帮你解密云端备份。
- 自动备份会把当前账号的完整聊天快照上传到你的 Nextcloud；如果云盘账号共享给他人或管理员可见文件列表，对方虽然看不到明文，但能看到备份文件的存在与更新时间。
- 建议使用 `https://`；若填 `http://`（例如局域网自建 Nextcloud），应用密码和密文会以明文 HTTP 传输，存在被同网段截获的风险。

---

## 7. 软件架构

### 7.1 设计原则

1. **依赖倒置**：`core:domain` 只定义接口、模型和校验规则，不依赖 Android、Room、OkHttp；具体实现放在 `core:data`、`core:network`、`core:security`。
2. **单向依赖**：功能模块只依赖 `core:domain`、`core:model`、`core:ui`；`feature` 之间互不依赖；实现细节不会反向泄漏到界面层。
3. **单一组合根**：`app/AppContainer.kt` 显式 `new` 出全部对象并装配依赖，没有 Hilt / Koin / Dagger / 反射，读一个文件就能看清整个 App 是怎么拼起来的。
4. **单一数据源**：Room 是账号、会话、消息、联系人的唯一真相；界面只订阅 `Flow`，不自己保存消息列表；Nextcloud 备份也只是导出 / 恢复 Room 快照。
5. **连接与备份集中管理**：`ConnectionManager` 是 SnowLuma 连接状态机与同步总导演；`NextcloudBackupManager` 是加密备份 / 恢复总导演；ViewModel 不直接操作 WebSocket 或 WebDAV。
6. **纯函数可测试**：协议解析、邮箱/密码校验、地址校验、密码哈希、备份加解密、时间格式都是纯逻辑，可直接在 JVM 上单测。

### 7.2 模块与依赖

| 模块 | 类型 | 职责 |
| --- | --- | --- |
| `:app` | Android Application | 组合根 `AppContainer`、`XiaoyuApplication`、导航 `XiaoyuApp`、主题资源、启动图标、`MainActivity` |
| `:core:model` | 纯 Kotlin JVM | 领域模型：`Account`、`Conversation`、`ChatMessage`、`Contact`、`ConnectionStatus`、`SnowLumaConfig`、`NextcloudConfig`、`AccountBackup`、`NextcloudBackupStatus` 等；媒体模型 `MessageKind`、`MessageMedia`、`ImportedMedia`、`OutgoingMedia`、`MediaSendResult`；会话 ID 编解码 `ConversationIds` |
| `:core:domain` | 纯 Kotlin JVM | 仓库接口 `AuthRepository` / `ChatRepository` / `ConfigRepository` / `NextcloudConfigRepository` / `ChatBackupRepository`；媒体存储端口 `ChatMediaStore`；网关接口 `SnowLumaGateway`、`NextcloudGateway`；连接与备份接口 `SnowLumaConnection`、`NextcloudBackup`；`CredentialsValidator`、`SnowLumaConfigValidator`、`NextcloudConfigValidator` |
| `:core:security` | Android Library | `Pbkdf2PasswordHasher`、`SecretVault` / `KeystoreSecretVault`；`BackupCipher` / `AesGcmBackupCipher`（PBKDF2 + AES-256-GCM 备份加解密） |
| `:core:database` | Android Library | Room 数据库 v2：`AccountEntity`、`ConversationEntity`、`MessageEntity`（含媒体元数据列）、`ContactEntity` 与 DAO（含账号级全量导出 / 清空 / 批量写入、`MIGRATION_1_2`） |
| `:core:network` | 纯 Kotlin JVM | `OneBotClient`（OkHttp WebSocket + `echo` 关联、`upload_file_stream` 分块上传、图片/文件发送、媒体 URL 解析）、`OneBotEventParser`（文本/图片/文件消息段与 CQ 码）；`NextcloudWebDavClient`（WebDAV MKCOL / PUT / GET + Basic 鉴权） |
| `:core:data` | Android Library | 仓库实现 `AuthRepositoryImpl`、`ConfigRepositoryImpl`、`ChatRepositoryImpl`、`NextcloudConfigRepositoryImpl`、`ChatBackupRepositoryImpl`；媒体本机存储 `AndroidChatMediaStore`（导入 / 下载 / 100 MB 上限）；`ConnectionManager`；`NextcloudBackupManager`、`NextcloudBackupCodec`；`SessionDataStore`；`ConnectionErrors` |
| `:core:ui` | Android Library | `XiaoyuTheme` 设计系统、通用组件（`BrandMark`、`Avatar`、`StatusDot`、`EmptyState` 等）、`TimeFormat` |
| `:feature:auth` | Android Library | 邮箱登录 / 注册页面与 `AuthViewModel` |
| `:feature:home` | Android Library | 消息首页、会话列表、发起聊天弹层、“我”页面；SnowLuma 连接页与 `ConnectionViewModel`；Nextcloud 备份页与 `NextcloudViewModel` |
| `:feature:chat` | Android Library | 聊天页、文本/图片/文件气泡、图片全屏预览、附件选择弹层、输入栏、`ChatViewModel` |

依赖方向：

```text
                         ┌─────────────────────────────┐
                         │            :app             │
                         │  组合根 / 导航 / 主题资源    │
                         └──────────────┬──────────────┘
        ┌───────────────────┬───────────┼────────────┬───────────────────┐
        ▼                   ▼           ▼            ▼                   ▼
 :feature:auth       :feature:home  :feature:chat  :core:data        :core:ui
        │                   │           │            │              （无业务依赖）
        └───────────────────┴───────────┘            │
                            │                        │ 实现 domain 接口
                            ▼                        ▼
                      :core:domain ◀─────────────────┤
                            │                        ├──▶ :core:database（Room）
                            ▼                        ├──▶ :core:network（OneBot / Nextcloud WebDAV）
                       :core:model                    └──▶ :core:security（PBKDF2 / Keystore / BackupCipher）
```

关键规则：

- `feature` 不依赖 `core:data` / `core:database` / `core:network` / `core:security`，只通过 `core:domain` 的接口工作；聊天页通过 `ChatMediaStore` 导入本地文件、通过 `SnowLumaConnection` 发送/下载媒体，不直接碰 `ContentResolver` 或 OkHttp 下载。
- `core:network` 只负责一次 WebSocket / WebDAV 连接的生命周期与协议翻译（含分块上传和媒体 URL 解析），不决定重连节奏、文件落盘位置、备份时机与恢复语义；这些都在 `core:data`。
- `core:security` 不知道账号和聊天业务，只提供“哈希密码”“加解密文本”“加解密备份载荷”三个边界。
- `:app` 是唯一允许同时看见所有实现模块的地方；`XiaoyuApplication.createContainer()` 为测试子类留出替换 `SecretVault` 的口子。

### 7.3 关键类一览

| 关注点 | 关键文件 | 说明 |
| --- | --- | --- |
| 组合根 | `app/src/main/kotlin/com/xiaoyu/app/AppContainer.kt` | 创建数据库、DataStore、哈希器、Keystore、`OneBotClient`、`NextcloudWebDavClient`、备份编解码器、各仓库与两个 Manager |
| 应用入口 | `XiaoyuApplication.kt`、`MainActivity.kt`、`XiaoyuApp.kt` | 启动 `ConnectionManager` 与 `NextcloudBackupManager`；按会话状态切换登录页与主导航（home / connection / nextcloud / chat） |
| 会话状态 | `AppViewModel.kt` | `Loading / LoggedOut / LoggedIn` 三态 |
| 认证仓库 | `core/data/.../AuthRepositoryImpl.kt` | 注册 / 登录 / 退出；PBKDF2 校验；DataStore 保存当前邮箱 |
| SnowLuma 配置 | `core/data/.../ConfigRepositoryImpl.kt` | 每账号保存 `wsUrl` 与加密后的令牌 |
| 聊天仓库 | `core/data/.../ChatRepositoryImpl.kt` | Room 事务写入、去重、未读、乐观发送状态、历史合并、时间戳秒级归一化；图片/文件元数据与 `file_id` 回显对齐 |
| SnowLuma 总导演 | `core/data/.../ConnectionManager.kt` | 会话驱动自动连接、退避重连、好友/群/历史同步、事件落盘、文本/媒体发送转发、媒体下载编排 |
| 媒体本机存储 | `core/data/.../AndroidChatMediaStore.kt` | 系统选择器 URI 导入、远端媒体流式下载、App 私有 `media/<账号哈希>/` 落盘、UUID 文件名、100 MB 上限 |
| OneBot 客户端 | `core/network/.../OneBotClient.kt` | 正向 WS Universal；`echo` 关联请求响应；握手令牌；超时与错误映射；`upload_file_stream` 分块上传、图片/文件发送、`get_image` / 文件 URL 解析 |
| 协议解析 | `core/network/.../OneBotEventParser.kt` | 事件、历史消息、文本/图片/文件消息段、CQ 码 → 领域消息与 `MessageMedia` |
| Nextcloud 配置 | `core/data/.../NextcloudConfigRepositoryImpl.kt` | 每账号保存地址 / 用户名 / 远程目录 / 自动开关；应用密码与备份密码经 `SecretVault` 加密 |
| 备份快照 | `core/data/.../ChatBackupRepositoryImpl.kt` | 导出当前账号会话、消息、联系人；恢复时事务内清空并重建，`SENDING` 降级为 `FAILED` |
| 备份编解码 | `core/data/.../NextcloudBackupCodec.kt` | 外层 JSON 信封 + 内层加密载荷；账号哈希文件名；归属与版本校验 |
| 备份总导演 | `core/data/.../NextcloudBackupManager.kt` | 会话 / 配置驱动自动备份、3 秒防抖、失败退避重试、手动备份、恢复、状态流 |
| Nextcloud 客户端 | `core/network/.../NextcloudWebDavClient.kt` | 逐级 MKCOL、PUT、GET、Basic 鉴权、URL 编码与中文错误映射 |
| 备份加解密 | `core/security/.../BackupCipher.kt` | PBKDF2-HMAC-SHA256（120,000 次）+ AES-256-GCM，随机盐与 IV |
| 密码哈希 | `core/security/.../PasswordHasher.kt` | PBKDF2-HMAC-SHA256，120,000 次，16 字节盐，常量时间比较 |
| 令牌保险箱 | `core/security/.../SecretVault.kt` | AndroidKeyStore AES-256-GCM，别名 `xiaoyu_secrets`，密文格式 `v1.<iv>.<ciphertext>` |
| 数据表 | `core/database/.../Entities.kt`、`Daos.kt` | `accounts`、`conversations`、`messages`（含媒体元数据）、`contacts`；数据库名 `xiaoyu.db`，v2 提供 `MIGRATION_1_2` |
| 设计系统 | `core/ui/.../theme/Theme.kt`、`components/Components.kt` | 青绿配色、气泡色、亮暗主题、通用组件 |
| 聊天界面 | `feature/chat/.../ChatScreen.kt`、`ChatViewModel.kt` | 文本/图片/文件气泡、图片自动加载与全屏预览、文件下载打开、`+` 附件弹层、发送失败重试 |

### 7.4 关键流程

#### 启动与邮箱会话

```text
XiaoyuApplication.onCreate
  └─ AppContainer 创建依赖
       ├─ ConnectionManager.start()
       └─ NextcloudBackupManager.start()
MainActivity → XiaoyuApp
  └─ AppViewModel 订阅 session
       ├─ Loading → FullScreenLoading
       ├─ LoggedOut → AuthRoute（登录 / 注册）
       └─ LoggedIn → MainNavHost（home / connection / nextcloud / chat/{id}）
```

- 注册：校验邮箱和密码 → 在 `Dispatchers.Default` 上做 PBKDF2 → 写入 Room `accounts` → DataStore 写入当前邮箱 → `session` 发射 `Account` → 自动进入首页。
- 登录：按邮箱查账号 → 校验密码哈希 → 写入当前邮箱 → 自动恢复会话；不保存明文密码。
- 退出登录：只移除 DataStore 里的当前邮箱；Room 聊天记录与 SnowLuma / Nextcloud 配置保留。两个 Manager 监听到会话为空后停止连接与自动备份。

#### SnowLuma 连接与重连

```text
ConnectionManager.onSessionChanged(email)
  ├─ 读取 ConfigRepository.load(email)
  ├─ 没有配置 → NOT_CONFIGURED
  └─ 有配置 → runConnection(email, config)
        CONNECTING → gateway.connect → getLoginInfo
          → CONNECTED（显示机器人昵称）
          → syncSafely：好友、群资料 + 最近 20 个会话各 20 条历史
          → gateway.awaitClosed()
        ├─ 正常关闭 / 异常 → RECONNECTING + 中文错误提示
        └─ 退避 1s → 2s → 4s → 8s → 15s → 30s 后重连
```

#### 接收与发送消息

```text
收：SnowLuma 事件 → OneBotClient → events SharedFlow → ConnectionManager
    → ChatRepositoryImpl.saveIncoming（Room 事务：去重、更新会话预览、未读）
    → Room Flow → 首页 / 聊天页

发：ChatViewModel.send → enqueueOutgoing（SENDING 占位）
    → ConnectionManager.sendText → OneBotClient.sendPrivate/GroupMessage
    → markOutgoingSent（绑定 remoteId、按数据库最新消息刷新预览）
    → 失败：markOutgoingFailed，气泡旁感叹号可点按重试
```

#### 图片与文件的发送、接收（1.2.0）

```text
发图片/文件：
ChatScreen 附件弹层 → 系统 Photo Picker / OpenDocument
  → ChatViewModel.sendImage / sendFile
  → ChatMediaStore.importLocal：流式复制到 filesDir/media/<账号哈希>/<uuid>.<ext>
  → enqueueOutgoing(kind=IMAGE/FILE, media=localPath/name/mime/size)（SENDING）
  → ConnectionManager.sendMedia → OneBotClient.sendPrivateMedia / sendGroupMedia
       ├─ upload_file_stream 按 64 KiB 分块上传（每片独立 echo，最终 is_complete 收尾）
       ├─ 图片：send_private_msg / send_group_msg 发 image 消息段
       └─ 文件：upload_private_file / upload_group_file（upload_file=true）返回 file_id
  → 图片按 message_id 标记已发送；文件按 file_id 标记已发送并去重回显
  → 失败：markOutgoingFailed，感叹号可重试（复用本地文件）

收图片/文件：
SnowLuma 事件/历史 → OneBotEventParser 解析 image/file 消息段
  → IncomingMessage(kind, media{remoteUrl, fileName, fileId, serverFile, fileHash, size})
  → ChatRepositoryImpl.saveIncoming（Room 事务；文件用 file_id 对齐本地占位）
  → 聊天页：
       图片：LaunchedEffect 自动下载 → ConnectionManager.downloadMedia
       文件：用户点卡片 → ChatViewModel.onFileClick → downloadMedia(openAfter=true)
  → 下载地址：media.remoteUrl（HTTP(S)）优先；否则 gateway.resolveMediaUrl：
       get_image / get_group_file_url / get_private_file_url / get_file
  → ChatMediaStore.download：OkHttp 流式下载 → filesDir/media/... → 更新 mediaLocalPath
  → 图片用 ImageDecoder（失败回退 BitmapFactory）解码显示，可全屏预览；
    文件通过 FileProvider 生成 content:// 交给系统 ACTION_VIEW 打开
```

#### Nextcloud 自动加密备份

```text
NextcloudBackupManager.start()
  └─ authRepository.session + NextcloudConfigRepository.observe(email)
       ├─ 未登录 / 未配置 → NOT_CONFIGURED
       ├─ autoBackup = false → IDLE（可手动备份）
       └─ autoBackup = true
            ├─ 立即设置 IDLE 状态
            └─ combine(observeConversations, observeContacts)
                 .debounce(3s)
                 .collect { runAutoBackupWithRetry }
                      └─ mutex.withLock { performBackup }
                           ├─ ChatBackupRepository.exportAccount（Room 快照）
                           ├─ NextcloudBackupCodec.encode（PBKDF2 + AES-GCM）
                           ├─ NextcloudWebDavClient.upload（MKCOL + PUT）
                           └─ 成功 SUCCESS；失败 ERROR 并退避重试
```

- 配置保存后 `observe(email)` 发射新配置，自动备份循环重启，因此保存配置后约 3 秒会立即触发一次备份。
- 自动备份与手动“立即备份 / 从云端恢复”共用同一把 `Mutex`，不会并发写云端或边恢复边备份。
- 鉴权失败（401/403）会暂停自动重试，避免无意义地反复请求；更新配置并保存后重新开始。

#### 从云端恢复

```text
用户确认“从云端恢复”
  → NextcloudBackup.restoreNow()
       ├─ 读取当前邮箱与已保存的 Nextcloud 配置
       ├─ mutex.withLock { performRestore }
       │    ├─ NextcloudWebDavClient.download（GET 同一个 .xybak）
       │    ├─ NextcloudBackupCodec.decode（解密 + 版本校验）
       │    ├─ 校验备份账号 == 当前登录邮箱
       │    └─ ChatBackupRepository.restoreAccount（单事务清空当前账号并重建）
       └─ 状态 SUCCESS；Room Flow 自动刷新首页与聊天页
```

#### 历史消息与未读

- 打开聊天页：`setActiveConversation` → `markRead` → `refreshConversation` 拉最近 30 条合并（`countUnread=false`）；不足 30 条隐藏“加载更早消息”。
- 点“加载更早消息”：以最旧远端 `remoteId` 为锚点，带 `message_id` 与 `reverse_order=true` 拉上一页；只有“本页满且确实新增”才继续保留按钮。
- 离开聊天页（`DisposableEffect.onDispose`）清除活跃标记，期间到达的消息正常计入未读；再次进入时重新标记并清零。

### 7.5 想改代码时从哪里下手

| 想改什么 | 主要位置 |
| --- | --- |
| 改文案、颜色、圆角、间距 | `core/ui/.../theme/Theme.kt`、各 `feature/*Screen.kt` |
| 加一个 OneBot 动作（如撤回、语音） | `core/domain/SnowLumaGateway.kt` 加接口 → `core/network/OneBotClient.kt` 实现 → `core/data/ConnectionManager.kt` 编排 → ViewModel 调用 |
| 调整媒体大小上限 / 存储目录 / 文件类型 | `core/data/AndroidChatMediaStore.kt`、`core/network/OneBotClient.kt` 常量、`app/src/main/res/xml/file_paths.xml`、`app/src/main/AndroidManifest.xml` 的 FileProvider |
| 改消息解析规则 | `core/network/OneBotEventParser.kt` + 对应单测 |
| 改 Nextcloud 备份范围 / 格式 | `core/data/NextcloudBackupCodec.kt`、`ChatBackupRepositoryImpl.kt`；升级外层 `version` 并保留兼容判断 |
| 改自动备份触发时机 / 重试策略 | `core/data/NextcloudBackupManager.kt`（防抖常量、退避表、监听流） |
| 换 WebDAV 实现或加新云盘 | 实现 `core/domain/NextcloudGateway.kt`，在 `AppContainer` 替换注入 |
| 加数据库字段 / 表 | `core/database/Entities.kt`、`Daos.kt`、`XiaoyuDatabase.kt`，升级 version 并提供 migration；同时更新备份 DTO 与编解码测试 |
| 加新页面 | 在对应 `feature` 写 Screen + ViewModel → `app/XiaoyuApp.kt` 注册路由 |

---

## 8. 邮箱登录说明与数据安全

### 8.1 邮箱登录的真实含义

小鱼的邮箱登录是**本机账号**，不是联网邮箱认证：

- 没有远端账号服务器，不发验证码、不验证邮箱是否归你所有、不接入 QQ 登录。
- 邮箱只作为本机身份标识与数据隔离键；注册后本机保存账号和密码哈希。
- 同一设备可注册多个邮箱账号；切换账号需先退出登录，再登录另一个邮箱。
- 邮箱会去掉首尾空格并转小写；格式需形如 `name@example.com`，最长 254 字符。
- 密码长度 6–64 位，不能全是空格。
- **忘记密码无法找回**：因为没有服务器，也没有绑定手机 / 邮箱验证；只能清除应用数据重新注册，这会同时清空本机聊天记录与配置（若之前开启过 Nextcloud 备份，重新注册同邮箱并配置 Nextcloud 后可从云端恢复聊天记录）。

### 8.2 本地保存了什么

| 数据 | 位置 | 保护方式 |
| --- | --- | --- |
| 账号（邮箱、密码哈希、盐、迭代次数） | Room 数据库 `xiaoyu.db` 的 `accounts` 表 | PBKDF2-HMAC-SHA256，120,000 次迭代，16 字节随机盐，不保存明文密码 |
| 会话、消息、联系人 | Room 数据库 `xiaoyu.db` 的 `conversations`、`messages`、`contacts` 表 | 应用私有目录；依赖 Android 应用沙箱与系统锁屏（未做数据库级加密） |
| 聊天图片、文件副本 | App 私有目录 `filesDir/media/<账号哈希>/` | 应用私有目录，UUID 文件名；依赖应用沙箱，未做文件级加密；卸载或清除数据即删除 |
| 当前登录邮箱 | DataStore `xiaoyu_session` | 应用私有目录，仅保存邮箱字符串 |
| SnowLuma 地址 / 访问令牌 | DataStore `xiaoyu_session` | 地址明文；令牌经 Android Keystore AES-256-GCM 加密 |
| Nextcloud 地址、用户名、远程目录、自动开关 | DataStore `xiaoyu_session` | 应用私有目录 |
| Nextcloud 应用密码、备份密码 | DataStore `xiaoyu_session` | Android Keystore AES-256-GCM 加密，别名 `xiaoyu_secrets` |
| 云端备份文件 | 你的 Nextcloud 的远程目录 | 备份密码经 PBKDF2 + AES-256-GCM 加密后的密文 |

其他安全设置：

- `android:allowBackup="false"`、`android:fullBackupContent="false"`，不参与系统云备份。
- 没有广告 SDK、统计 SDK、崩溃上报 SDK；网络请求只发往用户配置的 SnowLuma WebSocket 地址与 Nextcloud 地址。
- 退出登录不会删除聊天记录和配置；重新登录同一邮箱可继续查看，自动备份也会随登录恢复。
- 卸载 App 或在系统设置中“清除数据”会删除全部本机数据；云端备份不受影响，可在新设备恢复。

### 8.3 安全边界与建议

- **明文 `ws://` / `http://`**：Manifest 中开启 `usesCleartextTraffic="true"` 是为了支持局域网 SnowLuma 的 `ws://` 和自建局域网 Nextcloud 的 `http://`。明文传输可能被同网段抓包（包括 SnowLuma 访问令牌、Nextcloud 应用密码）；仅在可信局域网使用，跨网请用 `wss://` / `https://` 或 WireGuard / Tailscale 等 VPN。
- **Debug 签名**：当前 APK 使用 Android Debug 证书签名且 `debuggable=true`，仅适合安装体验与开发测试，不适合直接对外分发。
- **数据库与媒体文件未加密**：聊天记录在应用私有目录中以明文 SQLite 保存，下载/导入的图片与文件也以原样保存在 `filesDir/media/`；Root 设备或调试备份可能读取。对隐私要求更高的场景，请启用系统锁屏 / 工作资料，或在后续版本接入 SQLCipher 与媒体加密。
- **媒体文件来源**：App 不会自动执行或解压收到的文件；通过系统 `ACTION_VIEW` 打开时，是否安全取决于你选择的外部应用。请只打开可信来源的文件。
- **Nextcloud 备份密码**：备份密码经 Keystore 加密保存在本机以支持自动备份，但它不在云端备份里；换设备时必须由你重新输入。请使用足够强的独立密码并妥善记住，忘记后无法恢复云端备份。
- **SnowLuma 与 Nextcloud 自身安全**：SnowLuma 运行在电脑上并持有 QQ 登录态，请保护电脑与面板；Nextcloud 请开启 HTTPS、强密码与两步验证，应用密码仅授予必要用途并定期撤销。

---

## 9. 构建、运行与测试

### 9.1 环境要求

| 工具 | 版本 / 说明 |
| --- | --- |
| JDK | 17（本机验证：Eclipse Adoptium 17.0.21.1+2，`D:\AndroidDevTools\jdk\jdk-17.0.21.1+2`） |
| Android SDK | Platform `android-34`、Build-Tools `34.0.0`、Platform-Tools（本机：`D:\AndroidDevTools\sdk`） |
| Gradle | 8.9（仓库自带 Wrapper，`gradlew.bat` 会从腾讯镜像下载） |
| Android Gradle Plugin | 8.5.2 |
| Kotlin | 2.0.21，Compose Compiler 插件 2.0.21，Kotlin Serialization 插件 2.0.21，KSP 2.0.21-1.0.28 |
| 主要库 | Jetpack Compose BOM 2024.10.01、Material 3、Navigation Compose 2.8.4、Lifecycle 2.8.7、Room 2.6.1、DataStore 1.1.1、OkHttp 4.12.0、kotlinx.serialization 1.7.3 |
| 测试 | JUnit 4.13.2、Robolectric 4.13、Compose UI Test、MockWebServer |

### 9.2 命令行构建（Windows PowerShell）

```powershell
# 按本机实际路径修改
$env:JAVA_HOME = 'D:\AndroidDevTools\jdk\jdk-17.0.21.1+2'
$env:ANDROID_HOME = 'D:\AndroidDevTools\sdk'
$env:ANDROID_SDK_ROOT = 'D:\AndroidDevTools\sdk'
$env:Path = "$env:JAVA_HOME\bin;$env:Path"

# 调试包
.\gradlew.bat :app:assembleDebug

# 全量测试（含 Robolectric 端到端流程）
.\gradlew.bat test
```

- 产物：`app\build\outputs\apk\debug\app-debug.apk`；本次已复制一份到 `dist\Xiaoyu-1.2.0-debug.apk`（旧版 `Xiaoyu-1.1.0-debug.apk` 仍保留在 `dist/` 便于对比回退）。
- 仓库里的 `local.properties` 已写入本机 SDK 路径 `sdk.dir=D\:\\AndroidDevTools\\sdk`。换电脑后请改成本机 SDK 路径，或让 Android Studio 自动重写；该文件已被 `.gitignore` 忽略。
- 也可以直接用 Android Studio 打开 `D:\Users\langu\Desktop\Xiaoyu`，等待 Gradle Sync 后运行 `app` 配置；需要安装 SDK Platform 34。
- `gradle/wrapper/gradle-wrapper.properties` 使用腾讯镜像 `https://mirrors.cloud.tencent.com/gradle/gradle-8.9-bin.zip`；海外或镜像不可用时可改回 `https://services.gradle.org/distributions/gradle-8.9-bin.zip`。
- `settings.gradle.kts` 优先使用阿里云镜像（gradle-plugin / google / public），官方 `google()` 与 `mavenCentral()` 兜底。
- `app/build.gradle.kts` 为 Robolectric 配置了阿里云依赖镜像下载 `android-all-instrumented`（首次约 150 MB，之后走本机缓存）；若你的网络更适合官方源，可把 `robolectric.dependency.repo.url` 改为 `https://repo1.maven.org/maven2`。

### 9.3 发布版签名

当前 `release` 构建类型未配置签名，`.\gradlew.bat :app:assembleRelease` 会生成未签名的 `app-release-unsigned.apk`。正式分发前请在 `app/build.gradle.kts` 中配置自己的 `signingConfigs`（或使用 Android Studio 的 *Generate Signed App Bundle / APK*），并考虑：

- 关闭 `usesCleartextTraffic` 或改用 Network Security Config 只允许可信域名；
- 开启 R8 混淆与资源压缩（`isMinifyEnabled = true`）；
- 不要把 `debug.keystore` 或正式 keystore 提交到版本库（`.gitignore` 已忽略 `*.keystore`，仅保留 `debug.keystore` 例外）。

### 9.4 测试与验证结果

执行 `.\gradlew.bat test --rerun-tasks :app:assembleDebug`：**BUILD SUCCESSFUL**，全部测试强制重新执行并通过。Android 模块会同时跑 debug / release 两个变体的单元测试，按唯一测试方法统计共 **66 个**（16 个测试类）：

| 测试类 | 数量 | 覆盖点 |
| --- | --- | --- |
| `ConversationIdsTest` | 3 | 私聊 / 群聊会话 ID 生成、解析、非法输入 |
| `CredentialsValidatorTest` | 4 | 邮箱规范化、邮箱格式、密码长度与空白校验 |
| `SnowLumaConfigValidatorTest` | 3 | 自动补协议、http(s)→ws(s)、IPv6 / 端口 / 空白校验 |
| `NextcloudConfigValidatorTest` | 6 | 服务器地址、用户名、应用密码、备份密码、远程目录校验 |
| `Pbkdf2PasswordHasherTest` | 3 | 哈希不可逆、随机盐、错误密码拒绝 |
| `BackupCipherTest` | 4 | AES-GCM 加解密、随机盐 / IV、错误密码、篡改密文、非法载荷 |
| `ConnectionErrorsTest` | 3 | 401/403、超时、网络错误等中文提示映射 |
| `NextcloudConfigRepositoryImplTest` | 2 | 配置保存 / 读取 / 清除、应用密码与备份密码加密落盘、按账号隔离 |
| `NextcloudBackupCodecTest` | 5 | 备份编解码往返、图片/文件元数据保留且不备份本机路径、账号哈希文件名、错误密码、格式 / 版本 / 篡改拒绝 |
| `NextcloudWebDavClientTest` | 5 | MKCOL 逐级建目录、405 已存在、PUT / GET、Basic 鉴权、401/403、404、子路径与 URL 编码、错误映射 |
| `OneBotEventParserTest` | 11 | 私聊 / 群聊事件、`message_sent`、历史消息、文本 / 图片 / 文件消息段、CQ 码、时间戳归一化 |
| `OneBotClientTest` | 7 | MockWebServer 模拟 OneBot：握手令牌、登录/好友/群/历史、文本发送、图片分块上传与发送、群文件发布、媒体 URL 解析、错误码、事件、401、超时、服务端关闭 |
| `TimeFormatTest` | 5 | 会话时间、消息时间、5 分钟分隔、未读 `99+` |
| `MediaStoreTest`（Robolectric） | 3 | 系统选择器 URI 导入私有目录、OkHttp 远端下载、100 MB（测试用 4 字节）上限拒绝 |
| `MigrationTest`（Robolectric） | 1 | 用真实 v1 表结构创建旧数据库 → Room v2 + `MIGRATION_1_2` 校验 → 旧消息保留、新图片字段可写入 |
| `AppFlowTest`（Robolectric） | 1 | 真实主流程端到端验证（见下） |

`AppFlowTest` 在 Robolectric 4.13（SDK 34，411×891dp，xhdpi，原生图形模式）中驱动真实的 Room、DataStore、OkHttp、Compose 代码，并用内置 `FakeOneBotServer`、`FakeMediaServer` 与 `FakeNextcloudServer` 模拟 SnowLuma、图片/文件下载源和 Nextcloud WebDAV，覆盖：

1. 启动 → 登录页 → 切换到“注册” → 创建本机邮箱账号；
2. 首页未配置引导 → SnowLuma 连接页：非法地址校验 → 连接假服务端 → 显示“已连接 / 测试机器人”并同步好友、群；
3. 通过真实 `AppContainer` 导入本地文件 → `ConnectionManager.sendMedia` → 假 SnowLuma 完成 `upload_file_stream` 分块上传与 `upload_private_file`，校验 `file_id` 回执；
4. 返回首页 → 通过 `+` 打开“发起聊天”弹层 → 选择“小鱼研发群” → 进入空群聊；
5. 假 SnowLuma 推送私聊“你好，小鱼” → 会话出现、未读为 1 → 进入会话未读清零 → 发送“收到” → 假服务端收到 `send_private_msg`；
6. 假 SnowLuma 推送图片（URL 指向 `FakeMediaServer`）与文件 `资料.txt` → 图片自动下载并显示“图片消息”气泡；点击文件卡片后下载并触发系统打开请求（测试环境无可用查看器，提示“没有可打开此文件的应用”，文件状态变为“点击打开”）；
7. 返回首页 → 再推送“第二条消息” → 未读再次为 1 → 进入会话后清零；
8. 进入“我” → “Nextcloud 备份”：填写假 WebDAV 地址、用户名、应用密码、备份密码 → 保存 → 约 3 秒后自动加密上传 → 验证先 `MKCOL /remote.php/dav/files/alice/Xiaoyu/`、再 `PUT .../xiaoyu-*.xybak`；验证上传内容含 `xiaoyu-backup` 且不含明文聊天内容与邮箱；
9. 关闭自动备份并保存 → 假 SnowLuma 推送“备份之后的新消息” → 返回消息页确认新消息出现；
10. 回到 Nextcloud 页点“从云端恢复” → 确认弹窗 → 假 WebDAV 收到 `GET` 同一个备份文件 → 恢复成功 → 返回消息页：备份后的“第二条消息”仍在，“备份之后的新消息”已消失；
11. “我” → 退出登录 → 确认弹窗 → 回到登录页。

> 测试说明：Robolectric 不实现 AndroidKeyStore，因此 `AppFlowTest` 使用 `TestXiaoyuApplication` 注入一个基于真实 AES-GCM 的内存 `SecretVault`，仍完整走“加密落盘 → 解密读取”的路径；正式 App 使用 `KeystoreSecretVault`（AndroidKeyStore）。`FakeOneBotServer` 按 `@snowluma/sdk` 的 `upload_file_stream` 分片协议模拟上传，验证了真实 `OneBotClient` 的分块、最终确认、图片/文件发送动作与 URL 解析逻辑。

运行 `AppFlowTest` 时还会把界面截图输出到 `app\build\outputs\screenshots\`（登录、注册、空首页、连接错误、已连接、发起聊天弹层、群聊空状态、会话未读、聊天、发送后、图片与文件消息、我、Nextcloud 未配置、自动备份成功、恢复确认、恢复后的首页、退出确认）。本 README 中的预览图取自该目录，已整理复制到 `docs\screenshots\`（其中 `media.png` 对应 `10b-chat-media.png`）。

APK 静态校验结果：

- `aapt2 dump badging`：`package: name='com.xiaoyu.app' versionCode='3' versionName='1.2.0'`，`sdkVersion:'26'`，`targetSdkVersion:'34'`，`application-label:'小鱼'`，`uses-permission: android.permission.INTERNET`（及 AndroidX 内部权限），启动 Activity 为 `com.xiaoyu.app.MainActivity`。
- `aapt2 dump xmltree`：包含 `androidx.core.content.FileProvider`，authority 为 `com.xiaoyu.app.files`，`grantUriPermissions=true`，路径资源 `@xml/file_paths`（映射 `files/media/`）。
- `apksigner verify --print-certs`：签名有效，`Signer #1 certificate DN: C=US, O=Android, CN=Android Debug`，证书 SHA-256 `b6c697aada8d25035bce93f7362c8aa6ef8407a700af65ca898e30536eba85b9`。
- 最终 APK 大小与 SHA-256：18,787,953 字节，`A1D283BF24A79F8550CF3D22FDE533201B63E1AD986D19FFA498C04ACEB54E82`。

> 验证边界：当前开发环境没有连接实体 Android 设备，也没有可用的硬件虚拟化来启动模拟器，因此未做真机 / 模拟器安装运行；功能验证通过 Robolectric 端到端流程测试、各模块单元测试以及 APK 静态与签名校验完成。尤其 `KeystoreSecretVault`、真实 SnowLuma 2.4+ 的 `upload_file_stream` / 文件动作、系统相册与文件选择器、外部应用打开文件、以及真实 Nextcloud 服务器的 HTTPS / WebDAV 兼容性，建议在 Android 8.0+ 真机上做最终验收。

---

## 10. 已知限制

1. **本机邮箱账号**：不验证邮箱归属、无跨设备账号同步、无找回密码；忘记密码只能清除应用数据重新注册（若开启过 Nextcloud 备份，可重新注册同邮箱后从云端恢复聊天记录）。
2. **单账号在线**：同一时间只保持一个邮箱会话；切换账号需退出登录再登录（记录按邮箱保留，Nextcloud 配置也按邮箱保存）。
3. **只支持文本、图片和普通文件**：语音、视频、表情包不支持；图片/文件单个上限 100 MB；不支持撤回、引用、转发、@ 等操作。发送图片/文件依赖 SnowLuma 2.4+ 的 `upload_file_stream` 与 `upload_private_file` / `upload_group_file`；接收下载地址优先取消息段 `url`，否则依赖 `get_image` / `get_group_file_url` / `get_private_file_url` / `get_file`，不同协议端支持度不同；QQ 本身也会限制文件类型、大小与频率。文件下载后交给系统应用打开，不内置文档阅读器，不自动解压压缩包，不支持断点续传。
4. **依赖 SnowLuma 在线**：SnowLuma 所在电脑需开机、联网且 QQ 已登录；历史消息接口依赖 SnowLuma 对 OneBot v11 的实现，若历史接口失败，聊天页会温和提示，但不影响实时收发。
5. **无离线推送与后台常驻**：App 进程存活且 WebSocket 连接正常时才能实时收消息；被系统回收、手机深度休眠或断网期间不会弹出通知；重新打开并连接后会补拉最近 20 个会话各 20 条，不是全量历史。
6. **历史补拉范围有限**：连接成功后只补拉最近 20 个会话、每个会话最近 20 条；更早的消息需进入对应聊天页点“加载更早消息”翻页。本机已有记录的会话会保留在列表中；本机从未记录过的旧会话，只有收到新消息或历史同步命中后才会出现，不会全量拉取全部历史会话。
7. **Nextcloud 备份是账号级快照，不是实时同步**：每次自动备份上传当前账号的完整快照；恢复会覆盖当前账号本机数据，备份之后产生的新消息会丢失；不支持多设备合并或冲突处理；备份密码忘记后无法解密；自动备份依赖 App 进程存活（被杀后台期间不会上传，下次启动或下次数据变化时补上）；Nextcloud 服务器需支持 WebDAV 的 `MKCOL` / `PUT` / `GET`，自签名证书可能被拒绝。备份只包含图片/文件元数据，**不包含图片/文件二进制**：换机恢复后收到的图片/文件需重新下载，自己发出且没有远端地址的文件只保留文件卡片。
8. **明文 `ws://` / `http://` 与 debug 签名**：见第 8.3 节；跨公网请使用 `wss://` / `https://` 或 VPN，正式分发请换 release 签名。
9. **未在真机 / 模拟器安装验证**：见第 9.4 节“验证边界”。

---

## 11. 目录结构

```text
Xiaoyu/
├─ README.md                         中文说明文档（本文件）
├─ dist/
│  ├─ Xiaoyu-1.2.0-debug.apk        当前版本体验包（图片/文件 + Nextcloud 备份）
│  └─ Xiaoyu-1.1.0-debug.apk        旧版备份（仅文本聊天 + Nextcloud 备份）
├─ docs/screenshots/                 README 预览图（含 media.png 图片/文件消息）
├─ app/                              组合根、导航、资源、Robolectric 端到端测试
│  ├─ src/main/kotlin/com/xiaoyu/app/
│  │  ├─ AppContainer.kt             唯一依赖装配点（含 SecretVault 可替换构造参数）
│  │  ├─ XiaoyuApplication.kt        启动连接管理器与自动备份管理器
│  │  ├─ XiaoyuApp.kt                会话路由 + 主导航（home / connection / nextcloud / chat）
│  │  ├─ AppViewModel.kt             会话三态
│  │  ├─ MainActivity.kt
│  │  └─ res/xml/file_paths.xml      FileProvider 路径（files/media/）
│  └─ src/test/kotlin/com/xiaoyu/app/
│     ├─ AppFlowTest.kt              端到端流程（含媒体发送/接收）
│     ├─ MediaStoreTest.kt           媒体导入/下载/大小上限测试
│     └─ MigrationTest.kt            数据库 v1 → v2 迁移测试
├─ core/
│  ├─ model/                         领域模型与备份模型（纯 Kotlin，含 MessageKind/MessageMedia）
│  ├─ domain/                        仓库/网关接口、ChatMediaStore、Nextcloud/凭据校验（纯 Kotlin）
│  ├─ security/                      PBKDF2 密码哈希、Keystore 令牌保险箱、AES-GCM 备份加解密
│  ├─ database/                      Room 实体、DAO、数据库与 1→2 迁移
│  ├─ network/                       OneBotClient（含分块上传/媒体发送/URL 解析）、OneBotEventParser、NextcloudWebDavClient（纯 Kotlin）
│  ├─ data/                          仓库实现、AndroidChatMediaStore、ConnectionManager、NextcloudBackupManager、Codec、DataStore
│  └─ ui/                            主题、通用组件、时间格式
├─ feature/
│  ├─ auth/                          登录 / 注册
│  ├─ home/                          消息首页、发起聊天、“我”、SnowLuma 连接页、Nextcloud 备份页
│  └─ chat/                          聊天页、文本/图片/文件气泡、预览、附件弹层、输入栏
├─ gradle/libs.versions.toml         统一版本目录
├─ gradle/wrapper/                   Gradle Wrapper（8.9，腾讯镜像）
├─ settings.gradle.kts               模块声明与仓库镜像
├─ build.gradle.kts / gradle.properties
└─ local.properties                  本机 SDK 路径（不入库）
```

---

## 12. 参考与声明

- OneBot v11 规范：<https://github.com/botuniverse/onebot-11>
- SnowLuma 官方文档及其 npm SDK `@snowluma/sdk` 2.4.2（`wsServers` 配置、Universal 角色、`access_token` 查询参数与 `Authorization: Bearer` 约定；`upload_file_stream` 分块上传协议、`upload_private_file` / `upload_group_file`、`get_image` / `get_file` / `get_group_file_url` / `get_private_file_url` 动作定义）；本项目开发机上的协议研究副本位于 `D:\AndroidDevTools\research\package`。
- Nextcloud 文件 WebDAV 接口：`https://<你的 Nextcloud>/remote.php/dav/files/<用户名>/<路径>`（WebDAV 标准方法 MKCOL / PUT / GET，HTTP Basic 鉴权，推荐使用应用密码）。
- Android 官方文档：Jetpack Compose、Material 3、Navigation Compose、Room、DataStore、Android Keystore。
- 开源库：OkHttp、kotlinx.serialization、kotlinx.coroutines、JUnit、Robolectric。
- 产品理念参考：张小龙公开演讲中关于“克制、简单、自然、尊重用户”的产品表达；本文中的“张小龙视角”是作者的产品设计类比，不代表腾讯或微信官方观点。

**使用声明**：本项目与腾讯公司、Nextcloud GmbH 均无关，QQ、微信、Nextcloud 等名称与商标归其权利人所有；SnowLuma 归其作者所有。本项目仅供学习、研究与个人使用，请遵守 QQ 服务条款、Nextcloud 服务条款以及你所在地区的法律法规，不要用于骚扰、垃圾信息或其他不当用途。
