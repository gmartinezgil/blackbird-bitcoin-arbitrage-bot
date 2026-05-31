package com.blackbird.hedgefund.bitcoin.core;

import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

public class RebalancingEngine {

    private final StrategyEngine engine;
    private final ScheduledExecutorService rebalanceThread = Executors.newSingleThreadScheduledExecutor();

    // The target baseline we want all exchanges to return to
    private static final double TARGET_USD = 250000.0;
    private static final double TARGET_BTC = 2.5;

    public RebalancingEngine(StrategyEngine engine) {
        this.engine = engine;
    }

    public void startInfinitumLoop() {
        // Run the Clearing House every 10 minutes (adjust to 60 seconds for the hackathon demo)
        rebalanceThread.scheduleAtFixedRate(() -> {
            System.out.println("\n[🔄 CLEARING HOUSE] Initiating cross-venue capital rebalancing...");

            // This method will safely lock the Disruptor, recalculate totals,
            // deduct a simulated "Network Transfer Fee", and redistribute the assets.
            engine.executePeriodicRebalance(TARGET_USD, TARGET_BTC);

        }, 60, 60, TimeUnit.SECONDS);
    }
}