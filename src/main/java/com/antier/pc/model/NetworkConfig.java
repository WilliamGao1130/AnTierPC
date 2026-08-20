package com.antier.pc.model;

import java.util.ArrayList;
import java.util.List;

/** 网络配置（与 easytier TOML 字段对齐，子集覆盖 v0.1 常用项）。 */
public final class NetworkConfig {
    private String id = "";
    private String instanceName = "";
    private String networkName = "";
    private String networkSecret = "";
    private String ipv4 = "10.144.144.1";
    private boolean dhcp;
    private String hostname = "";
    private final List<String> listeners = new ArrayList<>();
    private final List<String> peers = new ArrayList<>();
    private final List<String> proxyCidrs = new ArrayList<>();
    private boolean noTun;
    private boolean enableExitNode;
    private boolean useSmoltcp;
    private boolean disableIpv6;
    private boolean enableKcpProxy;
    private boolean disableP2p;
    private boolean latencyFirst;
    private boolean bindDevice = true;
    private String devName = "";
    private boolean enableVpnPortal;
    private int vpnPortalListenPort = 52880;
    private String vpnPortalClientNetworkAddr = "10.147.147.1";
    private int vpnPortalClientNetworkLen = 24;
    private boolean relayAllPeerRpc;

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getInstanceName() {
        return instanceName;
    }

    public void setInstanceName(String instanceName) {
        this.instanceName = instanceName;
    }

    public String getNetworkName() {
        return networkName;
    }

    public void setNetworkName(String networkName) {
        this.networkName = networkName;
    }

    public String getNetworkSecret() {
        return networkSecret;
    }

    public void setNetworkSecret(String networkSecret) {
        this.networkSecret = networkSecret;
    }

    public String getIpv4() {
        return ipv4;
    }

    public void setIpv4(String ipv4) {
        this.ipv4 = ipv4;
    }

    public boolean isDhcp() {
        return dhcp;
    }

    public void setDhcp(boolean dhcp) {
        this.dhcp = dhcp;
    }

    public String getHostname() {
        return hostname;
    }

    public void setHostname(String hostname) {
        this.hostname = hostname;
    }

    public List<String> getListeners() {
        return listeners;
    }

    public List<String> getPeers() {
        return peers;
    }

    public List<String> getProxyCidrs() {
        return proxyCidrs;
    }

    public boolean isNoTun() {
        return noTun;
    }

    public void setNoTun(boolean noTun) {
        this.noTun = noTun;
    }

    public boolean isEnableExitNode() {
        return enableExitNode;
    }

    public void setEnableExitNode(boolean enableExitNode) {
        this.enableExitNode = enableExitNode;
    }

    public boolean isUseSmoltcp() {
        return useSmoltcp;
    }

    public void setUseSmoltcp(boolean useSmoltcp) {
        this.useSmoltcp = useSmoltcp;
    }

    public boolean isDisableIpv6() {
        return disableIpv6;
    }

    public void setDisableIpv6(boolean disableIpv6) {
        this.disableIpv6 = disableIpv6;
    }

    public boolean isEnableKcpProxy() {
        return enableKcpProxy;
    }

    public void setEnableKcpProxy(boolean enableKcpProxy) {
        this.enableKcpProxy = enableKcpProxy;
    }

    public boolean isDisableP2p() {
        return disableP2p;
    }

    public void setDisableP2p(boolean disableP2p) {
        this.disableP2p = disableP2p;
    }

    public boolean isLatencyFirst() {
        return latencyFirst;
    }

    public void setLatencyFirst(boolean latencyFirst) {
        this.latencyFirst = latencyFirst;
    }

    public boolean isBindDevice() {
        return bindDevice;
    }

    public void setBindDevice(boolean bindDevice) {
        this.bindDevice = bindDevice;
    }

    public String getDevName() {
        return devName;
    }

    public void setDevName(String devName) {
        this.devName = devName;
    }

    public boolean isEnableVpnPortal() {
        return enableVpnPortal;
    }

    public void setEnableVpnPortal(boolean enableVpnPortal) {
        this.enableVpnPortal = enableVpnPortal;
    }

    public int getVpnPortalListenPort() {
        return vpnPortalListenPort;
    }

    public void setVpnPortalListenPort(int vpnPortalListenPort) {
        this.vpnPortalListenPort = vpnPortalListenPort;
    }

    public String getVpnPortalClientNetworkAddr() {
        return vpnPortalClientNetworkAddr;
    }

    public void setVpnPortalClientNetworkAddr(String vpnPortalClientNetworkAddr) {
        this.vpnPortalClientNetworkAddr = vpnPortalClientNetworkAddr;
    }

    public int getVpnPortalClientNetworkLen() {
        return vpnPortalClientNetworkLen;
    }

    public void setVpnPortalClientNetworkLen(int vpnPortalClientNetworkLen) {
        this.vpnPortalClientNetworkLen = vpnPortalClientNetworkLen;
    }

    public boolean isRelayAllPeerRpc() {
        return relayAllPeerRpc;
    }

    public void setRelayAllPeerRpc(boolean relayAllPeerRpc) {
        this.relayAllPeerRpc = relayAllPeerRpc;
    }

    public NetworkConfig copy() {
        NetworkConfig c = new NetworkConfig();
        c.id = id;
        c.instanceName = instanceName;
        c.networkName = networkName;
        c.networkSecret = networkSecret;
        c.ipv4 = ipv4;
        c.dhcp = dhcp;
        c.hostname = hostname;
        c.listeners.addAll(listeners);
        c.peers.addAll(peers);
        c.proxyCidrs.addAll(proxyCidrs);
        c.noTun = noTun;
        c.enableExitNode = enableExitNode;
        c.useSmoltcp = useSmoltcp;
        c.disableIpv6 = disableIpv6;
        c.enableKcpProxy = enableKcpProxy;
        c.disableP2p = disableP2p;
        c.latencyFirst = latencyFirst;
        c.bindDevice = bindDevice;
        c.devName = devName;
        c.enableVpnPortal = enableVpnPortal;
        c.vpnPortalListenPort = vpnPortalListenPort;
        c.vpnPortalClientNetworkAddr = vpnPortalClientNetworkAddr;
        c.vpnPortalClientNetworkLen = vpnPortalClientNetworkLen;
        c.relayAllPeerRpc = relayAllPeerRpc;
        return c;
    }
}
