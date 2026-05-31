package com.blackbird.hedgefund.bitcoin.core;

import com.lmax.disruptor.RingBuffer;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.util.concurrent.CompletionStage;

public class BybitWsClient implements WebSocket.Listener {
    private static final String WS_URL = "wss://stream.bybit.com/v5/public/linear";
    private static final String SUB_MSG = "{\"op\":\"subscribe\",\"args\":[\"orderbook.1.BTCUSDT\"]}";

    private final RingBuffer<MarketDataEvent> ringBuffer;
    private static final byte EXCHANGE_ID = 5;

    public BybitWsClient(RingBuffer<MarketDataEvent> ringBuffer) {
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
        // Target format: "b":[["74002.50","0.85"]],"a":[["74003.00","1.21"]]
        if (msg.contains("\"b\":[[")) {
            try {
                int bStart = msg.indexOf("\"b\":[[") + 7;
                int bPriceEnd = msg.indexOf("\"", bStart);
                double bid = Double.parseDouble(msg.substring(bStart, bPriceEnd));
                double bidQty = Double.parseDouble(msg.substring(bPriceEnd + 3, msg.indexOf("\"", bPriceEnd + 3)));

                int aStart = msg.indexOf("\"a\":[[") + 7;
                int aPriceEnd = msg.indexOf("\"", aStart);
                double ask = Double.parseDouble(msg.substring(aStart, aPriceEnd));
                double askQty = Double.parseDouble(msg.substring(aPriceEnd + 3, msg.indexOf("\"", aPriceEnd + 3)));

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