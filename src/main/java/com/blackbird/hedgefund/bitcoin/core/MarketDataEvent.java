package com.blackbird.hedgefund.bitcoin.core;

public class MarketDataEvent {
    // Use primitives to avoid object overhead and garbage collection
    public byte exchangeId; // e.g., 1 for Binance, 2 for Kraken
    public double bestBidPrice;
    public double bestBidQty;
    public double bestAskPrice;
    public double bestAskQty;
    public long timestamp;

    // No getters/setters needed for internal HFT structures, public fields are faster
    public void clear() {
        // Optional: clear data if necessary, though usually, you just overwrite
        bestBidPrice = 0;
        bestAskPrice = Double.MAX_VALUE;
    }
}