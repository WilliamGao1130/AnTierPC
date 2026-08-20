package com.antier.pc.easytier;

import com.antier.pc.model.NetworkConfig;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * NetworkConfig ↔ easytier TOML；校验交给官方 easytier-core --check-config。
 * TOML schema 依据 easytier-core/src/config/toml.rs 的 Config 结构。
 */
public final class ConfigGenerator {

    /** 生成 TOML 文本。 */
    public static String toToml(NetworkConfig cfg) {
        StringBuilder sb = new StringBuilder();
        if (!blank(cfg.getHostname())) {
            sb.append("hostname = ").append(q(cfg.getHostname())).append('\n');
        }
        if (!blank(cfg.getInstanceName())) {
            sb.append("instance_name = ").append(q(cfg.getInstanceName())).append('\n');
        }
        if (!blank(cfg.getIpv4())) {
            sb.append("ipv4 = ").append(q(cfg.getIpv4())).append('\n');
        }
        if (cfg.isDhcp()) {
            sb.append("dhcp = true\n");
        }

        sb.append("\n[network_identity]\n");
        sb.append("network_name = ").append(q(cfg.getNetworkName())).append('\n');
        if (!blank(cfg.getNetworkSecret())) {
            sb.append("network_secret = ").append(q(cfg.getNetworkSecret())).append('\n');
        }

        if (!cfg.getListeners().isEmpty()) {
            sb.append("\nlisteners = [");
            joinQuoted(sb, cfg.getListeners());
            sb.append("]\n");
        }
        if (!cfg.getProxyCidrs().isEmpty()) {
            sb.append("\n[[proxy_network]]\n");
            for (String cidr : cfg.getProxyCidrs()) {
                if (blank(cidr)) {
                    continue;
                }
                sb.append("cidr = ").append(q(cidr)).append('\n');
                break;
            }
            for (int i = 1; i < cfg.getProxyCidrs().size(); i++) {
                if (blank(cfg.getProxyCidrs().get(i))) {
                    continue;
                }
                sb.append("\n[[proxy_network]]\n");
                sb.append("cidr = ").append(q(cfg.getProxyCidrs().get(i))).append('\n');
            }
        }
        if (!cfg.getPeers().isEmpty()) {
            for (String uri : cfg.getPeers()) {
                if (blank(uri)) {
                    continue;
                }
                sb.append("\n[[peer]]\n");
                sb.append("uri = ").append(q(uri)).append('\n');
            }
        }
        if (cfg.isEnableVpnPortal()) {
            sb.append("\n[vpn_portal_config]\n");
            sb.append("client_cidr = ").append(q(cfg.getVpnPortalClientNetworkAddr()
                    + "/" + cfg.getVpnPortalClientNetworkLen())).append('\n');
            sb.append("wireguard_listen = ").append(q("0.0.0.0:" + cfg.getVpnPortalListenPort()))
                    .append('\n');
        }

        sb.append("\n[flags]\n");
        sb.append("no_tun = ").append(cfg.isNoTun()).append('\n');
        sb.append("enable_exit_node = ").append(cfg.isEnableExitNode()).append('\n');
        sb.append("use_smoltcp = ").append(cfg.isUseSmoltcp()).append('\n');
        sb.append("enable_ipv6 = ").append(!cfg.isDisableIpv6()).append('\n');
        sb.append("enable_kcp_proxy = ").append(cfg.isEnableKcpProxy()).append('\n');
        sb.append("disable_p2p = ").append(cfg.isDisableP2p()).append('\n');
        sb.append("latency_first = ").append(cfg.isLatencyFirst()).append('\n');
        sb.append("bind_device = ").append(cfg.isBindDevice()).append('\n');
        sb.append("relay_all_peer_rpc = ").append(cfg.isRelayAllPeerRpc()).append('\n');
        if (!blank(cfg.getDevName())) {
            sb.append("dev_name = ").append(q(cfg.getDevName())).append('\n');
        }
        return sb.toString();
    }

    /** 用官方 easytier-core --check-config 校验 TOML；返回错误文本，null 表示通过。 */
    public static String validate(String corePath, String toml) {
        Path tmp = null;
        try {
            tmp = Files.createTempFile("antierpc-config-", ".toml");
            Files.writeString(tmp, toml, StandardCharsets.UTF_8);
            List<String> cmd = new ArrayList<>();
            cmd.add(corePath);
            cmd.add("--check-config");
            cmd.add("-c");
            cmd.add(tmp.toString());
            Process p = new ProcessBuilder(cmd).redirectErrorStream(true).start();
            byte[] out = p.getInputStream().readAllBytes();
            boolean done = p.waitFor(20, java.util.concurrent.TimeUnit.SECONDS);
            if (!done) {
                p.destroyForcibly();
                return "配置校验超时";
            }
            String text = new String(out, StandardCharsets.UTF_8).trim();
            if (p.exitValue() == 0) {
                return null;
            }
            return text.isEmpty() ? "配置校验失败（exit=" + p.exitValue() + "）" : text;
        } catch (IOException e) {
            return "配置校验执行失败: " + e.getMessage();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return "配置校验被中断";
        } finally {
            if (tmp != null) {
                try {
                    Files.deleteIfExists(tmp);
                } catch (IOException ignored) {
                    // 忽略清理失败
                }
            }
        }
    }

    private static void joinQuoted(StringBuilder sb, List<String> items) {
        boolean first = true;
        for (String item : items) {
            if (blank(item)) {
                continue;
            }
            if (!first) {
                sb.append(", ");
            }
            sb.append(q(item));
            first = false;
        }
    }

    private static String q(String s) {
        return "\"" + (s == null ? "" : s.replace("\\", "\\\\").replace("\"", "\\\"")) + "\"";
    }

    private static boolean blank(String s) {
        return s == null || s.trim().isEmpty();
    }
}
