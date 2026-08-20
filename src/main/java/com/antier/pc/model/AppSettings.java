package com.antier.pc.model;

/** 应用设置（settings.json 持久化）。 */
public final class AppSettings {
    private String theme = "SYSTEM"; // LIGHT / DARK / SYSTEM
    private boolean closeToTray = true;
    private int portalBasePort = 15888;
    private String binaryDir = "";
    private boolean autoDiscover = true;

    public String getTheme() {
        return theme;
    }

    public void setTheme(String theme) {
        this.theme = theme;
    }

    public boolean isCloseToTray() {
        return closeToTray;
    }

    public void setCloseToTray(boolean closeToTray) {
        this.closeToTray = closeToTray;
    }

    public int getPortalBasePort() {
        return portalBasePort;
    }

    public void setPortalBasePort(int portalBasePort) {
        this.portalBasePort = portalBasePort;
    }

    public String getBinaryDir() {
        return binaryDir;
    }

    public void setBinaryDir(String binaryDir) {
        this.binaryDir = binaryDir;
    }

    public boolean isAutoDiscover() {
        return autoDiscover;
    }

    public void setAutoDiscover(boolean autoDiscover) {
        this.autoDiscover = autoDiscover;
    }
}
