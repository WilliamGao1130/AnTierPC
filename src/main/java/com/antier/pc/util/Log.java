package com.antier.pc.util;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/** 极简日志：控制台 + 可选文件；UI 可订阅行事件。 */
public final class Log {

    private static final DateTimeFormatter TIME =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSS");
    private static final List<String> BUFFER = new ArrayList<>();
    private static final int BUFFER_MAX = 2000;
    private static volatile Runnable listener;
    private static volatile Path file;

    private Log() {
    }

    public static void setListener(Runnable r) {
        listener = r;
    }

    public static void setFile(Path path) {
        file = path;
        if (path != null) {
            try {
                Files.createDirectories(path.getParent());
            } catch (IOException ignored) {
                // ignore
            }
        }
    }

    public static void info(String msg) {
        write("INFO", msg);
    }

    public static void warn(String msg) {
        write("WARN", msg);
    }

    public static void error(String msg) {
        write("ERROR", msg);
    }

    public static void error(String msg, Throwable t) {
        write("ERROR", msg + (t == null ? "" : "：" + t));
    }

    public static void debug(String msg) {
        write("DEBUG", msg);
    }

    private static synchronized void write(String level, String msg) {
        String line = TIME.format(LocalDateTime.now()) + " [" + level + "] " + msg;
        System.out.println(line);
        BUFFER.add(line);
        while (BUFFER.size() > BUFFER_MAX) {
            BUFFER.remove(0);
        }
        if (file != null) {
            try {
                Files.writeString(file, line + System.lineSeparator(), StandardCharsets.UTF_8,
                        StandardOpenOption.CREATE, StandardOpenOption.APPEND);
            } catch (IOException ignored) {
                // ignore
            }
        }
        Runnable r = listener;
        if (r != null) {
            r.run();
        }
    }

    public static synchronized List<String> buffer() {
        return new ArrayList<>(BUFFER);
    }
}
