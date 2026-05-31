package com.blackbird.hedgefund.bitcoin.core;

import com.lmax.disruptor.RingBuffer;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.util.concurrent.CompletionStage;

public class CoinbaseWsClient implements WebSocket.Listener {
    private static final String WS_URL = "wss://advanced-trade-ws.coinbase.com";
    private static final String SUB_MSG = "{\"type\":\"subscribe\",\"product_ids\":[\"BTC-USD\"],\"channel\":\"ticker\"}";

    private final RingBuffer<MarketDataEvent> ringBuffer;
    private static final byte EXCHANGE_ID = 4;

    public CoinbaseWsClient(RingBuffer<MarketDataEvent> ringBuffer) {
        this.ringBuffer = ringBuffer;
    }

    public void start() {
        HttpClient.newHttpClient().newWebSocketBuilder()
                .buildAsync(URI.create(WS_URL), this)
                .join().sendText(SUB_MSG, true);
    }

    @Override
    public CompletionStage<?> onText(WebSocket ws, CharSequence data, boolean last) {
        String msg = data.toString();
        // Target: "events":[{"type":"snapshot","tickers":[{"best_bid":"74000.1","best_bid_quantity":"0.5"...
        if (msg.contains("\"best_bid\"")) {
            try {
                int bidStart = msg.indexOf("\"best_bid\":\"") + 12;
                double bid = Double.parseDouble(msg.substring(bidStart, msg.indexOf("\"", bidStart)));

                int bidQtyStart = msg.indexOf("\"best_bid_quantity\":\"") + 21;
                double bidQty = Double.parseDouble(msg.substring(bidQtyStart, msg.indexOf("\"", bidQtyStart)));

                int askStart = msg.indexOf("\"best_ask\":\"") + 12;
                double ask = Double.parseDouble(msg.substring(askStart, msg.indexOf("\"", askStart)));

                int askQtyStart = msg.indexOf("\"best_ask_quantity\":\"") + 21;
                double askQty = Double.parseDouble(msg.substring(askQtyStart, msg.indexOf("\"", askQtyStart)));

                long seq = ringBuffer.next();
                try {
                    MarketDataEvent e = ringBuffer.get(seq);
                    e.exchangeId = EXCHANGE_ID;
                    e.bestBidPrice = bid; e.bestBidQty = bidQty;
                    e.bestAskPrice = ask; e.bestAskQty = askQty;
                } finally { ringBuffer.publish(seq); }
            } catch (Exception e) {}
        }
        ws.request(1); return null;
    }
}