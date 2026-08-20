package com.antier.pc.model;

import java.nio.file.Path;

/** 一个 easytier-core 进程实例（本应用管理或外部发现）。 */
public final class CoreInstance {
    public enum Status {
        RUNNING,
        STOPPED,
        ERROR,
        EXTERNAL
    }

    private String id;
    private String name;
    private Path tomlPath;
    private Path logPath;
    private boolean managed;
    private Process process;
    private long pid;
    private String portalAddress;
    private Status status = Status.STOPPED;
    private long startedAt;
    private String lastError = "";

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public Path getTomlPath() {
        return tomlPath;
    }

    public void setTomlPath(Path tomlPath) {
        this.tomlPath = tomlPath;
    }

    public Path getLogPath() {
        return logPath;
    }

    public void setLogPath(Path logPath) {
        this.logPath = logPath;
    }

    public boolean isManaged() {
        return managed;
    }

    public void setManaged(boolean managed) {
        this.managed = managed;
    }

    public Process getProcess() {
        return process;
    }

    public void setProcess(Process process) {
        this.process = process;
    }

    public long getPid() {
        return pid;
    }

    public void setPid(long pid) {
        this.pid = pid;
    }

    public String getPortalAddress() {
        return portalAddress;
    }

    public void setPortalAddress(String portalAddress) {
        this.portalAddress = portalAddress;
    }

    public Status getStatus() {
        return status;
    }

    public void setStatus(Status status) {
        this.status = status;
    }

    public long getStartedAt() {
        return startedAt;
    }

    public void setStartedAt(long startedAt) {
        this.startedAt = startedAt;
    }

    public String getLastError() {
        return lastError;
    }

    public void setLastError(String lastError) {
        this.lastError = lastError;
    }
}
