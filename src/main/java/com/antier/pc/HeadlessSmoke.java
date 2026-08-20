package com.antier.pc;

import com.antier.pc.easytier.BinaryManager;
import com.antier.pc.easytier.CliRunner;
import com.antier.pc.easytier.ConfigGenerator;
import com.antier.pc.easytier.CoreProcessManager;
import com.antier.pc.easytier.RuntimeService;
import com.antier.pc.model.CliResult;
import com.antier.pc.model.NetworkConfig;
import com.antier.pc.model.VersionInfo;

import java.nio.file.Files;
import java.nio.file.Path;

/**
 * 无界面冒烟测试（gradlew smoke）：
 * 1. 探测 easytier；2. 生成 TOML 并 --check-config 校验；
 * 3. 启动 no-tun core；4. easytier-cli node info/peer list 查询；5. 停止。
 * 未安装 easytier 时仅打印探测结果。
 */
public final class HeadlessSmoke {

    public static void main(String[] args) throws Exception {
        BinaryManager binary = new BinaryManager();
        VersionInfo info = binary.probe();
        System.out.println("[probe] available=" + info.isAvailable()
                + " version=" + info.getVersion()
                + " core=" + info.getCorePath()
                + " cli=" + info.getCliPath()
                + " source=" + info.getSource());

        if (!info.isAvailable()) {
            System.out.println("[skip] easytier 未安装，跳过端到端部分（可用 SetupView 安装）");
            return;
        }

        // 1) 配置生成 + 校验
        NetworkConfig cfg = new NetworkConfig();
        cfg.setInstanceName("smoke-instance");
        cfg.setNetworkName("smoke-net");
        cfg.setNetworkSecret("smoke-secret");
        cfg.setIpv4("10.199.199.1");
        cfg.setNoTun(true);
        cfg.getListeners().add("tcp://0.0.0.0:21010");
        String toml = ConfigGenerator.toToml(cfg);
        System.out.println("[toml]\n" + toml);
        String err = ConfigGenerator.validate(info.getCorePath(), toml);
        if (err != null) {
            System.out.println("[check-config] FAILED: " + err);
            return;
        }
        System.out.println("[check-config] OK");

        // 2) 启动 no-tun core（不需要 TUN 权限）
        Path tmp = Files.createTempDirectory("antierpc-smoke-");
        CoreProcessManager mgr = new CoreProcessManager(info.getCorePath(), tmp);
        String portal = "127.0.0.1:15888";
        mgr.start("smoke", "smoke-net", cfg, portal);
        System.out.println("[start] pid=" + mgr.get("smoke").getPid() + " portal=" + portal);
        Thread.sleep(2500);

        // 3) CLI 查询
        CliRunner cli = new CliRunner(info.getCliPath().isEmpty()
                ? info.getCorePath().replace("easytier-core", "easytier-cli")
                : info.getCliPath());
        RuntimeService runtime = new RuntimeService(cli);
        CliResult node = runtime.nodeInfo(portal);
        System.out.println("[node info] ok=" + node.ok() + " exit=" + node.getExitCode());
        System.out.println("  json=" + (node.getJson() == null ? node.getRawOut().trim() : node.getJson().toString()));
        CliResult peers = runtime.peers(portal);
        System.out.println("[peer list] ok=" + peers.ok() + " json="
                + (peers.getJson() == null ? peers.getRawOut().trim() : peers.getJson().toString()));
        CliResult routes = runtime.routes(portal);
        System.out.println("[route list] ok=" + routes.ok());
        CliResult stats = runtime.stats(portal);
        System.out.println("[stats] ok=" + stats.ok() + " exit=" + stats.getExitCode());

        // 4) 停止
        mgr.stop("smoke");
        System.out.println("[stop] done");
        mgr.shutdown();
        System.out.println("[smoke] PASS");
    }
}
