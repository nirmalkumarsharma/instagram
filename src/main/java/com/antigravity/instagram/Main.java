package com.antigravity.instagram;

import java.io.File;
import java.util.List;
import java.util.Scanner;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Unified Main Application Entry Point.
 * Integrates Instagram link extraction with parallel SQLite persistence and Telegram automation dispatching.
 */
public class Main {

    public static void main(String[] args) {
        System.out.println("==========================================================================");
        System.out.println("     UNIFIED INSTAGRAM MEDIA EXTRACTOR & TELEGRAM AUTOMATION SERVICE      ");
        System.out.println("==========================================================================");

        String username = "";
        int targetCount = 10;
        boolean headless = true;

        if (args.length >= 1) {
            username = args[0];
            if (args.length >= 2) {
                try {
                    targetCount = Integer.parseInt(args[1]);
                } catch (NumberFormatException e) {
                    AppLogger.warn(AppLogger.MAIN, "Invalid link count provided in arguments. Defaulting N to 10.");
                }
            }
        }

        // If username not provided in arguments, prompt interactively from console
        if (username.isEmpty()) {
            Scanner scanner = new Scanner(System.in);
            System.out.print("Enter Instagram Username / Profile URL (e.g., 'natgeo' or '@cristiano'): ");
            username = scanner.nextLine().trim();

            while (username.isEmpty()) {
                System.out.print("Username cannot be empty. Please enter Instagram Username: ");
                username = scanner.nextLine().trim();
            }

            System.out.print("Enter number of media links to fetch N [Default: 10]: ");
            String inputN = scanner.nextLine().trim();
            if (!inputN.isEmpty()) {
                try {
                    targetCount = Integer.parseInt(inputN);
                } catch (NumberFormatException e) {
                    AppLogger.warn(AppLogger.MAIN, "Invalid number entered. Defaulting N to 10.");
                }
            }
        }

        if (targetCount <= 0) {
            AppLogger.warn(AppLogger.MAIN, "Target count N must be greater than 0. Defaulting N to 10.");
            targetCount = 10;
        }

        String cleanUser = InstagramScraper.cleanUsername(username);

        AppLogger.info(AppLogger.MAIN, "Initializing SQLite Database Manager...");
        DatabaseManager dbManager = new DatabaseManager();

        AtomicBoolean scraperFinished = new AtomicBoolean(false);

        AppLogger.info(AppLogger.MAIN, "Starting Telegram Automation background worker thread...");
        TelegramAutomationService telegramService = new TelegramAutomationService(dbManager, scraperFinished);
        Thread telegramThread = new Thread(telegramService, "TelegramServiceThread");
        telegramThread.start();

        AppLogger.info(AppLogger.MAIN, "Starting parallel Instagram Scraper thread for @" + cleanUser + " (Target count: " + targetCount + ")");
        long startTime = System.currentTimeMillis();

        InstagramScraper scraper = new InstagramScraper();
        List<MediaLink> scrapedLinks = scraper.fetchMediaLinks(cleanUser, targetCount, headless, dbManager);

        long scraperEndTime = System.currentTimeMillis();
        AppLogger.info(AppLogger.MAIN, "Instagram Scraping finished in " + String.format("%.2f", (scraperEndTime - startTime) / 1000.0) + " seconds.");
        AppLogger.info(AppLogger.MAIN, "Extracted " + scrapedLinks.size() + " unique media links.");

        // Signal telegram service that scraping is done
        scraperFinished.set(true);

        AppLogger.info(AppLogger.MAIN, "Waiting for Telegram Automation thread to process remaining pending queue...");
        try {
            telegramThread.join();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            AppLogger.error(AppLogger.MAIN, "Interrupted while waiting for Telegram worker thread.", e);
        }

        long totalEndTime = System.currentTimeMillis();

        // Print final summary report
        int totalInDb = dbManager.getTotalCount();
        int completedCount = dbManager.getCountByStatus(MediaLink.Status.COMPLETED);
        int failedCount = dbManager.getCountByStatus(MediaLink.Status.FAILED);
        int pendingCount = dbManager.getPendingCount();

        File outputFile = AppPathConfig.resolveInOutputFile(cleanUser + "_links.txt");

        System.out.println("\n==========================================================================");
        System.out.printf("FINAL EXECUTION SUMMARY for @%s\n", cleanUser);
        System.out.println("==========================================================================");
        System.out.printf("Total Time Elapsed:       %.2f seconds\n", (totalEndTime - startTime) / 1000.0);
        System.out.printf("Links Scraped (This Run): %d / %d requested\n", scrapedLinks.size(), targetCount);
        System.out.printf("Total Links in SQLite DB: %d\n", totalInDb);
        System.out.printf("  - Telegram COMPLETED:   %d\n", completedCount);
        System.out.printf("  - Telegram FAILED:      %d\n", failedCount);
        System.out.printf("  - Remaining PENDING:    %d\n", pendingCount);
        System.out.println("--------------------------------------------------------------------------");
        System.out.println("[✓] SQLite Database Path: " + dbManager.getDbPath());
        System.out.println("[✓] Links Text File Path: " + outputFile.getAbsolutePath());
        System.out.println("==========================================================================");
    }
}
