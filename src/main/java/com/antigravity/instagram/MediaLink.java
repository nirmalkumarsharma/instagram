package com.antigravity.instagram;

import java.util.Objects;

/**
 * Represents a public media item link extracted from an Instagram profile page.
 */
public class MediaLink {

    public enum Type {
        POST("Post/Image"),
        REEL("Reel/Video"),
        UNKNOWN("Media");

        private final String displayName;

        Type(String displayName) {
            this.displayName = displayName;
        }

        public String getDisplayName() {
            return displayName;
        }
    }

    public enum Status {
        PENDING,
        COMPLETED,
        FAILED
    }

    private long id;
    private final String url;
    private final Type type;
    private final String shortcode;
    private String username;
    private Status status = Status.PENDING;

    public MediaLink(String url) {
        this(url, "");
    }

    public MediaLink(String url, String username) {
        this.url = url;
        this.username = username;
        if (url.contains("/reel/")) {
            this.type = Type.REEL;
        } else if (url.contains("/p/")) {
            this.type = Type.POST;
        } else {
            this.type = Type.UNKNOWN;
        }

        this.shortcode = extractShortcode(url);
    }

    public MediaLink(long id, String url, Type type, String shortcode, String username, Status status) {
        this.id = id;
        this.url = url;
        this.type = type;
        this.shortcode = shortcode;
        this.username = username;
        this.status = status;
    }

    private static String extractShortcode(String url) {
        try {
            String clean = url.replace("https://www.instagram.com", "").replace("http://www.instagram.com", "");
            String[] parts = clean.split("/");
            for (int i = 0; i < parts.length - 1; i++) {
                if ("p".equals(parts[i]) || "reel".equals(parts[i])) {
                    return parts[i + 1];
                }
            }
        } catch (Exception ignored) {
        }
        return "";
    }

    public long getId() {
        return id;
    }

    public void setId(long id) {
        this.id = id;
    }

    public String getUrl() {
        return url;
    }

    public Type getType() {
        return type;
    }

    public String getShortcode() {
        return shortcode;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public Status getStatus() {
        return status;
    }

    public void setStatus(Status status) {
        this.status = status;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        MediaLink mediaLink = (MediaLink) o;
        return Objects.equals(url, mediaLink.url);
    }

    @Override
    public int hashCode() {
        return Objects.hash(url);
    }

    @Override
    public String toString() {
        return String.format("[%s] [%s] %s", status, type.getDisplayName(), url);
    }
}
