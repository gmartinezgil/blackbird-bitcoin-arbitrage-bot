package com.blackbird.hedgefund.bitcoin.core;

import com.lmax.disruptor.RingBuffer;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.util.concurrent.CompletionStage;

public class BinanceWsClient implements WebSocket.Listener {
    private static final String BINANCE_URL = "wss://stream.binance.com:9443/ws/btcusdt@bookTicker";
    private final RingBuffer<MarketDataEvent> ringBuffer;
    private final byte EXCHANGE_ID = 1;

    public BinanceWsClient(RingBuffer<MarketDataEvent> ringBuffer) {
        this.ringBuffer = ringBuffer;
    }

    public void start() {
        HttpClient.newHttpClient().newWebSocketBuilder()
                .buildAsync(URI.create(BINANCE_URL), this)
                .join();
        System.out.println("[Binance] Connected to live order book.");
    }

    @Override
    public CompletionStage<?> onText(WebSocket webSocket, CharSequence data, boolean last) {
        String msg = data.toString();
        //System.out.println("[BINANCE RAW] " + msg);

        // Ensure it's a valid market ticker data packet
        if (msg.contains("\"s\":\"BTCUSDT\"")) {
            try {
                // 1. High-Frequency Slicing of Prices AND Quantities
                int bIdx = msg.indexOf("\"b\":\"") + 5;
                double bid = Double.parseDouble(msg.substring(bIdx, msg.indexOf("\"", bIdx)));

                int bqIdx = msg.indexOf("\"B\":\"") + 5;
                double bidQty = Double.parseDouble(msg.substring(bqIdx, msg.indexOf("\"", bqIdx)));

                int aIdx = msg.indexOf("\"a\":\"") + 5;
                double ask = Double.parseDouble(msg.substring(aIdx, msg.indexOf("\"", aIdx)));

                int aqIdx = msg.indexOf("\"A\":\"") + 5;
                double askQty = Double.parseDouble(msg.substring(aqIdx, msg.indexOf("\"", aqIdx)));

                // 2. Claim the next available sequence slot in the Ring Buffer
                long sequence = ringBuffer.next();
                try {
                    MarketDataEvent event = ringBuffer.get(sequence);

                    // 3. Mutate the pre-allocated event fields (Zero-Allocation)
                    event.exchangeId = EXCHANGE_ID;
                    event.bestBidPrice = bid;
                    event.bestBidQty = bidQty;
                    event.bestAskPrice = ask;
                    event.bestAskQty = askQty;
                    event.timestamp = System.nanoTime();
                } finally {
                    // 4. Commit to the Strategy Engine thread
                    ringBuffer.publish(sequence);
                }
            } catch (Exception e) {
                // Keep the loop completely silent unless debugging parsing bugs
            }
        }

        // Crucial: tell the WebSocket client engine to keep reading the socket stream
        webSocket.request(1);
        return null;
    }
}