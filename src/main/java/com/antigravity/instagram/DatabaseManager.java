package com.antigravity.instagram;

import java.io.File;
import java.sql.*;
import java.util.ArrayList;
import java.util.List;

/**
 * Manages SQLite database persistence for Instagram media links and processing status.
 * Thread-safe for concurrent read/write access using WAL journal mode.
 */
public class DatabaseManager {

    public static final String DEFAULT_DB_PATH = AppPathConfig.getDatabasePathString();
    private final String dbPath;
    private final String jdbcUrl;

    public DatabaseManager() {
        this(AppPathConfig.getDatabasePathString());
    }

    public DatabaseManager(String dbPath) {
        this.dbPath = dbPath;
        File dbFile = new File(dbPath);
        File parent = dbFile.getParentFile();
        if (parent != null && !parent.exists()) {
            parent.mkdirs();
        }
        this.jdbcUrl = "jdbc:sqlite:" + dbPath;
        initDatabase();
    }

    private synchronized void initDatabase() {
        try {
            Class.forName("org.sqlite.JDBC");
        } catch (ClassNotFoundException e) {
            AppLogger.error(AppLogger.DATABASE, "SQLite JDBC driver not found", e);
        }

        try (Connection conn = getConnection();
             Statement stmt = conn.createStatement()) {
            
            // Enable Write-Ahead Logging (WAL) and busy timeout for concurrent safety
            stmt.execute("PRAGMA journal_mode=WAL;");
            stmt.execute("PRAGMA busy_timeout=5000;");

            String createTableSql = "CREATE TABLE IF NOT EXISTS instagram_links (" +
                    "id INTEGER PRIMARY KEY AUTOINCREMENT, " +
                    "url TEXT UNIQUE NOT NULL, " +
                    "shortcode TEXT, " +
                    "type TEXT NOT NULL, " +
                    "username TEXT, " +
                    "status TEXT NOT NULL DEFAULT 'PENDING', " +
                    "created_at TEXT DEFAULT (datetime('now', 'localtime')), " +
                    "updated_at TEXT DEFAULT (datetime('now', 'localtime'))" +
                    ");";
            stmt.execute(createTableSql);

            AppLogger.info(AppLogger.DATABASE, "SQLite database initialized successfully at: " + dbPath);
        } catch (SQLException e) {
            AppLogger.error(AppLogger.DATABASE, "Failed to initialize database: " + e.getMessage(), e);
        }
    }

    private Connection getConnection() throws SQLException {
        return DriverManager.getConnection(jdbcUrl);
    }

    /**
     * Inserts a new MediaLink into database if it does not already exist.
     * @return true if inserted (new link), false if ignored (duplicate link)
     */
    public synchronized boolean saveOrIgnoreLink(MediaLink link, String username) {
        String sql = "INSERT OR IGNORE INTO instagram_links (url, shortcode, type, username, status) VALUES (?, ?, ?, ?, ?);";
        try (Connection conn = getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            
            pstmt.setString(1, link.getUrl());
            pstmt.setString(2, link.getShortcode());
            pstmt.setString(3, link.getType().name());
            pstmt.setString(4, username);
            pstmt.setString(5, link.getStatus().name());

            int affectedRows = pstmt.executeUpdate();
            if (affectedRows > 0) {
                AppLogger.info(AppLogger.DATABASE, "Saved new link to DB [" + link.getType().getDisplayName() + "]: " + link.getUrl());
                return true;
            } else {
                AppLogger.info(AppLogger.DATABASE, "Duplicate link skipped in DB: " + link.getUrl());
                return false;
            }
        } catch (SQLException e) {
            AppLogger.error(AppLogger.DATABASE, "Error saving link to DB: " + e.getMessage(), e);
            return false;
        }
    }

    /**
     * Fetches up to limit PENDING links from the database.
     */
    public synchronized List<MediaLink> fetchPendingLinks(int limit) {
        List<MediaLink> pendingLinks = new ArrayList<>();
        String sql = "SELECT id, url, shortcode, type, username, status FROM instagram_links WHERE status = 'PENDING' ORDER BY id ASC LIMIT ?;";
        try (Connection conn = getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            
            pstmt.setInt(1, limit);
            ResultSet rs = pstmt.executeQuery();

            while (rs.next()) {
                long id = rs.getLong("id");
                String url = rs.getString("url");
                String shortcode = rs.getString("shortcode");
                String typeStr = rs.getString("type");
                String username = rs.getString("username");
                String statusStr = rs.getString("status");

                MediaLink.Type type = MediaLink.Type.POST;
                try {
                    type = MediaLink.Type.valueOf(typeStr);
                } catch (Exception ignored) {}

                MediaLink.Status status = MediaLink.Status.PENDING;
                try {
                    status = MediaLink.Status.valueOf(statusStr);
                } catch (Exception ignored) {}

                MediaLink link = new MediaLink(id, url, type, shortcode, username, status);
                pendingLinks.add(link);
            }
        } catch (SQLException e) {
            AppLogger.error(AppLogger.DATABASE, "Error fetching pending links: " + e.getMessage(), e);
        }
        return pendingLinks;
    }

    /**
     * Updates the status of a link by URL.
     */
    public synchronized boolean updateLinkStatus(String url, MediaLink.Status newStatus) {
        String sql = "UPDATE instagram_links SET status = ?, updated_at = datetime('now', 'localtime') WHERE url = ?;";
        try (Connection conn = getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            
            pstmt.setString(1, newStatus.name());
            pstmt.setString(2, url);

            int updated = pstmt.executeUpdate();
            if (updated > 0) {
                AppLogger.info(AppLogger.DATABASE, "Updated status to " + newStatus + " for link: " + url);
                return true;
            }
        } catch (SQLException e) {
            AppLogger.error(AppLogger.DATABASE, "Error updating link status: " + e.getMessage(), e);
        }
        return false;
    }

    public synchronized int getPendingCount() {
        return getCountByStatus(MediaLink.Status.PENDING);
    }

    public synchronized int getCountByStatus(MediaLink.Status status) {
        String sql = "SELECT COUNT(*) FROM instagram_links WHERE status = ?;";
        try (Connection conn = getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setString(1, status.name());
            ResultSet rs = pstmt.executeQuery();
            if (rs.next()) {
                return rs.getInt(1);
            }
        } catch (SQLException e) {
            AppLogger.error(AppLogger.DATABASE, "Error counting links by status: " + e.getMessage(), e);
        }
        return 0;
    }

    public synchronized int getTotalCount() {
        String sql = "SELECT COUNT(*) FROM instagram_links;";
        try (Connection conn = getConnection();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(sql)) {
            if (rs.next()) {
                return rs.getInt(1);
            }
        } catch (SQLException e) {
            AppLogger.error(AppLogger.DATABASE, "Error counting total links: " + e.getMessage(), e);
        }
        return 0;
    }

    public String getDbPath() {
        return dbPath;
    }
}
