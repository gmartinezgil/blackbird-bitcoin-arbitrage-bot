package com.blackbird.hedgefund.bitcoin.core;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;
import java.util.List;
import java.util.stream.Collectors;

public class TradeLogger {
    private static final Path LOG_FILE = Paths.get("trade_ledger.jsonl");

    /**
     * Appends a trade payload to the flat file. Called inside a Virtual Thread.
     */
    public static void logTrade(String jsonPayload) {
        try {
            Files.writeString(LOG_FILE, jsonPayload + "\n",
                    StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException e) {
            System.err.println("[DISK I/O ERROR] Could not persist trade to ledger.");
        }
    }

    /**
     * Reads the last N trades into a formatted JSON array payload for the UI.
     */
    public static String getHistoricalPayload(int limit) {
        if (!Files.exists(LOG_FILE)) return "{\"type\":\"HISTORY\",\"trades\":[]}";

        try {
            List<String> allLines = Files.readAllLines(LOG_FILE);
            int start = Math.max(0, allLines.size() - limit);

            // Extract just the 'details' object from the saved execution payloads
            String historicalTrades = allLines.stream()
                    .skip(start)
                    .map(line -> line.substring(line.indexOf("\"details\":") + 10, line.indexOf(",\"balances\"")))
                    .collect(Collectors.joining(","));

            return "{\"type\":\"HISTORY\",\"trades\":[" + historicalTrades + "]}";

        } catch (IOException e) {
            return "{\"type\":\"HISTORY\",\"trades\":[]}";
        }
    }
}