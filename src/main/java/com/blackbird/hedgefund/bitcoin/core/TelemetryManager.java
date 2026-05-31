package com.blackbird.hedgefund.bitcoin.core;

public class TelemetryManager {

    /**
     * Converts execution data into a highly structured JSON string payload.
     * This string can be pushed directly to your web frontend via WebSockets.
     */
    public static String formatExecutionJson(
            String buyEx, double buyPrice, String sellEx, double sellPrice, double size, double profit,
            double binanceUsd, double binanceBtc,
            double krakenUsd, double krakenBtc,
            double okxUsd, double okxBtc,
            double coinbaseUsd, double coinbaseBtc,
            double bybitUsd, double bybitBtc) {

        return String.format(
                "{\"type\":\"EXECUTION\",\"timestamp\":%d,\"details\":{" +
                        "\"buyExchange\":\"%s\",\"buyPrice\":%.2f,\"sellExchange\":\"%s\",\"sellPrice\":%.2f,\"sizeBtc\":%.5f,\"netProfitUsd\":%.4f}," +
                        "\"balances\":{" +
                        "\"binance\":{\"usd\":%.2f,\"btc\":%.5f}," +
                        "\"kraken\":{\"usd\":%.2f,\"btc\":%.5f}," +
                        "\"okx\":{\"usd\":%.2f,\"btc\":%.5f}," +
                        "\"coinbase\":{\"usd\":%.2f,\"btc\":%.5f}," +
                        "\"bybit\":{\"usd\":%.2f,\"btc\":%.5f}}}",
                System.currentTimeMillis(), buyEx, buyPrice, sellEx, sellPrice, size, profit,
                binanceUsd, binanceBtc, krakenUsd, krakenBtc, okxUsd, okxBtc, coinbaseUsd, coinbaseBtc, bybitUsd, bybitBtc
        );
    }
}