package com.blackbird.hedgefund.bitcoin.core;

import java.util.concurrent.ConcurrentLinkedQueue;

public class VolatilityGuard {
    private static final int WINDOW_SIZE = 50;
    private final ConcurrentLinkedQueue<Double> midPriceWindow = new ConcurrentLinkedQueue<>();

    // Default baseline parameters
    private double currentStdDev = 0.0;
    private double dynamicSlippageMultiplier = 1.0;
    private double dynamicSizeMultiplier = 1.0;

    /**
     * Ingests real-time top-of-book prices to re-calculate standard deviation.
     */
    public synchronized void trackPrice(double bid, double ask) {
        double midPrice = (bid + ask) / 2.0;
        midPriceWindow.add(midPrice);

        if (midPriceWindow.size() > WINDOW_SIZE) {
            midPriceWindow.poll();
        }

        calculateMetrics();
    }

    private void calculateMetrics() {
        int size = midPriceWindow.size();
        if (size < 2) return;

        double sum = 0.0;
        for (double price : midPriceWindow) {
            sum += price;
        }
        double mean = sum / size;

        double sqSum = 0.0;
        for (double price : midPriceWindow) {
            sqSum += Math.pow(price - mean, 2);
        }

        // $ \sigma = \sqrt{\frac{\sum (x - \mu)^2}{N}} $
        this.currentStdDev = Math.sqrt(sqSum / size);

        // Volatility regime threshold checks
        if (this.currentStdDev > 15.0) {
            // High Volatility Regime: Defensive posturing initiated
            this.dynamicSlippageMultiplier = 2.5; // Widen the slippage limit to avoid partial fills
            this.dynamicSizeMultiplier = 0.4;     // Drop order sizes by 60% to mitigate capital risk
        } else if (this.currentStdDev > 5.0) {
            // Elevated Volatility Regime: Moderate scaling
            this.dynamicSlippageMultiplier = 1.5;
            this.dynamicSizeMultiplier = 0.8;
        } else {
            // Normal Regime: Maximum efficiency parameters
            this.dynamicSlippageMultiplier = 1.0;
            this.dynamicSizeMultiplier = 1.0;
        }
    }

    public double getAdjustedSize(double baseSize) {
        return baseSize * dynamicSizeMultiplier;
    }

    public double getAdjustedSlippage(double baseSlippage) {
        return baseSlippage * dynamicSlippageMultiplier;
    }

    public double getCurrentStdDev() {
        return currentStdDev;
    }

    public boolean isAnomalous() {
        return currentStdDev > 15.0;
    }
}