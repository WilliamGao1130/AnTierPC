package com.antier.pc.easytier;

import com.antier.pc.model.CliResult;
import com.antier.pc.util.Log;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * easytier-cli 封装：统一拼装 [-p portal] [-i id|-n name] [-o json] 子命令，
 * 超时控制、JSON 解析、错误归一。
 */
public final class CliRunner {

    private static final ObjectMapper JSON = new ObjectMapper();

    private final String cliPath;

    public CliRunner(String cliPath) {
        this.cliPath = cliPath;
    }

    public String cliPath() {
        return cliPath;
    }

    /** 对指定 portal 执行 cli 命令；portal 为空则不带 -p。 */
    public CliResult run(String portal, List<String> args) {
        return run(portal, args, Duration.ofSeconds(15));
    }

    public CliResult run(String portal, List<String> args, Duration timeout) {
        List<String> cmd = new ArrayList<>();
        cmd.add(cliPath);
        if (portal != null && !portal.isBlank()) {
            cmd.add("-p");
            cmd.add(portal);
        }
        cmd.add("-o");
        cmd.add("json");
        cmd.addAll(args);

        long start = System.currentTimeMillis();
        Process p;
        try {
            p = new ProcessBuilder(cmd)
                    .redirectErrorStream(false)
                    .start();
        } catch (IOException e) {
            return new CliResult(-1, null, "", "无法启动 easytier-cli: " + e.getMessage(),
                    System.currentTimeMillis() - start);
        }
        byte[] out = readFully(p.getInputStream());
        byte[] err = readFully(p.getErrorStream());
        boolean finished;
        try {
            finished = p.waitFor(timeout.toMillis(), TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            p.destroyForcibly();
            return new CliResult(-1, null, "", "命令被中断", System.currentTimeMillis() - start);
        }
        if (!finished) {
            p.destroyForcibly();
            return new CliResult(-1, null, new String(out, StandardCharsets.UTF_8),
                    "命令超时（" + timeout.getSeconds() + "s）", System.currentTimeMillis() - start);
        }
        String stdout = new String(out, StandardCharsets.UTF_8);
        String stderr = new String(err, StandardCharsets.UTF_8);
        int code = p.exitValue();
        Log.debug("cli> " + String.join(" ", cmd) + " -> " + code + " (" + (System.currentTimeMillis() - start) + "ms)");
        return new CliResult(code, parseJson(stdout), stdout, stderr, System.currentTimeMillis() - start);
    }

    private static JsonNode parseJson(String stdout) {
        String s = stdout == null ? "" : stdout.trim();
        if (s.isEmpty()) {
            return null;
        }
        if (!s.startsWith("{") && !s.startsWith("[")) {
            return null;
        }
        try {
            return JSON.readTree(s);
        } catch (IOException e) {
            return null;
        }
    }

    private static byte[] readFully(InputStream in) {
        try (ByteArrayOutputStream bos = new ByteArrayOutputStream();
             InputStream is = in) {
            byte[] buf = new byte[8192];
            int n;
            while ((n = is.read(buf)) > 0) {
                bos.write(buf, 0, n);
            }
            return bos.toByteArray();
        } catch (IOException e) {
            return new byte[0];
        }
    }
}
