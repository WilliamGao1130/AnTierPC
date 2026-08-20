package com.antier.pc.model;

import com.fasterxml.jackson.databind.JsonNode;

/** CLI 执行结果。 */
public final class CliResult {
    private final int exitCode;
    private final JsonNode json;
    private final String rawOut;
    private final String rawErr;
    private final long elapsedMs;

    public CliResult(int exitCode, JsonNode json, String rawOut, String rawErr, long elapsedMs) {
        this.exitCode = exitCode;
        this.json = json;
        this.rawOut = rawOut;
        this.rawErr = rawErr;
        this.elapsedMs = elapsedMs;
    }

    public boolean ok() {
        return exitCode == 0;
    }

    public int getExitCode() {
        return exitCode;
    }

    public JsonNode getJson() {
        return json;
    }

    public String getRawOut() {
        return rawOut;
    }

    public String getRawErr() {
        return rawErr;
    }

    public long getElapsedMs() {
        return elapsedMs;
    }

    public String errorText() {
        String e = rawErr == null ? "" : rawErr.trim();
        if (!e.isEmpty()) {
            return e;
        }
        return rawOut == null ? "exit " + exitCode : rawOut.trim();
    }
}
