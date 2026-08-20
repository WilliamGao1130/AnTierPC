package com.antier.pc.easytier;

import com.antier.pc.model.CliResult;
import com.antier.pc.model.RuntimeSnapshot;
import com.fasterxml.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * 对选中 core 的运行期操作门面（全部转 easytier-cli -o json）。
 */
public final class RuntimeService {

    private final CliRunner cli;

    public RuntimeService(CliRunner cli) {
        this.cli = cli;
    }

    public CliResult nodeInfo(String portal) {
        return cli.run(portal, List.of("node", "info"));
    }

    public CliResult nodeConfig(String portal) {
        return cli.run(portal, List.of("node", "config"));
    }

    public CliResult peers(String portal) {
        return cli.run(portal, List.of("peer", "list"));
    }

    public CliResult routes(String portal) {
        return cli.run(portal, List.of("route", "list"));
    }

    public CliResult stats(String portal) {
        return cli.run(portal, List.of("stats", "show"));
    }

    public CliResult statsPrometheus(String portal) {
        return cli.run(portal, List.of("stats", "prometheus"));
    }

    public CliResult addConnector(String portal, String url) {
        return cli.run(portal, List.of("connector", "add", url));
    }

    public CliResult removeConnector(String portal, String url) {
        return cli.run(portal, List.of("connector", "remove", url));
    }

    public CliResult connectors(String portal) {
        return cli.run(portal, List.of("connector", "list"));
    }

    public CliResult addPortForward(String portal, String proto, String bind, String dst) {
        return cli.run(portal, List.of("port-forward", "add", proto, bind, dst));
    }

    public CliResult removePortForward(String portal, String proto, String bind) {
        return cli.run(portal, List.of("port-forward", "remove", proto, bind));
    }

    public CliResult portForwards(String portal) {
        return cli.run(portal, List.of("port-forward", "list"));
    }

    public CliResult addMappedListener(String portal, String url) {
        return cli.run(portal, List.of("mapped-listener", "add", url));
    }

    public CliResult removeMappedListener(String portal, String url) {
        return cli.run(portal, List.of("mapped-listener", "remove", url));
    }

    public CliResult mappedListeners(String portal) {
        return cli.run(portal, List.of("mapped-listener", "list"));
    }

    public CliResult setWhitelist(String portal, String tcp, String udp) {
        if (tcp != null && !tcp.isBlank()) {
            cli.run(portal, List.of("whitelist", "set-tcp", tcp));
        }
        if (udp != null && !udp.isBlank()) {
            cli.run(portal, List.of("whitelist", "set-udp", udp));
        }
        return whitelist(portal);
    }

    public CliResult whitelist(String portal) {
        return cli.run(portal, List.of("whitelist", "show"));
    }

    public CliResult setLogLevel(String portal, String level) {
        return cli.run(portal, List.of("logger", "set", level));
    }

    public CliResult getLogLevel(String portal) {
        return cli.run(portal, List.of("logger", "get"));
    }

    public CliResult aclStats(String portal) {
        return cli.run(portal, List.of("acl", "stats"));
    }

    public CliResult proxyStatus(String portal) {
        return cli.run(portal, List.of("proxy"));
    }

    public CliResult vpnPortal(String portal) {
        return cli.run(portal, List.of("vpn-portal"));
    }

    public CliResult stun(String portal) {
        return cli.run(portal, List.of("stun"));
    }

    public CliResult service(String... args) {
        List<String> cmd = new ArrayList<>();
        cmd.add("service");
        for (String a : args) {
            cmd.add(a);
        }
        return cli.run(null, cmd);
    }

    /** 合并 node/peer/route/stats 到快照（尽力而为，缺哪个字段都不抛错）。 */
    public RuntimeSnapshot snapshot(String portal) {
        RuntimeSnapshot snap = new RuntimeSnapshot();
        CliResult node = nodeInfo(portal);
        if (node.ok() && node.getJson() != null) {
            snap.setNodeInfo(node.getJson());
            JsonNode n = node.getJson();
            snap.setVirtualIp(firstText(n, "virtual_ipv4", "ipv4", "virtual_ip"));
            snap.setNodeId(firstText(n, "peer_id", "node_id", "id"));
        }
        CliResult peers = peers(portal);
        if (peers.ok() && peers.getJson() != null) {
            snap.setPeerInfo(peers.getJson());
            int count = 0;
            JsonNode arr = peers.getJson();
            if (arr.isArray()) {
                count = arr.size();
                for (JsonNode p : arr) {
                    snap.getPeerNames().add(p.path("hostname").asText(
                            p.path("peer_id").asText("peer")));
                }
            } else if (arr.path("peers").isArray()) {
                count = arr.path("peers").size();
            }
            snap.setPeerCount(count);
        }
        CliResult routes = routes(portal);
        if (routes.ok() && routes.getJson() != null) {
            snap.setRouteInfo(routes.getJson());
            JsonNode arr = routes.getJson();
            int count = 0;
            if (arr.isArray()) {
                count = arr.size();
                for (JsonNode r : arr) {
                    snap.getRoutes().add(r.path("cidr").asText(r.toString()));
                }
            }
            snap.setRouteCount(count);
        }
        CliResult stats = stats(portal);
        if (stats.ok() && stats.getJson() != null) {
            snap.setStats(stats.getJson());
        }
        return snap;
    }

    private static String firstText(JsonNode n, String... keys) {
        for (String key : keys) {
            JsonNode v = n.get(key);
            if (v != null && !v.isNull() && !v.asText().isBlank()) {
                return v.asText();
            }
        }
        if (n.isObject()) {
            Iterator<Map.Entry<String, JsonNode>> it = n.fields();
            while (it.hasNext()) {
                Map.Entry<String, JsonNode> e = it.next();
                if (!e.getValue().isContainerNode()) {
                    String t = e.getValue().asText();
                    if (!t.isBlank()) {
                        return t;
                    }
                }
            }
        }
        return "";
    }
}
