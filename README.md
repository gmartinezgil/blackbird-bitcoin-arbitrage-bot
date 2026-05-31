# 🚀 Blackbird Bitcoin HFT Arbitrage Engine

<p align="center">
<b>Institutional-Grade High-Frequency Bitcoin Arbitrage Infrastructure</b>
</p>

<p align="center">
Built with Java 21 • Virtual Threads • LMAX Disruptor • Smile ML • Next.js
</p>

![Blackbird Bitcoin HFT Arbitrage Engine](./assets/gifs/app-demo.gif)

---

# Overview

Blackbird is a high-performance Bitcoin arbitrage platform designed to identify and exploit spatial inefficiencies across global cryptocurrency exchanges.

Unlike retail trading bots that rely on polling APIs and heavyweight frameworks, Blackbird was engineered using low-latency financial system principles commonly found in hedge funds, proprietary trading firms, and market-making infrastructure.

The platform continuously monitors multiple exchanges in real time, detects profitable spread opportunities, evaluates risk conditions using machine learning models, and executes synchronized arbitrage transactions with microsecond-level latency.

---

# Live Dashboard

### Features

- Real-Time Order Book Visualization
- Exchange Spread Monitoring
- Wallet Health Monitoring
- Volatility Detection
- Arbitrage Opportunity Scanner
- Execution Analytics
- Historical P&L Tracking
- Liquidity Routing Heatmaps

# 📸 Screenshots

## Dashboard
![Dashboard](./assets/screenshots/dashboard.png)

---

# System Architecture

## Backend

The backend engine is designed around ultra-low latency principles.

### Core Technologies

| Component | Technology |
|------------|------------|
| Language | Java 21 |
| Concurrency | Virtual Threads |
| Event Processing | LMAX Disruptor |
| REST API | Jersey |
| WebSocket Layer | Grizzly |
| Machine Learning | Smile 2.6 |
| Persistence | JSONL |
| Containerization | Docker |

---

# Arbitrage Workflow

1. Receive market data from exchanges.
2. Normalize order book snapshots.
3. Detect spread opportunities.
4. Calculate execution profitability.
5. Apply volatility filters.
6. Verify inventory health.
7. Execute synchronized trades.
8. Persist execution telemetry.

---

# Supported Exchanges

| Exchange | Connectivity | Role |
|-----------|-------------|---------|
| Binance | WebSocket | Primary |
| Kraken | WebSocket | Primary |
| Coinbase | WebSocket | Routing |
| OKX | WebSocket | Routing |
| Bybit | WebSocket | Routing |

---

# Machine Learning Risk Layer

Blackbird includes a continuous market regime analysis engine.

The ML layer continuously computes:

- Standard Deviation
- Volatility Clustering
- Regime Detection
- Liquidity Fragmentation
- Spread Stability Metrics

### Variance Model

```math
\sigma=\sqrt{\frac{\sum(x-\mu)^2}{N}}
```

When abnormal volatility is detected:

- Position sizing reduced automatically
- Slippage limits widened
- Risk exposure throttled
- Capital preservation mode activated

---

# Inventory Rebalancing Engine

Traditional arbitrage bots eventually run out of inventory on one side of the market.

Blackbird solves this using:

## Dynamic Inventory Skew

Execution thresholds increase as inventory decreases.

## Automated Treasury Rebalancing

Capital is periodically redistributed across exchanges to maintain operational liquidity.

### Benefits

- Continuous operation
- Lower downtime
- Better capital utilization
- Reduced transfer frequency

---

# Persistence Layer

Instead of relying on relational databases:

```text
trade_ledger.jsonl
```

### Advantages

- Zero database overhead
- Fast recovery
- Append-only safety
- Easy auditability
- Historical replay support

---

# Performance Targets

| Metric | Target |
|---------|---------|
| Tick Processing | < 5 µs |
| Spread Detection | < 50 µs |
| Order Routing | < 1 ms |
| Dashboard Latency | < 100 ms |
| Memory Allocation | Near Zero |

---

# Deployment

Launch the entire ecosystem:

```bash
docker-compose up --build
```

Backend services, machine learning pipelines, and the real-time dashboard will be deployed automatically.
Once deployed use http://localhost:3000 to access it.

---

# 🏗 Presentation

![Architecture](./assets/gifs/investor-deck-animated.gif)


**Blackbird Hedge Fund Presentation**
- 📄 [Presentation](./docs/investor-deck.pdf)
---

# Roadmap

- [x] Multi-Exchange Arbitrage
- [x] Real-Time Dashboard
- [x] Machine Learning Risk Layer
- [x] Inventory Management
- [ ] Cross-Chain Arbitrage
- [ ] Reinforcement Learning Execution
- [ ] Futures Funding Arbitrage
- [ ] Market Making Engine
- [ ] Institutional OMS Integration

---

# Author

**Gerardo Martinez Gil**

Founder of the Blackbird Hedge Fund Ecosystem

Building AI, Web3, Quantitative Finance and High-Frequency Trading Infrastructure.

Visit [BitInvestment OU](https://bitinvestment.io) for more information.
