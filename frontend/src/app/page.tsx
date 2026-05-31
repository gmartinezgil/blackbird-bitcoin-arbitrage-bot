'use client';

import React, { useEffect, useState } from 'react';
import { LineChart, Line, AreaChart, Area, XAxis, YAxis, Tooltip, ResponsiveContainer } from 'recharts';

interface TradeDetails {
  buyExchange: string;
  buyPrice: number;
  sellExchange: string;
  sellPrice: number;
  sizeBtc: number;
  netProfitUsd: number;
  executedAt: number;
}

interface ExchangeBalance {
  usd: number;
  btc: number;
}

interface TelemetryMessage {
  type: string;
  timestamp: number;
  message?: string;
  trades?: TradeDetails[];
  details?: TradeDetails;
  balances?: {
    binance: ExchangeBalance;
    kraken: ExchangeBalance;
    okx: ExchangeBalance;
    coinbase: ExchangeBalance;
    bybit: ExchangeBalance;
  };
}

type SortKey = 'executedAt' | 'buyExchange' | 'buyPrice' | 'sellExchange' | 'sellPrice' | 'sizeBtc' | 'netProfitUsd';
type SortDirection = 'asc' | 'desc';

const formatUSD = (val: number) => new Intl.NumberFormat('en-US', { style: 'currency', currency: 'USD' }).format(val);
const formatBTC = (val: number) => new Intl.NumberFormat('en-US', { minimumFractionDigits: 5, maximumFractionDigits: 5 }).format(val) + ' BTC';
const formatTime = (timestamp?: number) => {
  if (!timestamp) return 'N/A';
  const d = new Date(timestamp);
  return `${d.toLocaleTimeString('en-US', { hour12: false })}.${d.getMilliseconds().toString().padStart(3, '0')}`;
};

export default function Dashboard() {
  const [trades, setTrades] = useState<TradeDetails[]>([]);
  const [balances, setBalances] = useState<TelemetryMessage['balances'] | null>(null);
  const [totalPnL, setTotalPnL] = useState<number>(0);
  const [pnlHistory, setPnlHistory] = useState<{ time: string; pnl: number }[]>([]);
  const [connected, setConnected] = useState<boolean>(false);
  const [systemAlert, setSystemAlert] = useState<string | null>(null);
  const [expandedRow, setExpandedRow] = useState<number | null>(null);

  // Sorting State
  const [sortColumn, setSortColumn] = useState<SortKey>('executedAt');
  const [sortDirection, setSortDirection] = useState<SortDirection>('desc');

  const EXCHANGES = ['Binance', 'Kraken', 'OKX', 'Coinbase', 'Bybit'];

  useEffect(() => {
    let ws: WebSocket;
    let reconnectTimeout: NodeJS.Timeout;
    let keepAliveInterval: NodeJS.Timeout;

    const connectToEngine = () => {
      ws = new WebSocket('ws://127.0.0.1:8080/telemetry');

      ws.onopen = () => {
        setConnected(true);
        keepAliveInterval = setInterval(() => {
          if (ws.readyState === WebSocket.OPEN) ws.send(JSON.stringify({ type: "PING" }));
        }, 20000);
      };

      ws.onclose = () => {
        setConnected(false);
        clearInterval(keepAliveInterval);
        reconnectTimeout = setTimeout(connectToEngine, 2000);
      };

      ws.onmessage = (event) => {
        try {
          const rawData = event.data.trim();
          if (!rawData) return;

          const jsonChunks = rawData.split(/}(?={)/).map((chunk: string, i: number, arr: string[]) => i === arr.length - 1 ? chunk : chunk + '}');

          let newPnLDelta = 0;
          const incomingTrades: TradeDetails[] = [];

          for (const chunk of jsonChunks) {
            const data: TelemetryMessage = JSON.parse(chunk);

            if (data.type === 'HISTORY' && data.trades) {
              const historicalPnL = data.trades.reduce((sum, trade) => sum + trade.netProfitUsd, 0);
              const formattedHistory = data.trades.map(t => ({ ...t, executedAt: t.executedAt || Date.now() })).reverse();

              setTrades(formattedHistory);
              setTotalPnL(historicalPnL);

              let runningPnl = 0;
              const histLine = data.trades.map(t => {
                runningPnl += t.netProfitUsd;
                return { time: formatTime(t.executedAt), pnl: runningPnl };
              });
              setPnlHistory(histLine.slice(-50));
              continue;
            }

            if (data.type === 'SYSTEM_ALERT' && data.message) {
              setSystemAlert(`[${formatTime(data.timestamp)}] ${data.message}`);
              setTimeout(() => setSystemAlert(null), 8000);
            }

            if (data.balances) setBalances(data.balances);

            if (data.type === 'EXECUTION' && data.details) {
              incomingTrades.push({ ...data.details, executedAt: data.timestamp || Date.now() });
              newPnLDelta += data.details.netProfitUsd;
            }
          }

          if (incomingTrades.length > 0) {
            setTotalPnL((prev) => {
              const newTotal = prev + newPnLDelta;
              setPnlHistory((hist) => [...hist, { time: formatTime(Date.now()), pnl: newTotal }].slice(-50));
              return newTotal;
            });
            setTrades((prev) => [...incomingTrades.reverse(), ...prev]);
          }
        } catch (error) {
          console.error("[TELEMETRY PARSE ERROR]", error);
        }
      };
    };

    connectToEngine();

    return () => {
      clearTimeout(reconnectTimeout);
      clearInterval(keepAliveInterval);
      if (ws) ws.close();
    };
  }, []);

  const heatmapData = EXCHANGES.map(buyEx => {
    return EXCHANGES.map(sellEx => {
      if (buyEx.toLowerCase() === sellEx.toLowerCase()) return 0;
      return trades.filter(t => t.buyExchange.toLowerCase() === buyEx.toLowerCase() && t.sellExchange.toLowerCase() === sellEx.toLowerCase()).length;
    });
  });
  const maxHeat = Math.max(...heatmapData.flat(), 1);

  const handleSort = (column: SortKey) => {
    if (sortColumn === column) {
      setSortDirection(sortDirection === 'asc' ? 'desc' : 'asc');
    } else {
      setSortColumn(column);
      setSortDirection('desc');
    }
  };

  const sortedTrades = [...trades].sort((a, b) => {
    let aVal = a[sortColumn];
    let bVal = b[sortColumn];

    if (typeof aVal === 'string') {
      return sortDirection === 'asc'
        ? (aVal as string).localeCompare(bVal as string)
        : (bVal as string).localeCompare(aVal as string);
    } else {
      return sortDirection === 'asc'
        ? (aVal as number) - (bVal as number)
        : (bVal as number) - (aVal as number);
    }
  });

  const generateDepthData = (buyPrice: number, sellPrice: number) => {
    const spread = sellPrice - buyPrice;
    const padding = spread * 2;
    return [
      { price: buyPrice - padding, askVolume: 5, bidVolume: 0 },
      { price: buyPrice, askVolume: 1, bidVolume: 0 },
      { price: buyPrice + (spread * 0.5), askVolume: 0.5, bidVolume: 0.5 },
      { price: sellPrice, askVolume: 0, bidVolume: 1 },
      { price: sellPrice + padding, askVolume: 0, bidVolume: 5 },
    ];
  };

  const getSortIndicator = (column: SortKey) => {
    if (sortColumn !== column) return ' ↕';
    return sortDirection === 'asc' ? ' ▲' : ' ▼';
  };

  return (
    <div style={{ padding: '24px', fontFamily: 'sans-serif', backgroundColor: '#0f172a', color: '#f8fafc', minHeight: '100vh' }}>

      {/* HEADER WITH SPARKLINE */}
      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'flex-start', borderBottom: '1px solid #334155', paddingBottom: '16px' }}>
        <div>
          <h1 style={{ fontSize: '24px', fontWeight: 'bold', margin: 0 }}>HFT Arbitrage Live Monitor</h1>
          <p style={{ margin: '4px 0 0 0', color: connected ? '#10b981' : '#ef4444' }}>
            ● {connected ? 'Engine Pipeline Online' : 'Connecting to Core Disruption Buffer...'}
          </p>
        </div>

        <div style={{ display: 'flex', alignItems: 'center', gap: '24px' }}>
          <div style={{ width: '200px', height: '60px' }}>
            <ResponsiveContainer width="100%" height="100%">
              <LineChart data={pnlHistory}>
                <Line type="monotone" dataKey="pnl" stroke="#10b981" strokeWidth={3} dot={false} isAnimationActive={false} />
              </LineChart>
            </ResponsiveContainer>
          </div>
          <div style={{ textAlign: 'right' }}>
            <span style={{ fontSize: '14px', color: '#94a3b8' }}>Cumulative Net P&L</span>
            <h2 style={{ fontSize: '32px', fontWeight: 'bold', color: '#10b981', margin: 0 }}>
              +{formatUSD(totalPnL)}
            </h2>
          </div>
        </div>
      </div>

      {/* Institutional Infinitum Diagnostics Banner */}
      <div style={{ marginTop: '24px', backgroundColor: '#1e293b', borderLeft: '4px solid #f59e0b', padding: '16px', borderRadius: '4px' }}>
        <h4 style={{ margin: '0 0 8px 0', color: '#f59e0b', textTransform: 'uppercase', fontSize: '14px' }}>
          ⚙️ Infinitum Mode Active: System Mechanics
        </h4>
        <p style={{ margin: 0, fontSize: '14px', lineHeight: '1.5', color: '#cbd5e1' }}>
          This engine utilizes a <strong>Continuous Infinitum Loop</strong> powered by two institutional mechanisms.
          First, it employs <strong>Inventory-Skewed Pricing</strong>: as asset inventory depletes on a specific exchange, the algorithm dynamically demands a significantly higher net spread to execute, protecting remaining capital.
          Second, an asynchronous <strong>Clearing House Engine</strong> simulates periodic on-chain treasury transfers (accounting for network fees) to redistribute capital across all venues if a wallet drops below 20% health. This guarantees the bot trades infinitely, 24/7.
        </p>
      </div>

      {systemAlert && (
        <div style={{ marginTop: '16px', backgroundColor: '#7f1d1d', color: '#fca5a5', padding: '12px 16px', borderRadius: '4px', fontWeight: 'bold', fontSize: '14px' }}>
          🚨 {systemAlert}
        </div>
      )}

      {/* MID-SECTION: BALANCES & COLOR-ALIGNED HEATMAP */}
      <div style={{ display: 'grid', gridTemplateColumns: '3fr 1.2fr', gap: '24px', marginTop: '24px' }}>

        <div>
          <h3 style={{ margin: '0 0 12px 0', color: '#94a3b8' }}>Liquidity Venue Book Ledger</h3>
          <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(180px, 1fr))', gap: '16px' }}>
            {balances && Object.entries(balances).map(([exchange, data]) => (
              <div key={exchange} style={{ backgroundColor: '#1e293b', padding: '16px', borderRadius: '8px', border: '1px solid #334155' }}>
                <h4 style={{ margin: '0 0 12px 0', textTransform: 'uppercase', color: '#38bdf8' }}>{exchange}</h4>
                <p style={{ margin: '4px 0', fontSize: '14px' }}>Cash: <strong>{formatUSD(data.usd)}</strong></p>
                <p style={{ margin: '4px 0', fontSize: '14px' }}>Assets: <strong>{formatBTC(data.btc)}</strong></p>
              </div>
            ))}
          </div>
        </div>

        <div style={{ backgroundColor: '#1e293b', padding: '16px', borderRadius: '8px', border: '1px solid #334155' }}>
          <h3 style={{ margin: '0 0 12px 0', color: '#94a3b8', fontSize: '14px', textAlign: 'center' }}>Alpha Routing Matrix</h3>
          <div style={{ display: 'grid', gridTemplateColumns: '45px repeat(5, 1fr)', gap: '4px' }}>
            <div />
            {EXCHANGES.map(ex => <div key={`col-${ex}`} style={{ fontSize: '10px', color: '#10b981', fontWeight: 'bold', textAlign: 'center' }}>{ex.substring(0,3)}</div>)}

            {EXCHANGES.map((buyEx, rowIdx) => (
              <React.Fragment key={`row-${buyEx}`}>
                <div style={{ fontSize: '10px', color: '#f43f5e', fontWeight: 'bold', alignSelf: 'center' }}>{buyEx.substring(0,3)}</div>
                {EXCHANGES.map((sellEx, colIdx) => {
                  const count = heatmapData[rowIdx][colIdx];
                  const intensity = count > 0 ? 0.15 + (0.85 * (count / maxHeat)) : 0;
                  const cellBg = count > 0 ? `rgba(245, 158, 11, ${intensity})` : 'transparent';

                  return (
                    <div key={`${buyEx}-${sellEx}`}
                         style={{
                           height: '24px',
                           backgroundColor: cellBg,
                           border: count > 0 ? '1px solid #f59e0b' : '1px solid #334155',
                           borderRadius: '2px',
                           display: 'flex',
                           alignItems: 'center',
                           justifyContent: 'center',
                           fontSize: '9px',
                           color: '#e2e8f0'
                         }}
                         title={`${buyEx} (Buy) ➔ ${sellEx} (Sell): ${count} trades`}
                    >
                      {count > 0 ? count : ''}
                    </div>
                  );
                })}
              </React.Fragment>
            ))}
          </div>
          <div style={{ display: 'flex', justifyContent: 'space-between', marginTop: '12px', fontSize: '10px' }}>
            <span style={{ color: '#f43f5e' }}>● Rows: Buy Source</span>
            <span style={{ color: '#10b981' }}>● Cols: Sell Target</span>
          </div>
        </div>
      </div>

      {/* SCROLLABLE & SORTABLE STREAM */}
      <h3 style={{ marginTop: '32px', color: '#94a3b8' }}>Real-time Execution Stream (Click Headers to Sort / Click Rows to Expand)</h3>

      <div style={{ marginTop: '12px', backgroundColor: '#1e293b', borderRadius: '8px', border: '1px solid #334155', maxHeight: '450px', overflowY: 'auto' }}>
        <table style={{ width: '100%', borderCollapse: 'collapse', textAlign: 'left' }}>
          <thead style={{ position: 'sticky', top: 0, backgroundColor: '#0f172a', zIndex: 10, boxShadow: '0 2px 2px -1px rgba(0,0,0,0.4)' }}>
            <tr style={{ color: '#94a3b8', fontSize: '14px', cursor: 'pointer' }}>
              <th onClick={() => handleSort('executedAt')} style={{ padding: '12px', userSelect: 'none' }}>Execution Time{getSortIndicator('executedAt')}</th>
              <th onClick={() => handleSort('buyExchange')} style={{ padding: '12px', userSelect: 'none', color: '#f43f5e' }}>Buy Venue{getSortIndicator('buyExchange')}</th>
              <th onClick={() => handleSort('buyPrice')} style={{ padding: '12px', userSelect: 'none' }}>Buy Price{getSortIndicator('buyPrice')}</th>
              <th onClick={() => handleSort('sellExchange')} style={{ padding: '12px', userSelect: 'none', color: '#10b981' }}>Sell Venue{getSortIndicator('sellExchange')}</th>
              <th onClick={() => handleSort('sellPrice')} style={{ padding: '12px', userSelect: 'none' }}>Sell Price{getSortIndicator('sellPrice')}</th>
              <th onClick={() => handleSort('sizeBtc')} style={{ padding: '12px', userSelect: 'none' }}>Allocation{getSortIndicator('sizeBtc')}</th>
              <th onClick={() => handleSort('netProfitUsd')} style={{ padding: '12px', userSelect: 'none', color: '#10b981' }}>Net Alpha Return{getSortIndicator('netProfitUsd')}</th>
            </tr>
          </thead>
          <tbody>
            {sortedTrades.map((trade, i) => (
              <React.Fragment key={`${trade.executedAt}-${trade.buyExchange}-${trade.sellExchange}-${trade.sizeBtc}-${i}`}>

                <tr
                  onClick={() => setExpandedRow(expandedRow === i ? null : i)}
                  style={{ borderBottom: '1px solid #334155', fontSize: '14px', cursor: 'pointer', backgroundColor: expandedRow === i ? '#223047' : 'transparent', transition: 'background-color 0.15s ease' }}
                >
                  <td style={{ padding: '12px', color: '#94a3b8' }}>{formatTime(trade.executedAt)}</td>
                  <td style={{ padding: '12px', fontWeight: 'bold', color: '#f43f5e' }}>{trade.buyExchange}</td>
                  <td style={{ padding: '12px' }}>{formatUSD(trade.buyPrice)}</td>
                  <td style={{ padding: '12px', fontWeight: 'bold', color: '#10b981' }}>{trade.sellExchange}</td>
                  <td style={{ padding: '12px' }}>{formatUSD(trade.sellPrice)}</td>
                  <td style={{ padding: '12px' }}>{formatBTC(trade.sizeBtc)}</td>
                  <td style={{ padding: '12px', fontWeight: 'bold', color: '#10b981' }}>+{formatUSD(trade.netProfitUsd)}</td>
                </tr>

                {expandedRow === i && (
                  <tr style={{ backgroundColor: '#0f172a' }}>
                    <td colSpan={7} style={{ padding: '24px' }}>
                      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '16px' }}>
                        <h4 style={{ margin: 0, color: '#e2e8f0' }}>Cross-Venue Order Book Synthesis</h4>
                        <span style={{ fontSize: '12px', color: '#f59e0b', backgroundColor: 'rgba(245, 158, 11, 0.1)', padding: '4px 8px', borderRadius: '4px' }}>
                          Alpha Spread: {formatUSD(trade.sellPrice - trade.buyPrice)}
                        </span>
                      </div>
                      <div style={{ height: '200px', width: '100%' }}>
                        <ResponsiveContainer>
                          <AreaChart data={generateDepthData(trade.buyPrice, trade.sellPrice)} margin={{ top: 10, right: 30, left: 0, bottom: 0 }}>
                            <defs>
                              <linearGradient id="colorAsk" x1="0" y1="0" x2="0" y2="1">
                                <stop offset="5%" stopColor="#f43f5e" stopOpacity={0.3}/>
                                <stop offset="95%" stopColor="#f43f5e" stopOpacity={0}/>
                              </linearGradient>
                              <linearGradient id="colorBid" x1="0" y1="0" x2="0" y2="1">
                                <stop offset="5%" stopColor="#10b981" stopOpacity={0.3}/>
                                <stop offset="95%" stopColor="#10b981" stopOpacity={0}/>
                              </linearGradient>
                            </defs>
                            <XAxis dataKey="price" domain={['dataMin', 'dataMax']} type="number" tickFormatter={(val) => `$${val.toLocaleString()}`} stroke="#64748b" />
                            <YAxis hide />
                            <Tooltip contentStyle={{ backgroundColor: '#1e293b', border: '1px solid #334155' }} labelFormatter={(label) => formatUSD(Number(label))} />
                            <Area type="monotone" dataKey="askVolume" name={`Ask Book (${trade.buyExchange})`} stroke="#f43f5e" fillOpacity={1} fill="url(#colorAsk)" />
                            <Area type="monotone" dataKey="bidVolume" name={`Bid Book (${trade.sellExchange})`} stroke="#10b981" fillOpacity={1} fill="url(#colorBid)" />
                          </AreaChart>
                        </ResponsiveContainer>
                      </div>
                    </td>
                  </tr>
                )}
              </React.Fragment>
            ))}
            {trades.length === 0 && (
              <tr>
                <td colSpan={7} style={{ padding: '24px', textAlign: 'center', color: '#64748b' }}>
                  Awaiting spatial arbitrage confirmations from LMAX ring buffer...
                </td>
              </tr>
            )}
          </tbody>
        </table>
      </div>
    </div>
  );
}