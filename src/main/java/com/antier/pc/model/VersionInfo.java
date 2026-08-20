package com.antier.pc.model;

/** easytier 二进制探测结果。 */
public final class VersionInfo {
    private String corePath = "";
    private String cliPath = "";
    private String version = "";
    private boolean inPath;
    private String source = ""; // PATH / DEFAULT_DIR / BUNDLED / NONE

    public boolean isAvailable() {
        return !corePath.isEmpty() || !cliPath.isEmpty();
    }

    public String getCorePath() {
        return corePath;
    }

    public void setCorePath(String corePath) {
        this.corePath = corePath;
    }

    public String getCliPath() {
        return cliPath;
    }

    public void setCliPath(String cliPath) {
        this.cliPath = cliPath;
    }

    public String getVersion() {
        return version;
    }

    public void setVersion(String version) {
        this.version = version;
    }

    public boolean isInPath() {
        return inPath;
    }

    public void setInPath(boolean inPath) {
        this.inPath = inPath;
    }

    public String getSource() {
        return source;
    }

    public void setSource(String source) {
        this.source = source;
    }
}
