package com.kakeibo;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * DB は固定パスに置き、Python からも同じファイルを pandas/sqlite3 で読めるようにする。
 */
public final class DatabasePaths {

    private static final Path DATA_DIR = Paths.get(
            System.getProperty("user.home"),
            "Documents", "家計簿", "kakeibo-app", "data"
    );
    private static final Path DB_FILE = DATA_DIR.resolve("kakeibo.db");

    private DatabasePaths() {
    }

    public static Path dataDirectory() {
        return DATA_DIR;
    }

    public static Path databaseFile() {
        return DB_FILE;
    }

    public static void ensureDataDirectory() throws IOException {
        Files.createDirectories(DATA_DIR);
    }
}
