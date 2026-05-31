package com.blackbird.hedgefund.bitcoin.core;

import com.lmax.disruptor.RingBuffer;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.util.concurrent.CompletionStage;

public class KrakenWsClient implements WebSocket.Listener {
    private static final String KRAKEN_URL = "wss://ws.kraken.com/v2";
    private static final String SUBSCRIBE_MSG = "{\"method\": \"subscribe\", \"params\": {\"channel\": \"ticker\", \"symbol\": [\"BTC/USD\"]}}";

    private final RingBuffer<MarketDataEvent> ringBuffer;
    private final byte EXCHANGE_ID = 2;

    public KrakenWsClient(RingBuffer<MarketDataEvent> ringBuffer) {
        this.ringBuffer = ringBuffer;
    }

    public void start() {
        WebSocket ws = HttpClient.newHttpClient().newWebSocketBuilder()
                .buildAsync(URI.create(KRAKEN_URL), this)
                .join();
        System.out.println("[Kraken] Connected. Sending subscription...");

        // Send the subscription payload
        ws.sendText(SUBSCRIBE_MSG, true);
    }

    @Override
    public CompletionStage<?> onText(WebSocket webSocket, CharSequence data, boolean last) {
        String msg = data.toString();
        //System.out.println("[KRAKEN RAW] " + msg);

        if (msg.contains("\"channel\":\"ticker\"") && msg.contains("\"type\":\"update\"")) {
            try {
                // High-Frequency slicing tailored for Kraken V2 numeric types
                int bidIdx = msg.indexOf("\"bid\":") + 6;
                double bid = Double.parseDouble(msg.substring(bidIdx, msg.indexOf(",", bidIdx)));

                int bqIdx = msg.indexOf("\"bid_qty\":") + 10;
                double bidQty = Double.parseDouble(msg.substring(bqIdx, msg.indexOf(",", bqIdx)));

                int askIdx = msg.indexOf("\"ask\":") + 6;
                double ask = Double.parseDouble(msg.substring(askIdx, msg.indexOf(",", askIdx)));

                int aqIdx = msg.indexOf("\"ask_qty\":") + 10;
                double askQty = Double.parseDouble(msg.substring(aqIdx, msg.indexOf(",", aqIdx)));

                long sequence = ringBuffer.next();
                try {
                    MarketDataEvent event = ringBuffer.get(sequence);
                    event.exchangeId = EXCHANGE_ID;
                    event.bestBidPrice = bid;
                    event.bestBidQty = bidQty;
                    event.bestAskPrice = ask;
                    event.bestAskQty = askQty;
                    event.timestamp = System.nanoTime();
                } finally {
                    ringBuffer.publish(sequence);
                }
            } catch (Exception e) {
                // Ignore malformed system messages
            }
        }

        webSocket.request(1);
        return null;
    }
}