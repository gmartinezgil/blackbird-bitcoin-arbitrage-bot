package com.blackbird.hedgefund.bitcoin.core;

import smile.math.MathEx;
import smile.projection.PCA;

import java.util.Arrays;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

public class MarketIntelligenceEngine {

    // ML Rolling Window Configuration
    private static final int WINDOW_SIZE = 1000;
    private final double[][] priceHistory = new double[WINDOW_SIZE][5];
    private int tickCount = 0;

    // Volatility State (0 = Ranging/Stable, 1 = Flash Crash/High Volatility)
    public volatile int currentRegime = 0;
    public volatile double[] cointegrationWeights = new double[5];

    private final StrategyEngine engine;
    private final ScheduledExecutorService mlThread = Executors.newSingleThreadScheduledExecutor();

    public MarketIntelligenceEngine(StrategyEngine engine) {
        this.engine = engine;
    }

    /**
     * Non-blocking data ingestion called from the LMAX Disruptor
     */
    public void ingestSnapshot(double binance, double kraken, double okx, double coinbase, double bybit) {
        int index = tickCount % WINDOW_SIZE;
        priceHistory[index][0] = binance;
        priceHistory[index][1] = kraken;
        priceHistory[index][2] = okx;
        priceHistory[index][3] = coinbase;
        priceHistory[index][4] = bybit;
        tickCount++;
    }

    public void startAsyncTraining() {
        // Run the heavy PCA and Regime models every 5 seconds on a background thread
        mlThread.scheduleAtFixedRate(() -> {
            if (tickCount < WINDOW_SIZE) return; // Wait for enough data

            try {
                calculateRegime();
                calculateStatisticalArbitrage();
            } catch (Exception e) {
                System.err.println("[ML ENGINE] Training iteration failed: " + e.getMessage());
            }
        }, 5, 5, TimeUnit.SECONDS);
    }

    private void calculateRegime() {
        // Extract a single high-liquidity vector (e.g., Binance) to detect market-wide volatility
        double[] binancePrices = new double[WINDOW_SIZE];
        for (int i = 0; i < WINDOW_SIZE; i++) {
            binancePrices[i] = priceHistory[i][0];
        }

        // Calculate trailing standard deviation (volatility)
        double variance = MathEx.var(binancePrices);
        double stdDev = Math.sqrt(variance);
        double meanPrice = MathEx.mean(binancePrices);

        // Regime Classification
        // If price volatility exceeds 0.25% of the asset's mean, we enter Regime 1 (Flash Crash/High Volatility)
        double volatilityThreshold = meanPrice * 0.0025;

        if (stdDev > volatilityThreshold) {
            if (currentRegime != 1) {
                currentRegime = 1;
                System.out.println("[🧠 ML REGIME] Shift Detected: HIGH VOLATILITY. Tightening slippage risk.");
                engine.applyRegime(1);
            }
        } else {
            if (currentRegime != 0) {
                currentRegime = 0;
                System.out.println("[🧠 ML REGIME] Shift Detected: STABLE RANGE. Maximizing trade size.");
                engine.applyRegime(0);
            }
        }
    }

    private void calculateStatisticalArbitrage() {
        // Create a thread-safe copy of the data for matrix inversion
        double[][] dataCopy = new double[WINDOW_SIZE][5];
        for (int i = 0; i < WINDOW_SIZE; i++) {
            dataCopy[i] = Arrays.copyOf(priceHistory[i], 5);
        }

        // Run Principal Component Analysis (PCA) via Smile
        // Center the data to zero mean for accurate covariance matrix computation
        for (int j = 0; j < 5; j++) {
            double[] col = new double[WINDOW_SIZE];
            for (int i = 0; i < WINDOW_SIZE; i++) col[i] = dataCopy[i][j];
            double mean = MathEx.mean(col);
            for (int i = 0; i < WINDOW_SIZE; i++) dataCopy[i][j] -= mean;
        }

        PCA pca = PCA.fit(dataCopy);

        // Extract the primary eigenvector (the strongest correlation vector across all 5 exchanges)
        // If an exchange's live price deviates aggressively from this vector, it signals a Stat-Arb reversion
        cointegrationWeights = pca.getLoadings().col(0);
    }
}