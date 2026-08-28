package com.antigravity.instagram;

import com.microsoft.playwright.BrowserType;
import com.microsoft.playwright.BrowserContext;
import com.microsoft.playwright.ElementHandle;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.Playwright;
import com.microsoft.playwright.options.Cookie;

import java.io.BufferedWriter;
import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Scanner;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Enhanced Instagram Scraper featuring sequential extraction across main profile grid and reels feed,
 * real-time SQLite persistence, live file output, and humanized browser pacing.
 */
public class InstagramScraper {

    public static final String INSTAGRAM_BASE_URL = "https://www.instagram.com/";
    private static final String DEFAULT_USER_AGENT = 
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/122.0.0.0 Safari/537.36";
    public static final String DEFAULT_SESSION_DIR = AppPathConfig.getSessionDirString();
    public static final String OUTPUT_DIR = AppPathConfig.getOutputDirString();

    /**
     * Sanitizes raw input string into a clean Instagram username.
     */
    public static String cleanUsername(String input) {
        if (input == null) return "";
        String username = input.trim();
        if (username.startsWith("http://") || username.startsWith("https://")) {
            username = username.replaceAll("^https?://(www\\.)?instagram\\.com/", "");
        }
        if (username.startsWith("@")) {
            username = username.substring(1);
        }
        if (username.contains("?")) {
            username = username.substring(0, username.indexOf("?"));
        }
        if (username.contains("/")) {
            username = username.substring(0, username.indexOf("/"));
        }
        return username.trim();
    }

    public List<MediaLink> fetchMediaLinks(String rawUsername, int targetCount, boolean headless, DatabaseManager dbManager) {
        return fetchMediaLinks(rawUsername, targetCount, headless, AppPathConfig.getSessionDirString(), dbManager);
    }

    /**
     * Scrapes up to targetCount public media links across main grid and reels page sequentially.
     * Persists new links to SQLite database and text file as they are discovered.
     */
    public List<MediaLink> fetchMediaLinks(String rawUsername, int targetCount, boolean headless, String sessionDir, DatabaseManager dbManager) {
        String username = cleanUsername(rawUsername);
        if (username.isEmpty()) {
            throw new IllegalArgumentException("Invalid Instagram username provided.");
        }

        Set<MediaLink> collectedLinks = new LinkedHashSet<>();
        AppLogger.info(AppLogger.SCRAPER, "Starting Instagram profile scraper for @" + username);
        AppLogger.info(AppLogger.SCRAPER, "Target count: " + targetCount + " links | Session directory: " + sessionDir);

        File sessionFolder = new File(sessionDir);
        if (!sessionFolder.exists()) {
            sessionFolder.mkdirs();
        }

        File outputFolder = AppPathConfig.getOutputDir().toFile();
        if (!outputFolder.exists()) {
            outputFolder.mkdirs();
        }
        File textOutputFile = AppPathConfig.resolveInOutputFile(username + "_links.txt");

        try (Playwright playwright = Playwright.create()) {
            BrowserType.LaunchPersistentContextOptions options = new BrowserType.LaunchPersistentContextOptions()
                    .setHeadless(headless)
                    .setUserAgent(DEFAULT_USER_AGENT)
                    .setViewportSize(1280, 900)
                    .setLocale("en-US")
                    .setArgs(List.of(
                            "--disable-blink-features=AutomationControlled",
                            "--no-sandbox",
                            "--disable-setuid-sandbox",
                            "--disable-infobars"
                    ));

            try (BrowserContext context = playwright.chromium().launchPersistentContext(Paths.get(sessionDir), options)) {
                
                Page page = context.pages().isEmpty() ? context.newPage() : context.pages().get(0);
                page.addInitScript("Object.defineProperty(navigator, 'webdriver', {get: () => undefined})");

                AppLogger.info(AppLogger.SCRAPER, "Navigating to Instagram home page to verify login cookies...");
                page.navigate(INSTAGRAM_BASE_URL, new Page.NavigateOptions().setWaitUntil(com.microsoft.playwright.options.WaitUntilState.DOMCONTENTLOADED));
                page.waitForTimeout(2500);

                boolean hasSessionCookie = hasActiveSessionCookie(context);

                if (!hasSessionCookie) {
                    AppLogger.warn(AppLogger.SCRAPER, "No active Instagram session cookie found. Opening headful browser for login...");

                    if (headless) {
                        context.close();

                        BrowserType.LaunchPersistentContextOptions loginOptions = new BrowserType.LaunchPersistentContextOptions()
                                .setHeadless(false)
                                .setUserAgent(DEFAULT_USER_AGENT)
                                .setViewportSize(1280, 900)
                                .setLocale("en-US")
                                .setArgs(List.of("--disable-blink-features=AutomationControlled"));

                        try (BrowserContext loginContext = playwright.chromium().launchPersistentContext(Paths.get(sessionDir), loginOptions)) {
                            Page loginPage = loginContext.pages().get(0);
                            loginPage.addInitScript("Object.defineProperty(navigator, 'webdriver', {get: () => undefined})");
                            
                            performManualLoginFlow(loginPage, loginContext);
                            page = loginPage;
                            return executeSequentialScraping(page, username, targetCount, collectedLinks, dbManager, textOutputFile);
                        }
                    } else {
                        performManualLoginFlow(page, context);
                    }
                } else {
                    AppLogger.info(AppLogger.SCRAPER, "Verified active Instagram login session cookie (sessionid)!");
                }

                return executeSequentialScraping(page, username, targetCount, collectedLinks, dbManager, textOutputFile);
            }
        } catch (Exception e) {
            AppLogger.error(AppLogger.SCRAPER, "Error during Instagram scraping: " + e.getMessage(), e);
        }

        return new ArrayList<>(collectedLinks);
    }

    private List<MediaLink> executeSequentialScraping(Page page, String username, int targetCount, Set<MediaLink> collectedLinks, DatabaseManager dbManager, File textOutputFile) {
        // Phase 1: Main Media Grid
        String mainGridUrl = INSTAGRAM_BASE_URL + username + "/";
        AppLogger.info(AppLogger.SCRAPER, "Phase 1: Scraping Main Profile Feed -> " + mainGridUrl);
        scrapeGridUrl(page, username, mainGridUrl, targetCount, collectedLinks, dbManager, textOutputFile);

        // Phase 2: Reels Feed (if target count not yet reached)
        if (collectedLinks.size() < targetCount) {
            String reelsGridUrl = INSTAGRAM_BASE_URL + username + "/reels/";
            AppLogger.info(AppLogger.SCRAPER, "Phase 2: Scraping Reels/Videos Feed sequentially -> " + reelsGridUrl);
            scrapeGridUrl(page, username, reelsGridUrl, targetCount, collectedLinks, dbManager, textOutputFile);
        } else {
            AppLogger.info(AppLogger.SCRAPER, "Target count reached in Phase 1. Skipping Phase 2.");
        }

        AppLogger.info(AppLogger.SCRAPER, "Extraction complete! Total unique links collected: " + collectedLinks.size() + " / " + targetCount);
        return new ArrayList<>(collectedLinks);
    }

    private void scrapeGridUrl(Page page, String username, String targetUrl, int targetCount, Set<MediaLink> collectedLinks, DatabaseManager dbManager, File textOutputFile) {
        try {
            page.navigate(targetUrl, new Page.NavigateOptions().setWaitUntil(com.microsoft.playwright.options.WaitUntilState.DOMCONTENTLOADED));
            randomSleep(2500, 3500);
            dismissPopups(page);

            int consecutiveNoNewLinksAttempts = 0;
            int scrollCount = 0;
            int maxScrollAttempts = Math.max(100, targetCount * 3);

            while (collectedLinks.size() < targetCount && scrollCount < maxScrollAttempts) {
                int previousCount = collectedLinks.size();

                extractAndPersistLinksFromDOM(page, username, collectedLinks, targetCount, dbManager, textOutputFile);

                int currentCount = collectedLinks.size();
                AppLogger.info(AppLogger.SCRAPER, "Grid Progress (" + targetUrl + "): " + currentCount + " / " + targetCount + " links collected (Scroll #" + (scrollCount + 1) + ")");

                if (currentCount >= targetCount) {
                    AppLogger.info(AppLogger.SCRAPER, "Target link count of " + targetCount + " reached!");
                    break;
                }

                if (currentCount == previousCount) {
                    consecutiveNoNewLinksAttempts++;
                    if (consecutiveNoNewLinksAttempts >= 3) {
                        AppLogger.info(AppLogger.SCRAPER, "Reached end of feed for " + targetUrl + " after consecutive unchanged scroll attempts.");
                        break;
                    }
                } else {
                    consecutiveNoNewLinksAttempts = 0;
                }

                performRealBrowserScroll(page);
                randomSleep(2000, 3500);
                scrollCount++;

                if (scrollCount % 4 == 0) {
                    dismissPopups(page);
                }
            }
        } catch (Exception e) {
            AppLogger.error(AppLogger.SCRAPER, "Error navigating/scraping URL " + targetUrl + ": " + e.getMessage(), e);
        }
    }

    private void extractAndPersistLinksFromDOM(Page page, String username, Set<MediaLink> collectedLinks, int targetCount, DatabaseManager dbManager, File textOutputFile) {
        try {
            String selector = "a[href*='/p/'], a[href*='/reel/']";
            List<ElementHandle> anchors = page.querySelectorAll(selector);

            for (ElementHandle anchor : anchors) {
                try {
                    String href = anchor.getAttribute("href");
                    if (href != null && !href.isEmpty()) {
                        String fullUrl = formatFullUrl(href);
                        MediaLink mediaLink = new MediaLink(fullUrl, username);

                        if (collectedLinks.add(mediaLink)) {
                            // Link is new to in-memory set
                            if (dbManager != null) {
                                dbManager.saveOrIgnoreLink(mediaLink, username);
                            }
                            appendLinkToFile(textOutputFile, mediaLink.getUrl());

                            if (collectedLinks.size() >= targetCount) {
                                return;
                            }
                        }
                    }
                } catch (Exception ignored) {
                }
            }
        } catch (Exception ignored) {
        }
    }

    private static synchronized void appendLinkToFile(File file, String url) {
        try (BufferedWriter writer = new BufferedWriter(new FileWriter(file, true))) {
            writer.write(url);
            writer.newLine();
        } catch (IOException e) {
            AppLogger.error(AppLogger.SCRAPER, "Error writing link to file: " + e.getMessage());
        }
    }

    private static boolean hasActiveSessionCookie(BrowserContext context) {
        try {
            List<Cookie> cookies = context.cookies();
            for (Cookie cookie : cookies) {
                if ("sessionid".equalsIgnoreCase(cookie.name) && cookie.value != null && !cookie.value.trim().isEmpty()) {
                    return true;
                }
            }
        } catch (Exception ignored) {
        }
        return false;
    }

    private static void performManualLoginFlow(Page page, BrowserContext context) {
        AppLogger.info(AppLogger.SCRAPER, "Navigating to Instagram login: " + INSTAGRAM_BASE_URL + "accounts/login/");
        page.navigate(INSTAGRAM_BASE_URL + "accounts/login/", new Page.NavigateOptions().setWaitUntil(com.microsoft.playwright.options.WaitUntilState.DOMCONTENTLOADED));

        System.out.println("\n**************************************************************************");
        System.out.println(" ACTION REQUIRED:");
        System.out.println(" 1. Please log in to your Instagram account in the opened Chromium browser.");
        System.out.println(" 2. Complete any 2FA or security prompts if asked.");
        System.out.println(" 3. Once you see your Instagram home feed, return to this terminal.");
        System.out.println(" 4. Press [ENTER] to save your login session.");
        System.out.println("**************************************************************************\n");

        Scanner scanner = new Scanner(System.in);
        System.out.print("Press [ENTER] after completing login in the browser window... ");
        scanner.nextLine();

        page.waitForTimeout(2000);
        if (hasActiveSessionCookie(context)) {
            AppLogger.info(AppLogger.SCRAPER, "SUCCESS: Login session cookie captured and saved locally!");
        } else {
            AppLogger.warn(AppLogger.SCRAPER, "'sessionid' cookie not detected yet. Proceeding with captured session state...");
        }
    }

    private static void performRealBrowserScroll(Page page) {
        try {
            int deltaY = ThreadLocalRandom.current().nextInt(1200, 2200);
            page.mouse().wheel(0, deltaY);
            page.waitForTimeout(400);

            if (ThreadLocalRandom.current().nextBoolean()) {
                page.keyboard().press("PageDown");
            } else {
                page.evaluate("window.scrollBy({ top: " + deltaY + ", behavior: 'smooth' })");
            }
        } catch (Exception e) {
            page.evaluate("window.scrollTo(0, document.body.scrollHeight)");
        }
    }

    private static void randomSleep(int minMs, int maxMs) {
        try {
            int sleepTime = ThreadLocalRandom.current().nextInt(minMs, maxMs);
            Thread.sleep(sleepTime);
        } catch (InterruptedException ignored) {
            Thread.currentThread().interrupt();
        }
    }

    private static String formatFullUrl(String href) {
        if (href.startsWith("http://") || href.startsWith("https://")) {
            return href;
        }
        if (!href.startsWith("/")) {
            href = "/" + href;
        }
        int queryIdx = href.indexOf('?');
        if (queryIdx != -1) {
            href = href.substring(0, queryIdx);
        }
        return "https://www.instagram.com" + href;
    }

    private static void dismissPopups(Page page) {
        try {
            List<String> selectors = List.of(
                    "button:has-text('Allow all cookies')",
                    "button:has-text('Allow essential and optional cookies')",
                    "button:has-text('Decline optional cookies')",
                    "button:has-text('Only allow essential cookies')",
                    "button:has-text('Accept')",
                    "button:has-text('Not Now')",
                    "div[role='dialog'] button:has-text('Close')"
            );

            for (String selector : selectors) {
                if (page.locator(selector).count() > 0) {
                    page.locator(selector).first().click(new com.microsoft.playwright.Locator.ClickOptions().setTimeout(1000));
                    page.waitForTimeout(500);
                }
            }
        } catch (Exception ignored) {
        }
    }
}
