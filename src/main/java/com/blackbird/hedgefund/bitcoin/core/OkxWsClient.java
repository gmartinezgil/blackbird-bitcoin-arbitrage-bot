package com.blackbird.hedgefund.bitcoin.core;

import com.lmax.disruptor.RingBuffer;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.util.concurrent.CompletionStage;

public class OkxWsClient implements WebSocket.Listener {
    // OKX V5 Public WebSocket endpoint
    private static final String OKX_URL = "wss://ws.okx.com:8443/ws/v5/public";

    // Subscribe to Best Bid/Offer (Tick-by-Tick) for BTC-USDT
    private static final String SUBSCRIBE_MSG = "{\"op\":\"subscribe\",\"args\":[{\"channel\":\"bbo-tbt\",\"instId\":\"BTC-USDT\"}]}";

    private final RingBuffer<MarketDataEvent> ringBuffer;
    private final byte EXCHANGE_ID = 3; // 1=Binance, 2=Kraken, 3=OKX

    public OkxWsClient(RingBuffer<MarketDataEvent> ringBuffer) {
        this.ringBuffer = ringBuffer;
    }

    public void start() {
        WebSocket ws = HttpClient.newHttpClient().newWebSocketBuilder()
                .buildAsync(URI.create(OKX_URL), this)
                .join();
        System.out.println("[OKX] Connected. Sending subscription...");
        ws.sendText(SUBSCRIBE_MSG, true);
    }

    @Override
    public CompletionStage<?> onText(WebSocket webSocket, CharSequence data, boolean last) {
        String msg = data.toString();
        //System.out.println("[OKX RAW] " + msg);

        // Validate that it's a real book update containing bids and asks arrays
        if (msg.contains("\"channel\":\"bbo-tbt\"") && msg.contains("\"bids\":[[")) {
            try {
                // 1. Parse Best Bid Price & Quantity out of "bids":[["PRICE","QTY"
                int bidsStart = msg.indexOf("\"bids\":[[") + 9;
                int bidPriceEnd = msg.indexOf("\"", bidsStart);
                double bid = Double.parseDouble(msg.substring(bidsStart, bidPriceEnd));

                int bidQtyStart = bidPriceEnd + 3; // Skips ","
                int bidQtyEnd = msg.indexOf("\"", bidQtyStart);
                double bidQty = Double.parseDouble(msg.substring(bidQtyStart, bidQtyEnd));

                // 2. Parse Best Ask Price & Quantity out of "asks":[["PRICE","QTY"
                int asksStart = msg.indexOf("\"asks\":[[") + 9;
                int askPriceEnd = msg.indexOf("\"", asksStart);
                double ask = Double.parseDouble(msg.substring(asksStart, askPriceEnd));

                int askQtyStart = askPriceEnd + 3; // Skips ","
                int askQtyEnd = msg.indexOf("\"", askQtyStart);
                double askQty = Double.parseDouble(msg.substring(askQtyStart, askQtyEnd));

                // 3. Claim sequence and publish to your Disruptor Ring Buffer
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
                // Drop any structural framing shifts or heartbeat messages safely
            }
        }

        webSocket.request(1);
        return null;
    }
}