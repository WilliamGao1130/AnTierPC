package com.antier.pc.model;

import com.fasterxml.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.List;

/** 一次轮询的运行状态快照（node/peer/route 的 JSON 摘要）。 */
public final class RuntimeSnapshot {
    private String virtualIp = "";
    private String nodeId = "";
    private int peerCount;
    private int routeCount;
    private final List<String> peerNames = new ArrayList<>();
    private final List<String> routes = new ArrayList<>();
    private JsonNode nodeInfo;
    private JsonNode peerInfo;
    private JsonNode routeInfo;
    private JsonNode stats;
    private long rxBytes;
    private long txBytes;
    private long lastSampleAt;

    public String getVirtualIp() {
        return virtualIp;
    }

    public void setVirtualIp(String virtualIp) {
        this.virtualIp = virtualIp;
    }

    public String getNodeId() {
        return nodeId;
    }

    public void setNodeId(String nodeId) {
        this.nodeId = nodeId;
    }

    public int getPeerCount() {
        return peerCount;
    }

    public void setPeerCount(int peerCount) {
        this.peerCount = peerCount;
    }

    public int getRouteCount() {
        return routeCount;
    }

    public void setRouteCount(int routeCount) {
        this.routeCount = routeCount;
    }

    public List<String> getPeerNames() {
        return peerNames;
    }

    public List<String> getRoutes() {
        return routes;
    }

    public JsonNode getNodeInfo() {
        return nodeInfo;
    }

    public void setNodeInfo(JsonNode nodeInfo) {
        this.nodeInfo = nodeInfo;
    }

    public JsonNode getPeerInfo() {
        return peerInfo;
    }

    public void setPeerInfo(JsonNode peerInfo) {
        this.peerInfo = peerInfo;
    }

    public JsonNode getRouteInfo() {
        return routeInfo;
    }

    public void setRouteInfo(JsonNode routeInfo) {
        this.routeInfo = routeInfo;
    }

    public JsonNode getStats() {
        return stats;
    }

    public void setStats(JsonNode stats) {
        this.stats = stats;
    }

    public long getRxBytes() {
        return rxBytes;
    }

    public void setRxBytes(long rxBytes) {
        this.rxBytes = rxBytes;
    }

    public long getTxBytes() {
        return txBytes;
    }

    public void setTxBytes(long txBytes) {
        this.txBytes = txBytes;
    }

    public long getLastSampleAt() {
        return lastSampleAt;
    }

    public void setLastSampleAt(long lastSampleAt) {
        this.lastSampleAt = lastSampleAt;
    }
}
