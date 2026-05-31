package com.blackbird.hedgefund.bitcoin.core;

import com.lmax.disruptor.EventHandler;

public class StrategyEngine implements EventHandler<MarketDataEvent> {

    // Exchange Mapping Constants
    private static final byte BINANCE = 1;
    private static final byte KRAKEN = 2;
    private static final byte OKX = 3;
    private static final byte COINBASE = 4;
    private static final byte BYBIT = 5;
    private static final int EXCHANGE_COUNT = 6;

    // Order Book L1 Real-time State Arrays
    private final double[] bestBidPrice = new double[EXCHANGE_COUNT];
    private final double[] bestBidQty = new double[EXCHANGE_COUNT];
    private final double[] bestAskPrice = new double[EXCHANGE_COUNT];
    private final double[] bestAskQty = new double[EXCHANGE_COUNT];

    // Wallet Balances Setup (Initial Allocation)
    private final double[] usdBalance = {0.0, 250000.00, 250000.00, 250000.00, 250000.00, 250000.00};
    private final double[] btcBalance = {0.0, 2.5, 2.5, 2.5, 2.5, 2.5};

    // --- Separate Ingestion Trackers ---
    private final long[] totalTicksProcessed = new long[EXCHANGE_COUNT];
    private static final int PROGRESS_MILESTONE = 1000; // Log status every 1000 messages

    // Operating Costs & Execution Controls
    private static final double TAKER_FEE_RATE = /*0.0010*//*0.0002*/0.0003;

    // --- RISK MANAGEMENT & CIRCUIT BREAKERS ---
    private boolean circuitBreakerTripped = false;
    private double initialTotalEquityUsd = 1250000.0; // 5 exchanges * $250k
    private static final double MAX_DRAWDOWN_PERCENT = 0.02; // Trip if equity drops 2%

    // --- DYNAMIC AI PARAMETERS ---
    // Volatile ensures changes from the ML thread are instantly visible to the LMAX thread
    private volatile double dynamicTradeSizeBtc = 1.0;
    private volatile double dynamicSlippageHaircut = 0.00005; // Base 0.5 bps

    private final MarketIntelligenceEngine mlEngine;
    private final RebalancingEngine rebalanceEngine;
    private final VolatilityGuard volatilityGuard = new VolatilityGuard();

    private long lastExecutionTimeNs = 0;
    private static final long COOLDOWN_NS = 500_000_000L;

    public StrategyEngine() {
        // 1. Boot up the Predictive ML Pipeline
        this.mlEngine = new MarketIntelligenceEngine(this);
        this.mlEngine.startAsyncTraining();
        // 2. Boot up the Infinitum Clearing House
        this.rebalanceEngine = new RebalancingEngine(this);
        this.rebalanceEngine.startInfinitumLoop();
    }

    @Override
    public void onEvent(MarketDataEvent event, long sequence, boolean endOfBatch) {
        byte extId = event.exchangeId;

        // 1. Mutate state arrays instantly from the incoming Disruptor sequence
        this.bestBidPrice[extId] = event.bestBidPrice;
        this.bestBidQty[extId] = event.bestBidQty;
        this.bestAskPrice[extId] = event.bestAskPrice;
        this.bestAskQty[extId] = event.bestAskQty;

        // Feed the ML engine the latest state across all venues
        mlEngine.ingestSnapshot(bestBidPrice[1], bestBidPrice[2], bestBidPrice[3], bestBidPrice[4], bestBidPrice[5]);

        // 2. Track ingestion health per platform
        totalTicksProcessed[extId]++;
        if (totalTicksProcessed[extId] % PROGRESS_MILESTONE == 0) {
            String name = (extId == BINANCE) ? "BINANCE" : (extId == KRAKEN) ? "KRAKEN" :
                    (extId == OKX) ? "OKX" : (extId == COINBASE) ? "COINBASE" : "BYBIT";
            System.out.printf("[📊 PROGRESS] Processed %d messages from %s (Stream Alive)\n",
                    totalTicksProcessed[extId], name);
        }

        // 3. Global Latency Cooldown Guard
        long currentTimeNs = System.nanoTime();
        if (currentTimeNs - lastExecutionTimeNs < COOLDOWN_NS) {
            return;
        }

        // 4. THE COMPLETE CROSS-MARKET ARBITRAGE EVALUATION MATRIX (20 Permutations)

        // --- BINANCE PAIRS ---
        evaluateArbitrage(BINANCE, KRAKEN, currentTimeNs);
        evaluateArbitrage(BINANCE, OKX, currentTimeNs);
        evaluateArbitrage(BINANCE, COINBASE, currentTimeNs);
        evaluateArbitrage(BINANCE, BYBIT, currentTimeNs);

        // --- KRAKEN PAIRS ---
        evaluateArbitrage(KRAKEN, BINANCE, currentTimeNs);
        evaluateArbitrage(KRAKEN, OKX, currentTimeNs);
        evaluateArbitrage(KRAKEN, COINBASE, currentTimeNs);
        evaluateArbitrage(KRAKEN, BYBIT, currentTimeNs);

        // --- OKX PAIRS ---
        evaluateArbitrage(OKX, BINANCE, currentTimeNs);
        evaluateArbitrage(OKX, KRAKEN, currentTimeNs);
        evaluateArbitrage(OKX, COINBASE, currentTimeNs);
        evaluateArbitrage(OKX, BYBIT, currentTimeNs);

        // --- COINBASE PAIRS ---
        evaluateArbitrage(COINBASE, BINANCE, currentTimeNs);
        evaluateArbitrage(COINBASE, KRAKEN, currentTimeNs);
        evaluateArbitrage(COINBASE, OKX, currentTimeNs);
        evaluateArbitrage(COINBASE, BYBIT, currentTimeNs);

        // --- BYBIT PAIRS ---
        evaluateArbitrage(BYBIT, BINANCE, currentTimeNs);
        evaluateArbitrage(BYBIT, KRAKEN, currentTimeNs);
        evaluateArbitrage(BYBIT, OKX, currentTimeNs);
        evaluateArbitrage(BYBIT, COINBASE, currentTimeNs);
    }

    private void evaluateArbitrage(byte buyEx, byte sellEx, long currentTimeNs) {
        if (circuitBreakerTripped) return;

        // Slippage Haircut to simulate real order book execution risk
        double askPrice = bestAskPrice[buyEx] * (1.0 + dynamicSlippageHaircut);
        double bidPrice = bestBidPrice[sellEx] * (1.0 - dynamicSlippageHaircut);

        if (askPrice == 0 || bidPrice == 0) return;

        if (bidPrice > askPrice) {
            double availableLiquidity = Math.min(dynamicTradeSizeBtc,
                    Math.min(bestAskQty[buyEx], bestBidQty[sellEx]));

            double maxBtcWeCanBuy = usdBalance[buyEx] / (askPrice * (1.0 + TAKER_FEE_RATE));
            double maxBtcWeCanSell = btcBalance[sellEx];

            double executionSize = Math.min(availableLiquidity, Math.min(maxBtcWeCanBuy, maxBtcWeCanSell));
            if (executionSize <= 0.0001) return;

            double buyGrossCost = executionSize * askPrice;
            double buyFee = buyGrossCost * TAKER_FEE_RATE;
            double totalBuyCost = buyGrossCost + buyFee;

            double sellGrossIncome = executionSize * bidPrice;
            double sellFee = sellGrossIncome * TAKER_FEE_RATE;
            double netSellIncome = sellGrossIncome - sellFee;

            double netProfit = netSellIncome - totalBuyCost;

            // INVENTORY-SKEWED PRICING ---
            double buySkew = calculateInventorySkew(buyEx, true);
            double sellSkew = calculateInventorySkew(sellEx, false);

            // The required profit is no longer > $0. It scales dynamically based on inventory risk!
            // Baseline is $0.50, but it scales up to 5x ($2.50) if wallets are heavily depleted.
            double requiredMinimumProfit = 0.50 * Math.max(buySkew, sellSkew);

            if (netProfit > requiredMinimumProfit) {
                executeSimulatedTrade(buyEx, sellEx, executionSize, askPrice, totalBuyCost, bidPrice, netSellIncome, netProfit, currentTimeNs);
                performRealTimeRiskCheck();
            }
        }
    }

    private void performRealTimeRiskCheck() {
        // Dynamic Equity Calculation across all active venues
        double currentTotalEquity = 0;
        double referenceBtcPrice = bestBidPrice[1]; // Use Binance as index price

        for (int i = 1; i <= 5; i++) {
            currentTotalEquity += usdBalance[i] + (btcBalance[i] * referenceBtcPrice);
        }

        double currentDrawdown = (initialTotalEquityUsd - currentTotalEquity) / initialTotalEquityUsd;

        if (currentDrawdown >= MAX_DRAWDOWN_PERCENT) {
            this.circuitBreakerTripped = true;
            System.err.printf("[🛑 CIRCUIT BREAKER TRIPPED] Maximum Drawdown Exceeded! Drawdown: %.2f%%\n", currentDrawdown * 100);
        }
    }

    private void executeSimulatedTrade(byte buyEx, byte sellEx, double size,
                                       double buyPrice, double totalCost,
                                       double sellPrice, double netIncome,
                                       double netProfit, long currentTimeNs) {
        // 1. Mutate balances in the core HFT thread
        usdBalance[buyEx] -= totalCost;
        btcBalance[buyEx] += size;
        btcBalance[sellEx] -= size;
        usdBalance[sellEx] += netIncome;

        this.lastExecutionTimeNs = currentTimeNs;

        String buyExName = (buyEx == BINANCE) ? "Binance" :
                (buyEx == KRAKEN) ? "Kraken" :
                        (buyEx == OKX) ? "OKX" :
                                (buyEx == COINBASE) ? "Coinbase" : "Bybit";

        String sellExName = (sellEx == BINANCE) ? "Binance" :
                (sellEx == KRAKEN) ? "Kraken" :
                        (sellEx == OKX) ? "OKX" :
                                (sellEx == COINBASE) ? "Coinbase" : "Bybit";

        // 2. Clear terminal logging for the local console
        System.out.println("\n==========================================================================");
        System.out.printf("[🚨 ARBITRAGE EXECUTED] Size: %.4f BTC\n", size);
        System.out.printf("  BUY  on [%s] @ $%.2f | Total Cost: $%.2f\n", buyExName, buyPrice, totalCost);
        System.out.printf("  SELL on [%s] @ $%.2f | Net Income: $%.2f\n", sellExName, sellPrice, netIncome);
        System.out.printf("  🔥 NET REALIZED PROFIT: +$%.4f USD\n", netProfit);
        System.out.println("--------------------------------------------------------------------------");
        System.out.println("  UPDATED WALLET BALANCES:");
        System.out.printf("    Binance: Cash = $%.2f USD | Holdings = %.4f BTC\n", usdBalance[BINANCE], btcBalance[BINANCE]);
        System.out.printf("    Kraken:  Cash = $%.2f USD | Holdings = %.4f BTC\n", usdBalance[KRAKEN], btcBalance[KRAKEN]);
        System.out.printf("    OKX:     Cash = $%.2f USD | Holdings = %.4f BTC\n", usdBalance[OKX], btcBalance[OKX]);
        System.out.println("==========================================================================\n");

        // 3. Generate JSON Payload safely passing all active exchange data sets
        String jsonPayload = TelemetryManager.formatExecutionJson(
                buyExName, buyPrice, sellExName, sellPrice, size, netProfit,
                usdBalance[BINANCE], btcBalance[BINANCE],
                usdBalance[KRAKEN], btcBalance[KRAKEN],
                usdBalance[OKX], btcBalance[OKX],
                usdBalance[COINBASE], btcBalance[COINBASE],
                usdBalance[BYBIT], btcBalance[BYBIT]
        );

        // 4. Offload transmission and disk I/O safely to a Virtual Thread
        Thread.ofVirtual().start(() -> {
            TelemetryServer.broadcast(jsonPayload);
            TradeLogger.logTrade(jsonPayload);
            System.out.println("[OUTBOUND TELEMETRY] " + jsonPayload);
        });
    }

    /**
     * Called asynchronously by the MarketIntelligenceEngine
     */
    public void applyRegime(int regimeState) {
        if (regimeState == 1) { // High Volatility
            this.dynamicTradeSizeBtc = 0.25; // Reduce exposure footprint
            this.dynamicSlippageHaircut = 0.00025; // Widen slippage tolerance to 2.5 bps
        } else { // Stable Oscillation
            this.dynamicTradeSizeBtc = 2.0; // Maximize capital efficiency
            this.dynamicSlippageHaircut = 0.00005; // Tighten slippage back to 0.5 bps
        }
    }

    // Calculate an "Inventory Skew" multiplier based on remaining assets
    private double calculateInventorySkew(byte exchangeId, boolean isBuying) {
        double baselineUsd = 250000.0;
        double baselineBtc = 2.5;

        if (isBuying) {
            // We are spending USD. If USD is low, demand a higher profit margin.
            double healthRatio = usdBalance[exchangeId] / baselineUsd;
            if (healthRatio < 0.2) return 5.0; // Require 5x the normal spread if < 20% USD
            if (healthRatio < 0.5) return 2.0; // Require 2x the normal spread if < 50% USD
            return 1.0;
        } else {
            // We are selling BTC. If BTC is low, demand a higher profit margin.
            double healthRatio = btcBalance[exchangeId] / baselineBtc;
            if (healthRatio < 0.2) return 5.0; // Require 5x the normal spread if < 20% BTC
            if (healthRatio < 0.5) return 2.0; // Require 2x the normal spread if < 50% BTC
            return 1.0;
        }
    }

    /**
     * Executes a simulated on-chain treasury transfer to redistribute capital.
     */
    public synchronized void executePeriodicRebalance(double targetUsd, double targetBtc) {
        double networkFee = 50.0;
        boolean rebalanced = false;

        for (byte i = 1; i <= 5; i++) {
            if (usdBalance[i] < (targetUsd * 0.2) || btcBalance[i] < (targetBtc * 0.2)) {
                usdBalance[i] = targetUsd - networkFee;
                btcBalance[i] = targetBtc;
                System.out.println("[🔄 CLEARING HOUSE] Rebalanced Venue ID: " + i + " | Network Fee Deducted: $50.00");
                rebalanced = true;
            }
        }

        // If a rebalance occurred, alert the Web UI!
        if (rebalanced) {
            String payload = "{\"type\":\"SYSTEM_ALERT\",\"timestamp\":" + System.currentTimeMillis() + ",\"message\":\"Autonomous Clearing House Activated: Capital redistributed across venues to prevent inventory depletion.\"}";
            Thread.ofVirtual().start(() -> {
                try {
                    TelemetryServer.broadcast(payload);
                } catch (Exception e) {}
            });
        }
    }
}
