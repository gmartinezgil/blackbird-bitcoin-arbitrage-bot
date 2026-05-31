package com.blackbird.hedgefund.bitcoin.core;

import com.lmax.disruptor.EventFactory;

public class MarketDataEventFactory implements EventFactory<MarketDataEvent> {
    @Override
    public MarketDataEvent newInstance() {
        return new MarketDataEvent(); // Called only during Ring Buffer initialization
    }
}