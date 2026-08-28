package com.antigravity.instagram;

import it.tdlight.client.*;
import it.tdlight.jni.TdApi;

import java.nio.file.Paths;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Service managing TDLight Telegram client automation to send scraped Instagram links to a target Telegram chat.
 * Operates concurrently with the Scraper and updates SQLite link statuses upon dispatch.
 */
public class TelegramAutomationService implements Runnable {

    private static final String TARGET_BOT_USERNAME = "instasavegrambot";
    private static final int API_ID = 32406244;
    private static final String API_HASH = "3481e049daa7fae880f346c81fd202e2";

    private final DatabaseManager dbManager;
    private final AtomicBoolean scraperFinished;
    private SimpleTelegramClient client;
    private long targetChatId = 0;
    private volatile boolean running = true;

    public TelegramAutomationService(DatabaseManager dbManager, AtomicBoolean scraperFinished) {
        this.dbManager = dbManager;
        this.scraperFinished = scraperFinished;
    }

    @Override
    public void run() {
        AppLogger.info(AppLogger.TELEGRAM, "Initializing Telegram TDLight client...");

        try {
            it.tdlight.Init.init();
            it.tdlight.Log.setLogMessageHandler(0, (verbosityLevel, message) -> {
                if (verbosityLevel <= 0) {
                    AppLogger.error(AppLogger.TELEGRAM, "[TDLib FATAL] " + message);
                }
            });

            try (SimpleTelegramClientFactory clientFactory = new SimpleTelegramClientFactory()) {
                APIToken apiToken = new APIToken(API_ID, API_HASH);

                TDLibSettings settings = TDLibSettings.create(apiToken);
                settings.setDatabaseDirectoryPath(AppPathConfig.getTdlibDir());
                settings.setDownloadedFilesDirectoryPath(AppPathConfig.getDownloadDir());

                SimpleTelegramClientBuilder clientBuilder = clientFactory.builder(settings);
                var authenticationData = AuthenticationSupplier.consoleLogin();

                CountDownLatch loginLatch = new CountDownLatch(1);

                clientBuilder.addUpdateHandler(TdApi.UpdateAuthorizationState.class, update -> {
                    if (update.authorizationState instanceof TdApi.AuthorizationStateReady) {
                        AppLogger.info(AppLogger.TELEGRAM, "Logged in to Telegram successfully!");
                        loginLatch.countDown();
                    }
                });

                client = clientBuilder.build(authenticationData);
                loginLatch.await();

                // Search for target bot chat
                try {
                    TdApi.Chat chat = searchPublicChat(TARGET_BOT_USERNAME);
                    targetChatId = chat.id;
                    AppLogger.info(AppLogger.TELEGRAM, "Found target Telegram bot @" + TARGET_BOT_USERNAME + " (Chat ID: " + targetChatId + ")");
                } catch (Exception e) {
                    AppLogger.error(AppLogger.TELEGRAM, "Could not find Telegram bot @" + TARGET_BOT_USERNAME + ": " + e.getMessage(), e);
                    return;
                }

                // Process pending links from SQLite database
                processPendingQueue();
            }

            AppLogger.info(AppLogger.TELEGRAM, "Telegram automation service completed.");
        } catch (Throwable e) {
            if (e.getCause() instanceof java.lang.UnsatisfiedLinkError) {
                AppLogger.error(AppLogger.TELEGRAM, "*** CRITICAL ERROR: TDLib native binaries missing VCRUNTIME dependencies ***");
            } else {
                AppLogger.error(AppLogger.TELEGRAM, "Failed during Telegram automation execution: " + e.getMessage(), e);
            }
        }
    }

    private void processPendingQueue() {
        AppLogger.info(AppLogger.TELEGRAM, "Started polling SQLite database for PENDING links...");

        while (running) {
            List<MediaLink> pendingLinks = dbManager.fetchPendingLinks(5);

            if (pendingLinks.isEmpty()) {
                if (scraperFinished.get()) {
                    AppLogger.info(AppLogger.TELEGRAM, "Scraper finished and no PENDING links remain in database. Ending Telegram dispatch loop.");
                    break;
                }

                try {
                    // Wait briefly before polling database again
                    TimeUnit.SECONDS.sleep(2);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    break;
                }
                continue;
            }

            for (MediaLink link : pendingLinks) {
                if (!running) break;

                AppLogger.info(AppLogger.TELEGRAM, "Sending link to Telegram: " + link.getUrl());
                boolean success = sendLinkSync(targetChatId, link.getUrl());

                if (success) {
                    dbManager.updateLinkStatus(link.getUrl(), MediaLink.Status.COMPLETED);
                    AppLogger.info(AppLogger.TELEGRAM, "Successfully sent: " + link.getUrl() + " [Status -> COMPLETED]");
                } else {
                    dbManager.updateLinkStatus(link.getUrl(), MediaLink.Status.FAILED);
                    AppLogger.error(AppLogger.TELEGRAM, "Failed to send: " + link.getUrl() + " [Status -> FAILED]");
                }

                // Rate limiting sleep (6 seconds) between Telegram messages to avoid flood limits
                try {
                    TimeUnit.SECONDS.sleep(6);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }
        }
    }

    private TdApi.Chat searchPublicChat(String username) throws Exception {
        CompletableFuture<TdApi.Chat> future = new CompletableFuture<>();
        client.send(new TdApi.SearchPublicChat(username), chatResult -> {
            if (chatResult.isError()) {
                future.completeExceptionally(new Exception(chatResult.getError().message));
            } else {
                future.complete(chatResult.get());
            }
        });
        return future.get();
    }

    private boolean sendLinkSync(long chatId, String link) {
        CompletableFuture<TdApi.Message> future = new CompletableFuture<>();
        TdApi.InputMessageText content = new TdApi.InputMessageText();
        TdApi.FormattedText formattedText = new TdApi.FormattedText();
        formattedText.text = link;
        formattedText.entities = new TdApi.TextEntity[0]; // Raw plain text: prevents Telegram Markdown parser from converting __ to _
        content.text = formattedText;

        TdApi.SendMessage request = new TdApi.SendMessage();
        request.chatId = chatId;
        request.inputMessageContent = content;

        client.send(request, messageResult -> {
            if (messageResult.isError()) {
                future.completeExceptionally(new Exception(messageResult.getError().message));
            } else {
                future.complete(messageResult.get());
            }
        });

        try {
            future.get();
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    public void stop() {
        this.running = false;
    }
}
