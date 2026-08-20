# AnTierPC 完整设计文档

> 版本：v0.1（设计稿） · 平台：Windows / macOS / Linux（桌面） · 语言：Java 21 + JavaFX · 内核：easytier-core + easytier-cli

---

## 1. 项目概述

### 1.1 目标

AnTierPC 是一个 PC 端 EasyTier 图形管理工具，用 JavaFX 原生控件实现，**功能等价于官方 easytier-gui 的桌面端**，并额外提供官方 GUI 没有的三类能力：

1. **easytier 二进制管理**：检测系统是否已安装 easytier；未安装时从应用内置资源或官方 GitHub Releases 下载并安装到 PATH；支持版本选择与一键更新。
2. **多 core 进程管理**：自动发现本机所有运行中的 easytier-core（端口扫描 / 进程命令行解析 / 手动指定），统一管理。
3. **网络配置管理**：像官方 GUI 一样创建、编辑、启停多个网络；编辑以“生成 TOML → 校验 → 重启生效”的方式落地，运行期热改通过 easytier-cli 完成。

### 1.2 范围与非目标

**范围**

- 网络 CRUD（创建 / 编辑 / 删除 / 启停 / 重启）；
- 官方 GUI 的全部网络配置项（对端、监听、子网、代理、exit node、VPN Portal、no-tun、端口转发、白名单、日志等）；
- 运行状态展示（节点信息、对端、路由、吞吐）；
- 运行期管理（connector、port-forward、mapped listener、whitelist、logger、credential、ACL 统计）；
- easytier 安装 / 版本选择 / 更新 / PATH 管理；
- 系统服务模式管理（安装 / 卸载 / 启停 / 状态）；
- 托盘、主题、日志查看。

**非目标（v0.1 不做）**

- Android 专属功能（VpnService 按包控制、三种连接逻辑、包选择器）；
- 实现 easytier 私有管理 RPC 协议；
- 对运行中进程“热加整套网络实例”（官方 GUI 靠进程内管理 RPC 实现，本项目采用“每网络一进程”，见 §6 对照）；
- 移动端 / Web 端。

### 1.3 设计原则

| 原则 | 说明 |
|---|---|
| CLI 是唯一运行时边界 | 所有对运行中 core 的操作都经 `easytier-cli -p <portal> -o json`，不实现私有 RPC |
| 配置即事实源 | 每套网络的 TOML 文件是唯一事实源；编辑 = 生成 TOML → `easytier-core --check-config` 校验 → 重启进程 |
| 进程即隔离 | 每网络一个 easytier-core 进程（也可单进程多 `-c`），网络间互不影响，天然支持多网络并存 |
| 轮询代替推送 | 运行状态用 1s 定时轮询 `-o json`，不依赖 GUI 事件推送 |
| 不依赖系统 webview | JavaFX Prism 自绘渲染，三平台渲染一致，规避 Tauri/WebKitGTK/WebView2 兼容问题 |
| Java 单语言 | 全部用 Java（含安装器、PATH 编辑、下载更新），无 Rust/JNI/Node 组件 |

---

## 2. 总体架构

```
┌────────────────────────────────────────────────────────────────┐
│ UI 层（JavaFX，单 Stage 多 Scene）                              │
│  SetupView │ DashboardView │ NetworkView │ SettingsView │ 托盘 │
└──────────────────────────────┬─────────────────────────────────┘
                               │ 事件（Platform.runLater）
┌──────────────────────────────▼─────────────────────────────────┐
│ 服务层 AppServices（单例，服务容器 / 事件分发 / 线程池）          │
├────────────────────────────────────────────────────────────────┤
│ easytier 集成层                                                 │
│  BinaryManager     二进制探测/下载/安装/版本/更新/PATH          │
│  CoreProcessManager 进程启停/重启/日志管道/退出监听             │
│  CoreDiscovery      端口扫描/进程解析/手动指定 → 发现 core       │
│  CliRunner          easytier-cli 封装（-p/-i/-o json/超时/重试） │
│  ConfigGenerator    NetworkConfig ↔ TOML 生成/解析/差异/校验     │
│  RuntimeService     运行期操作：node/peer/route/stats/connector/ │
│                     port-forward/whitelist/logger/credential/   │
│                     service                                     │
│  StatusPoller       1s 轮询 → RuntimeSnapshot → UI 事件          │
├────────────────────────────────────────────────────────────────┤
│ 平台层                                                          │
│  PathEditor（Win 注册表 / Unix rc） │ Downloader │ Elevation    │
│  日志（SLF4J + 文件）                 │ 配置持久化（JSON+TOML）   │
└────────────────────────────────────────────────────────────────┘
```

### 2.1 模块职责

| 模块 | 职责 | 关键类（草案） |
|---|---|---|
| 应用入口 | 初始化服务、首屏路由 | `MainApp`、`AppServices` |
| 界面 | 全部 JavaFX 原生控件 | `ui/*View`、`ui/dialog/*` |
| 二进制管理 | 探测/下载/解压/安装/PATH/更新 | `easytier/BinaryManager` |
| 进程管理 | 启动/停止/重启/日志 | `easytier/CoreProcessManager` |
| 发现 | 扫描 15888–15899、解析进程参数、手动 | `easytier/CoreDiscovery` |
| CLI 封装 | 执行命令、JSON 解析、错误归一 | `easytier/CliRunner` |
| 配置 | NetworkConfig ↔ TOML、校验、差异 | `easytier/ConfigGenerator` |
| 运行期操作 | 对选中 core 的命令门面 | `easytier/RuntimeService` |
| 状态 | 定时轮询、快照、事件 | `easytier/StatusPoller`、`model/RuntimeSnapshot` |
| 存储 | 网络清单/设置/版本缓存 | `storage/AppStorage` |
| 平台 | PATH、提权提示、下载、日志 | `platform/*` |

---

## 3. 技术选型

| 项 | 选择 | 理由 |
|---|---|---|
| 语言/JDK | Java 21 | 与既有 ChipSelector 一致；`ProcessBuilder`、`HttpClient`、虚拟线程可用 |
| UI | JavaFX（版本随 JDK 21 配套，如 21.0.x） | Prism 自绘、无系统 webview、三平台一致、原生控件 |
| JSON | Jackson | 解析 `easytier-cli -o json` 输出；与既有项目一致 |
| TOML | 自实现生成器 + `easytier-core --check-config` 校验 | 避免引入不成熟 TOML 库；校验交给官方二进制，准确且免费维护 |
| 下载 | Java `HttpClient` + GitHub Releases API | 无第三方依赖 |
| 日志 | SLF4J + 简单文件/控制台实现 | 统一模型调用、进程输出、错误 |
| 线程 | `ExecutorService` + `ScheduledExecutorService`（或虚拟线程） | UI 线程只做渲染，其余全部后台 |
| 打包 | jlink + jpackage（或 Gradle 插件） | 携带精简 JRE，免系统安装 Java |

---

## 4. 界面设计

### 4.1 界面总览

共 **5 个主界面 + 6 类对话框/面板 + 托盘菜单**，单窗口（Stage），用“Scene 栈”导航（与 ChipSelector 桌面版一致，backStack 弹栈返回）。

```
启动 ──▶ SetupView（首次/缺 easytier 时）
          │ 完成
          ▼
        DashboardView ──▶ NetworkView（打开某个网络/core）
          │   │
          │   └──────────▶ SettingsView（设置 / 服务 / 更新 / 关于）
          └── 新建 ──▶ NewNetworkWizard（对话框向导）

全局：托盘菜单（显示/退出/快速开关）、对话框（确认/版本选择/TOML 编辑/日志）
```

| # | 界面 | 目的 | 与官方 GUI 对应 |
|---|---|---|---|
| 1 | SetupView（安装引导） | 探测/安装/更新 easytier、PATH、版本选择 | 新增（官方无） |
| 2 | DashboardView（主目录） | 网络/进程卡片列表、发现模式、新建 | HomeScreen |
| 3 | NetworkView（网络管理） | 编辑配置、连接/断开、状态、运行期工具 | NetworkEditScreen |
| 4 | SettingsView（设置） | 主题 / easytier 管理 / 服务 / 关于 | SettingsScreen |
| 5 | AboutView（关于） | 版本、许可、开源链接 | AboutScreen（可并入设置页） |
| - | 对话框与向导 | 新建、版本、TOML、确认、日志 | 官方用弹窗，本项目同样 |
| - | 托盘 | 快速显示/退出/开关 | 官方有 tray-icon |

### 4.2 SetupView（安装引导 / 首次运行）

**何时出现**：首次启动，或检测不到可用 easytier 二进制；也作为“设置 → easytier 管理”的复用页面。

**结构（垂直，自上而下）**：

1. 标题区：应用名 + 副标题（“检测与安装 easytier”）。
2. 检测结果卡片（卡片样式）：
   - 三行状态：`easytier 命令是否可用` / `安装位置` / `是否在 PATH`
   - 每行右侧状态徽章：✓ 可用 / ✗ 缺失 / ⚠ 不在 PATH
3. 版本选择区：
   - 下拉（ComboBox）：`最新稳定版` / 历史版本列表（GitHub Releases 拉取）
   - 来源单选：`从 GitHub 下载` / `使用应用内置包`（离线时可用）
4. 操作区：
   - 主按钮：`安装并加入 PATH`（安装后自动做 PATH 探测与写入）
   - 次按钮：`仅下载不安装`、`重新探测`
5. 进度区：ProgressBar + 日志 TextArea（下载/解压/校验输出）。
6. 底部：`下一步`（仅在可用后启用）。

**点按逻辑**：

- 点击“重新探测”→ 后台执行探测（`which/where easytier`、`easytier-core --version`、默认目录检查），完成后刷新状态行。
- 选择版本 → 触发版本元数据拉取（GitHub API），显示发布日期/大小/资产列表。
- 点击“安装并加入 PATH”→ 下载 → 解压到默认目录（`~/.easytier/bin` 或 `%LOCALAPPDATA%\easytier\bin`）→ 运行 `easytier-core --version` 冒烟测试 → 写入 PATH → 重新探测 → 更新状态徽章。
- “下一步”仅在“可用”时响应；未完成安装时给出提示。

### 4.3 DashboardView（主目录页）

**结构（BorderPane）**：

- **顶部标题栏（HBox）**：应用名 `AnTierPC` · 弹性空白 · easytier 版本徽章 · 设置按钮（齿轮图标）· 帮助。
- **中部（ScrollPane + VBox 卡片列表）**：
  - 发现模式工具条（HBox）：`自动扫描` / `手动指定` 切换（ToggleButton）+ 刷新按钮 + “全部停止”。
  - 网络/进程卡片（每张卡）：
    - 第一行：网络名（粗体）+ 状态徽章（运行中/已停止/错误）
    - 第二行：`RPC 端口 15888 · 监听 tcp://0.0.0.0:11011 · NO-TUN`（灰色小字）
    - 第三行：`内部/外部 · 本机 IP 10.26.0.2/24`（灰色小字）
    - 右下操作：`打开`（主）、`重启`、`停止`、右键菜单（重命名/删除/查看日志）
- **右下角悬浮按钮（FAB）**：`新建网络`。
- **底部提示条（可选）**：发现结果摘要（“发现 3 个运行中的 core，2 个为本应用管理”）。

**排版规范**：卡片宽约 560–760px，垂直单列（主内容区居中，最大宽 860px），间距 12px；窗口窄于 640px 时卡片撑满。

**点按逻辑**：

- 点击卡片主体 → 进入 NetworkView（若 core 由本应用管理，自动绑定；若是外部 core，进入“只读+运行期管理”模式）。
- 点击 `新建网络` → 弹 NewNetworkWizard；完成后卡片出现在列表并自动启动。
- `自动扫描` → 后台扫 15888–15899 + 解析进程命令行，合并进列表（外部 core 标记来源）。
- `手动指定` → 输入 RPC 地址端口，加入列表。
- `全部停止` → 逐卡确认后停止本应用管理的全部 core。
- 右键菜单：`打开` `重启` `停止` `重命名` `删除（含配置）` `查看日志` `复制 RPC 地址`。

### 4.4 NetworkView（网络编辑 / 管理页）

对应官方 NetworkEditScreen，是本项目最复杂的界面。

**结构（BorderPane）**：

- **顶部操作栏（HBox）**：
  - 返回按钮（←）
  - 网络名（TextField，失焦即保存）
  - 连接/断开主按钮（大、强调色；运行时显示“断开”）
  - 运行状态徽章
- **中部（ScrollPane + VBox 分组）**，自上而下：
  1. **状态卡**（实时，1s 刷新）：
     - 本机 IP / 网段、节点 ID、对端数、路由数、上下行速率（两个小数字+单位）
     - 点击“刷新”立即拉取一次
  2. **基本设置组**：网络名、网络密钥（PasswordField + 显示切换）、虚拟 IP、网段长度、DHCP 开关、主机名。
  3. **连接组**：网络模式（公共服务器/手动/单机）、公共服务器 URL、对端 URL 列表（List + 增删）、监听 URL 列表（List + 增删）、latency_first、dev_name。
  4. **代理组**：代理 CIDR 列表、exit node 开关、no-tun 开关（与“无 TUN + SOCKS5”联动，见 §6.4）、use_smoltcp、disable_ipv6。
  5. **高级组**：enable_kcp_proxy、disable_kcp_input、disable_p2p、bind_device、vpn_portal（WireGuard）相关字段、relay_all_peer_rpc。
  6. **运行期工具组**（只对运行中 core 可用，全部走 CLI）：
     - 端口转发：列表 + 添加（协议/绑定地址/目标地址）+ 删除
     - Mapped Listener：列表 + 添加/删除
     - TCP/UDP 白名单：设置/清空/显示
     - Logger：级别下拉（disabled/error/warning/info/debug/trace）+ 应用
     - Credential：生成（TTL/组/允许中继/允许 CIDR）/ 吊销 / 列表
     - ACL 统计 / Proxy 状态 / VPN Portal 信息：只读展示
  7. **TOML 编辑区**：按钮 `编辑 TOML`（默认收起），展开后为 TextArea + `校验` `保存` `恢复表单` 按钮；保存时显示行级差异（新增/删除/修改，着色）。
- **底部操作栏**：`保存并重启`（主）、`仅保存`、`删除网络`。

**点按逻辑**：

- “连接/断开”主按钮 → 无配置变更则直接启停进程；有未保存变更则先提示保存。
- 选项行“点选项名切换描述”：每行标题可点击，展开/收起该行的说明文字（对齐官方交互）。
- “保存并重启”流程：表单 → `ConfigGenerator` 生成 TOML → 调 `easytier-core --check-config -c tmp.toml`（退出码 0/非 0）→ 失败则高亮错误行并中止 → 成功则停止旧进程、写正式 TOML、启动新进程。
- “编辑 TOML”里点“保存”→ 与表单生成的 TOML 做 diff；以 TOML 为准回填表单（双向同步）。
- 外部 core（非本应用启动）只读：表单禁用，仅运行期工具与状态可用；TOML 编辑仍可生成“建议配置”供用户手动使用。

### 4.5 SettingsView（设置页）

**结构（ScrollPane + 分组，左标签右控件，宽度 ≤ 720px 居中）**：

1. **通用**：主题下拉（浅色/深色/跟随系统）、（可选）语言。
2. **easytier 管理**：
   - 当前版本 + 安装位置（只读）
   - `检查更新` 按钮 → 显示最新版本 → `更新到 x.y.z`（下载替换，保留用户配置）
   - `版本历史` 按钮 → 版本选择对话框（回滚/换版本）
   - `重新探测`、`卸载（移除 PATH 条目，可保留文件）`
3. **服务模式**：安装系统服务 / 卸载 / 启动 / 停止 / 状态（调用 `easytier-cli service`）。
4. **显示与日志**：日志级别、日志目录（打开文件夹按钮）、`打开日志查看器`。
5. **关于**：版本号、许可、GitHub 链接、easytier 版本与许可声明。

### 4.6 AboutView

轻量页：应用图标、名称/版本、简介、依赖致谢（easytier / JavaFX）、开源仓库链接。可并入 SettingsView 的“关于”分组（默认并入，v0.1 不单开页面）。

### 4.7 对话框与向导

| 对话框 | 内容与交互 |
|---|---|
| NewNetworkWizard | 三步：① 网络名 + 密钥 + 模式；② 虚拟子网 + DHCP + 对端 URL；③ 高级（no-tun / exit node / 端口）。最后“创建并启动”。 |
| VersionPickerDialog | 版本列表（发布日期/大小/渠道），单选 → 确认下载 |
| ConfirmDialog | 危险操作统一确认（删除/停止全部/卸载/更新） |
| TomlEditorDialog | TextArea + 校验 + 差异视图（TextFlow 着色） |
| LogViewerDialog | 只读 TextArea，尾部自动跟随，支持过滤级别 |
| InputDialog | 手动指定 RPC 地址等单输入场景 |

### 4.8 托盘菜单

- `显示主界面`（恢复/置顶）
- 网络快速开关子菜单（每网络一项：连接/断开）
- `退出`
- 关闭窗口默认最小化到托盘（设置可改）。

### 4.9 布局与主题规范

- 主题：CSS 文件（light/dark），跟随系统或手动；颜色沿用 AnTier/官方配色的绿色主色。
- 卡片统一：圆角 12px、内边距 14px、hover/按压反馈。
- 间距：组内 8px，组间 16px，页面边距 16–20px。
- 断点：≥960px 主目录卡片双列，否则单列；网络编辑页始终单列分组。
- 字体：系统默认；标题 18sp 加粗、正文 14sp、辅助 12sp 灰色。

### 4.10 点按逻辑汇总表

| 场景 | 交互 |
|---|---|
| 打开网络 | 主键单击卡片 → push NetworkView |
| 返回 | 标题栏 ← 或 Esc → pop 回上一界面（运行中引擎不中断） |
| 新建 | FAB → Wizard → 创建配置并启动 → 自动进入 NetworkView |
| 保存并重启 | 校验失败拦截并提示；成功先停后起 |
| 外部 core | 只读表单 + 运行期工具 + 状态轮询 |
| 版本/更新 | 任何更新前备份当前二进制，失败回滚 |
| 危险操作 | 全部二次确认，删除网络前显示将删除的文件路径 |

---

## 5. 后端设计

### 5.1 AppServices（服务容器）

单例，持有全部服务并负责生命周期：

```java
public final class AppServices {
    SettingsService settings;        // AppSettings（JSON）
    AppStorage storage;              // networks.json + 生成 TOML
    BinaryManager binary;            // easytier 安装/版本/更新
    CoreProcessManager processes;    // 进程表
    CoreDiscovery discovery;         // 发现运行中 core
    CliRunner cli;                   // easytier-cli 封装
    ConfigGenerator configs;         // TOML 生成/校验/差异
    RuntimeService runtime;          // 运行期命令门面
    StatusPoller poller;             // 状态轮询
    ExecutorService workers;         // 后台线程池
    EventBus events;                 // 界面订阅（内部轻量实现）
}
```

所有后台回调通过 `events.emit(...)` + `Platform.runLater` 落到 UI 线程。

### 5.2 BinaryManager（二进制管理）

**探测顺序**：

1. `PATH` 查找：`easytier-core`（Unix `which`，Windows `where`；也直接逐目录检查）；
2. 默认安装位置：`~/.easytier/bin/`（Unix）/ `%LOCALAPPDATA%\easytier\bin\`（Windows）；
3. 应用内置目录（随包分发）。

探测结果为一个 `VersionInfo`：`path / version / inPath / source / arch`。

**版本选择与更新**：

- 从 GitHub Releases API（`repos/EasyTier/EasyTier/releases`）拉取版本列表与资产（按 OS/arch 匹配 `easytier-<os>-<arch>-<ver>.zip/tar.gz` 命名规则）；
- 下载 → 校验 SHA（GitHub 资产摘要或官方 checksums）→ 解压到临时目录 → 冒烟测试（`easytier-core --version`）→ 原子替换（先备份旧二进制）→ 失败自动回滚；
- 支持“应用内置离线包”回退（无网络时）。

**PATH 写入（平台层 PathEditor）**：

- Windows：读写注册表 `HKCU\Environment` 的 `Path`（用户级，免管理员）；变更后广播 `WM_SETTINGCHANGE`；备选 `setx`（注意长度限制 1024）。
- macOS/Linux：向 `~/.zshrc` / `~/.bashrc` / `~/.profile` 追加 `export PATH="$HOME/.easytier/bin:$PATH"`（去重检测）。
- 写入前二次确认；提供“恢复默认”按钮。

### 5.3 CoreProcessManager（进程管理）

- 每网络一个进程：`ProcessBuilder(easytier-core, "-c", netToml)`，工作目录独立，`redirectErrorStream(true)`，输出接到日志管道；
- 进程表：`Map<networkId, CoreInstance>`，记录 `Process`、`portalPort`（启动时固定分配，避免自动端口漂移）、`pid`、启动时间；
- 停止：先 `process.destroy()`，超时 5s 后 `destroyForcibly()`（Windows 注意子进程树，用 `taskkill /T` 或 `ProcessHandle.descendants()`）；
- 退出监听：`process.onExit()` → 更新状态 → UI 事件（“网络已停止（exit=…）”）；支持崩溃自动重启策略（可配置，默认关闭）；
- 重启：保存配置 → 停止 → 启动，保持同一 RPC 端口。

### 5.4 CoreDiscovery（发现运行中的 core）

三种来源合并去重：

1. **本应用管理的进程**（进程表直接可得）；
2. **端口扫描**：尝试 TCP 连接 127.0.0.1:15888–15899，成功即视为一个 core（可选对 `--rpc-portal-whitelist` 命中才确认，v0.1 直接探测）；
3. **进程命令行解析**：枚举 `easytier-core` 进程（Windows `wmic/powershell`，Unix `/proc` 或 `ps -eo args`），解析 `--rpc-portal` / `-c` 参数，得到 portal 与配置文件路径。

手动指定：用户输入 `host:port`（支持远程主机，CLI 走 `-p` 即可）。

发现结果 → `CoreInstance` 列表 → DashboardView 展示；外部 core 标记 `managed=false`。

### 5.5 CliRunner（CLI 封装）

```java
record CliResult(int exitCode, JsonNode json, String rawOut, String rawErr, long elapsedMs) {}

CliResult run(List<String> args, Duration timeout);
// 统一拼装：easytier-cli [-p <portal>] [-i <id>|-n <name>] [-o json] <subcommand...>
```

要点：

- 超时默认 10s，超时 kill 并归类为 `CliTimeoutException`；
- `-o json` 输出用 Jackson 解析；命令不支持 JSON 时回退文本解析；
- 退出码非 0 → 解析 stderr 给出可读错误（映射表：连接失败/实例不存在/参数错误）；
- 并发：同一 core 的命令串行化（每 core 一个队列），避免 RPC 侧混乱；
- 版本差异：启动时探测 `easytier-cli --version`，用能力位开关启用/隐藏命令（如 `credential` 仅高版本显示）。

### 5.6 ConfigGenerator（配置生成与校验）

- `NetworkConfig`（Java 模型，字段与官方 `api_manage.proto` 的 NetworkConfig 对齐）↔ TOML 文本双向转换；
- TOML 模板与官方 `easytier-core` 配置 schema 一致（网络名/密钥/实例 ID/虚拟 IP/监听/对端/代理/exit node/vpn portal/no-tun/日志等），生成的示例可由 `easytier-core --check-config` 通过为验收标准；
- 校验：写临时文件 → `easytier-core --check-config -c <tmp>`（该 flag 已存在于官方 core，退出码 0=通过）→ 解析失败信息定位到字段；
- 差异：`diff` 三态（新增/删除/修改）着色，用于“编辑 TOML”回显；
- 幂等：重复保存不产生漂移（按规范排序键）。

### 5.7 RuntimeService（运行期操作门面）

对“选中 core”提供方法（全部转 CliRunner）：

| 方法 | CLI 命令 |
|---|---|
| `nodeInfo()` / `nodeConfig()` | `node info` / `node config` |
| `peers()` / `routes()` | `peer list` / `route list`（`route dump`） |
| `stats()` / `statsPrometheus()` | `stats show` / `stats prometheus` |
| `addConnector(url)` / `removeConnector(url)` | `connector add/remove` |
| `addPortForward(...)` / `removePortForward(...)` | `port-forward add/remove` |
| `addMappedListener(url)` / `removeMappedListener(url)` | `mapped-listener add/remove` |
| `setWhitelist(tcp, udp)` / `clearWhitelist(...)` / `showWhitelist()` | `whitelist set-tcp/set-udp/clear-*/show` |
| `setLogLevel(level)` / `getLogLevel()` | `logger set/get` |
| `genCredential(...)` / `revokeCredential(...)` / `listCredentials()` | `credential generate/revoke/list` |
| `aclStats()` / `proxyStatus()` / `vpnPortalInfo()` | `acl stats` / `proxy` / `vpn-portal` |
| `stunTest()` | `stun` |
| 服务管理 | `service install/uninstall/status/start/stop` |

### 5.8 StatusPoller（状态轮询）

- 每 1s 对“当前 NetworkView 选中的 core”轮询：`node info` + `peer list` + `route list` + `stats show`；
- 产出 `RuntimeSnapshot`（ip/segment/peers/routes/up/down 速率差值计算）；
- 仅在 UI 可见且进程存活时轮询，其余时间暂停；
- Dashboard 轮询频率 3s（仅状态徽章），进入 NetworkView 升为 1s。

### 5.9 配置持久化（AppStorage）

```
~/.config/AnTierPC/
  settings.json          # 主题/默认安装位置/服务设置/发现模式
  networks.json          # 网络清单：id → {name, toml 路径, portal, managed}
  networks/<id>.toml     # 生成的配置（事实源）
  binaries/              # 下载的压缩包/缓存
  logs/                  # 应用与各 core 日志
```

迁移/备份：更新二进制前自动备份旧文件；删除网络前导出备份（可选）。

### 5.10 平台差异

| 项 | Windows | macOS | Linux |
|---|---|---|---|
| 二进制名 | `easytier-core.exe` / `easytier-cli.exe` | `easytier-core` | `easytier-core` |
| PATH | 注册表 `HKCU\Environment` | `~/.zshrc` 等 | `~/.bashrc` 等 |
| TUN 权限 | 需管理员（提权提示） | 需 root/特权 | 需 root / CAP_NET_ADMIN |
| 进程树终止 | `taskkill /T` | `ProcessHandle` 后代 | `ProcessHandle` 后代 |
| 服务 | Windows Service（官方 service_manager） | launchd | systemd |
| 下载格式 | zip | tar.gz / zip | tar.gz / AppImage 可选 |

---

## 6. 与官方 GUI 的功能对照

| 官方功能 | 官方实现 | AnTierPC 实现 | 差异说明 |
|---|---|---|---|
| 网络 CRUD | 进程内管理 RPC（热加） | 生成 TOML + 每网络一进程 | 编辑需重启该网络；运行期热改项走 CLI |
| 配置编辑（全字段） | Vue 表单 + TOML + 差异 | JavaFX 表单 + TOML + 差异 | 功能等价 |
| 状态展示 | Tauri 事件推送 | 1s 轮询 | 延迟 ≤1s |
| connector / port-forward / mapped-listener / whitelist / logger / credential | 进程内 RPC | `easytier-cli`（同样打 RPC portal） | 等价 |
| 服务模式 | 进程内 service_manager | `easytier-cli service` | 等价 |
| 配置服务器/web client | `--config-server` | 同参数启动 | 等价 |
| 主题/托盘/自启 | Tauri 插件 | JavaFX 自实现 | 等价（自启需平台插件，v0.1 可选） |
| Android VPN 三连接逻辑/包选择 | VpnService | 不支持（PC 无此概念） | 明确非目标 |
| 安装/版本/更新/PATH | 无 | BinaryManager | 本项目新增 |
| 多 core 发现/统一管理 | 无（GUI 只管自己） | CoreDiscovery | 本项目新增 |

### 6.1 已核实的关键事实（源码依据）

- `easytier-core` 提供 `--check-config`：校验 TOML 后退出码 0/非 0（`easytier/src/core.rs` `validate_config`）。
- `easytier-cli` 全局支持 `-o json`（`OutputFormat::Json` + `serde_json::to_string_pretty`）。
- 管理口默认 `127.0.0.1:15888–15899` 自动选空闲端口（`find_free_tcp_port`）；CLI 默认 `-p 127.0.0.1:15888`。
- CLI 子命令（已核实）：`peer`、`connector`、`mapped-listener`、`route`、`node info/config`、`acl stats`、`port-forward`、`whitelist`、`stats`（含 Prometheus）、`logger`、`credential`、`service install/uninstall/status/start/stop`、`stun`、`proxy`、`vpn-portal`、`peer-center`。
- 官方 GUI（Tauri）本身也是“进程内嵌入 core + 通过 RPC 管理”，本项目以 CLI 为边界实现等价能力，避免实现私有 RPC 帧协议。

---

## 7. 数据模型（草案）

```java
class NetworkConfig {           // 与官方 NetworkConfig 字段对齐
  String instanceId; String networkName; String networkSecret;
  String virtualIpv4; int networkLength; boolean dhcp; String hostname;
  String mode;                  // PUBLIC_SERVER / MANUAL / STANDALONE
  String publicServerUrl; List<String> peerUrls; List<String> listenerUrls;
  List<String> proxyCidrs; boolean enableExitNode; boolean noTun;
  boolean useSmoltcp; boolean disableIpv6; boolean enableKcpProxy;
  boolean disableKcpInput; boolean disableP2p; boolean bindDevice;
  boolean latencyFirst; String devName;
  boolean enableVpnPortal; int vpnPortalListenPort;
  String vpnPortalClientNetworkAddr; int vpnPortalClientNetworkLen;
  boolean relayAllPeerRpc;
  // 运行期：portForwards / mappedListeners / whitelist 由 CLI 管理，不入 TOML 事实源（可选持久化快照）
}

class CoreInstance {
  String id; String name; Path tomlPath; Path logPath;
  boolean managed; Process process; long pid;
  String portalAddress;          // 127.0.0.1:15888
  InstanceStatus status;         // RUNNING / STOPPED / ERROR / EXTERNAL
  long startedAt; Integer restartCount;
}

class RuntimeSnapshot {
  String virtualIp; int networkLength; String nodeId;
  List<PeerInfo> peers; List<RouteInfo> routes;
  long rxBytes; long txBytes; double rxRate; double txRate; // 差值计算
}

class VersionInfo { String path; String version; boolean inPath; String source; }
class AppSettings { String theme; String logLevel; boolean closeToTray; String binaryDir; }
```

---

## 8. 线程模型与并发

- **UI 线程**：只做 JavaFX 渲染与交互；所有耗时操作提交后台。
- **Worker 池**：`Executors.newCachedThreadPool`（或虚拟线程）承载 CLI/下载/进程操作。
- **轮询线程**：`ScheduledExecutorService`，按当前页面切换频率。
- **每 core 命令队列**：同一 core 的 CLI 调用串行（`LinkedBlockingQueue` + 单 worker），避免并发写 RPC。
- **事件总线**：内部 `EventBus`（订阅/发布），发布端任意线程，`Platform.runLater` 切到 UI。
- **竞态**：停止进程与轮询并发时，以进程表状态为权威，轮询先查状态再执行。

---

## 9. 错误处理与日志

- 统一错误模型：`AnTierException{code, message, cause, recoverable}`，UI 层按 `recoverable` 决定弹窗或提示；
- CLI 错误映射表：连接失败（core 未运行）→ 提示“该网络未运行”；实例不存在 → 刷新后重试；权限不足 → 引导管理员/提权说明；
- 日志：应用日志（`logs/app.log`，滚动）+ 每 core 日志（`logs/<id>.log`）；LogViewer 可跟随尾部；
- 崩溃恢复：启动时清理上次残留进程句柄与临时文件；配置校验失败不覆盖旧 TOML（先写 `.new`，通过后原子替换）。

---

## 10. 安全与权限

- PATH 写入、二进制替换、服务安装均为敏感操作：先展示将要执行的具体命令与路径，用户确认；
- 下载校验 SHA；更新前备份可回滚；
- 远程 `host:port` 手动指定会提示安全风险（CLI 走明文 TCP，仅限可信网络）；
- TUN 需要管理员/root：检测失败时提示两种出路——以管理员运行，或改用 `no-tun + SOCKS5` 模式；
- 网络密钥等敏感字段在 UI 中默认掩码。

---

## 11. 里程碑与实施顺序

| 里程碑 | 内容 | 验收 |
|---|---|---|
| M0 骨架 | Gradle 工程、AppServices、EventBus、主题、Scene 导航 | 空窗口可启动、主题切换 |
| M1 二进制管理 | 探测/下载/解压/冒烟测试/PATH/版本列表/更新回滚 | 一台干净机器从零装到可用 |
| M2 进程与 CLI | CoreProcessManager、CliRunner、`-o json` 解析、发现 | Dashboard 能列出并启停 core |
| M3 配置与网络 | ConfigGenerator、`--check-config` 校验、NewNetworkWizard、NetworkView 表单 | 从 UI 创建并连接一个真实网络 |
| M4 全功能管理 | 运行期工具组、状态卡、TOML 差异、服务管理、credential | 与官方 GUI 功能对照表全绿 |
| M5 打磨 | 更新、托盘、日志查看、打包（jpackage）、错误处理完善 | 发布安装包三平台可跑 |

---

## 12. 风险与取舍

| 风险 | 影响 | 对策 |
|---|---|---|
| CLI 随版本变化 | 命令/输出字段漂移 | 版本能力位开关 + 集成冒烟测试 |
| 轮询开销 | 状态刷新延迟、CPU | 按页面切换频率；数据量小，可接受 |
| 编辑=重启 | 修改网络配置会短暂断网 | 明确 UI 提示；运行期热改项仍不停机 |
| PATH/提权平台差异 | Windows/Unix 行为不同 | 平台层隔离 + 用户确认 + 回滚 |
| TUN 权限 | 普通用户无法建 TUN | 管理员提示 + no-tun/SOCKS5 兜底 |
| 配置 schema 跟随官方演进 | TOML 字段增改 | 以 `--check-config` 为回归门禁，更新时对照文档 |

---

## 13. 附录

### 13.1 easytier-cli 命令速查（已核实，均支持 `-p <portal>` 与 `-o json`）

```text
peer list | ipv6 | list-foreign | list-global-foreign
connector add <url> | remove <url> | list
mapped-listener add <url> | remove <url> | list
route list | dump
node info | config
acl stats
port-forward add <tcp|udp> <bind> <dst> | remove <tcp|udp> <bind> [dst] | list
whitelist set-tcp <ports> | set-udp <ports> | clear-tcp | clear-udp | show
stats show | prometheus
logger get | set <level>
credential generate --ttl <s> [--credential-id ..] [--groups ..] [--allow-relay] [--allowed-proxy-cidrs ..] [--reusable]
         | revoke <id> | list
service install | uninstall | status | start | stop
stun | proxy | vpn-portal | peer-center
```

### 13.2 easytier-core 关键启动参数（已核实）

```text
-c, --config-file <FILE>       # 可多个，一进程多实例
    --config-dir <DIR>
    --check-config             # 仅校验配置，退出码 0/非 0
    --rpc-portal <ADDR>        # 默认自动选 15888-15899
    --rpc-portal-whitelist <CIDR>
    --listen <URL>             # 默认 tcp://0.0.0.0:11010（多进程需改）
    --no-listener
    --no-tun
    --dev-name <NAME>
    --config-server <URL>      # web client / 配置服务器模式
    --file-log-dir / --file-log-level / --file-log-size-mb / --file-log-count
```

### 13.3 多进程不冲突清单（运维要点）

1. 每网络独立 `listeners` 端口（或 `--no-listener`）；
2. RPC portal 显式分配（本项目统一分配，避免自动端口漂移）；
3. `dev_name` 不显式设置或全局唯一；
4. 各网络虚拟子网不重叠；
5. 日志目录/文件各自独立。

---

*本文档为设计稿；实现过程中如发现官方 CLI/配置 schema 变化，以 `easytier-core --help`、`easytier-cli --help` 与官方文档为准，并回填本指南。*
