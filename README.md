# AnTierPC

PC 端 EasyTier 图形管理工具（JavaFX + Java + easytier 命令行）。

## 已实现（v0.1 核心）

- easytier 探测 / 下载 / 安装 / PATH / 版本选择与更新（GitHub Releases）
- 多 core 进程管理：启动 / 停止 / 重启 / 日志管道 / 退出监听
- core 发现：端口扫描 15888–15899 + 进程命令行解析 + 手动指定
- 网络配置：TOML 生成（schema 与官方一致）+ `easytier-core --check-config` 校验
- 运行期管理（CLI `-o json`）：node / peer / route / stats / connector / port-forward / whitelist / logger
- JavaFX 界面：安装引导、主目录卡片列表、网络管理（状态/表单/TOML/工具/日志）、设置
- 无界面冒烟测试：`./gradlew smoke`（探测→校验→启动 no-tun core→CLI 查询→停止）

完整设计文档见 [GUIDE.md](GUIDE.md)。

## 构建与运行

```bash
./gradlew run        # 启动图形界面
./gradlew smoke      # 无界面端到端冒烟测试
```

要求 JDK 21。
