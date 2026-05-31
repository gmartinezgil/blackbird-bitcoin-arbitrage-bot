package com.blackbird.hedgefund.bitcoin;

import com.blackbird.hedgefund.bitcoin.core.*;
import com.lmax.disruptor.RingBuffer;
import com.lmax.disruptor.dsl.Disruptor;
import com.lmax.disruptor.util.DaemonThreadFactory;

/**
 * Hello world!
 */
public class App {
    public static void main(String[] args) {
        // Spin up the local network interface
        TelemetryServer.startServer();

        // 1. Initialize LMAX Disruptor
        int bufferSize = 1024;
        Disruptor<MarketDataEvent> disruptor = new Disruptor<>(
                new MarketDataEventFactory(),
                bufferSize,
                DaemonThreadFactory.INSTANCE
        );

        // 2. Attach your Strategy Engine
        disruptor.handleEventsWith(new StrategyEngine());
        RingBuffer<MarketDataEvent> ringBuffer = disruptor.start();

        // 3. Boot up the live WebSocket Clients
        BinanceWsClient binance = new BinanceWsClient(ringBuffer);
        KrakenWsClient kraken = new KrakenWsClient(ringBuffer);
        OkxWsClient okx = new OkxWsClient(ringBuffer);
        CoinbaseWsClient coinbase = new CoinbaseWsClient(ringBuffer);
        BybitWsClient bybit = new BybitWsClient(ringBuffer);

        // Run clients on separate threads so they don't block each other
        new Thread(binance::start, "Binance-Thread").start();
        new Thread(kraken::start, "Kraken-Thread").start();
        new Thread(okx::start, "OKX-Thread").start();
        new Thread(coinbase::start, "Coinbase-Source").start();
        new Thread(bybit::start, "Bybit-Source").start();

        // Keep the main thread alive
        try {
            Thread.currentThread().join();
        } catch (InterruptedException e) {
            e.printStackTrace();
        }
    }
}
