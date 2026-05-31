package com.blackbird.hedgefund.bitcoin.core;

import jakarta.websocket.OnClose;
import jakarta.websocket.OnMessage;
import jakarta.websocket.OnOpen;
import jakarta.websocket.Session;
import jakarta.websocket.server.ServerEndpoint;
import org.glassfish.tyrus.server.Server;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

@ServerEndpoint(value = "/telemetry")
public class TelemetryServer {

    // Thread-safe session tracking for real-time web clients
    private static final Set<Session> clients = ConcurrentHashMap.newKeySet();

    @OnOpen
    public void onOpen(Session session) {
        clients.add(session);
        System.out.println("[📡 TELEMETRY SERVER] Frontend client linked: " + session.getId());

        // 1. Send the standard SYNC payload to populate wallet balances
        String syncPayload = "{\"type\":\"SYNC\",\"timestamp\":" + System.currentTimeMillis() + "," +
                "\"details\":null," +
                "\"balances\":{" +
                "\"binance\":{\"usd\":250000.00,\"btc\":2.5}," +
                "\"kraken\":{\"usd\":250000.00,\"btc\":2.5}," +
                "\"okx\":{\"usd\":250000.00,\"btc\":2.5}," +
                "\"coinbase\":{\"usd\":250000.00,\"btc\":2.5}," +
                "\"bybit\":{\"usd\":250000.00,\"btc\":2.5}}}";

        synchronized (session) {
            try {
                session.getBasicRemote().sendText(syncPayload);
            } catch (Exception e) {
                e.printStackTrace();
            }
        }

        // 2. Instantly push the historical ledger to populate the UI table and P&L
        String historyPayload = TradeLogger.getHistoricalPayload(50); // Load last 50 trades
        synchronized (session) {
            try {
                session.getBasicRemote().sendText(historyPayload);
            } catch (Exception e) {
                e.printStackTrace();
            }
        }

    }

    @OnClose
    public void onClose(Session session) {
        clients.remove(session);
        System.out.println("[📡 TELEMETRY SERVER] Frontend client unlinked: " + session.getId());
    }

    @OnMessage
    public void onMessage(String message, Session session) {
        // Silently consume the "PING" keep-alive frames from the Next.js frontend
        // This prevents the "Text message handler not found" IllegalStateException
        if (message.contains("PING")) {
            // Optional: you could send a "PONG" back, but it is not strictly necessary
            // as the inbound packet alone resets the container's idle timeout.
        }
    }

    /**
     * Non-blocking broadcast engine called from virtual threads inside StrategyEngine
     */
    /**
     * Synchronized broadcast engine to prevent TCP frame overlapping
     * from highly concurrent virtual threads.
     */
    public static void broadcast(String jsonPayload) {
        for (Session client : clients) {
            if (client.isOpen()) {
                // Synchronize on the client session to queue outbound frames sequentially
                synchronized (client) {
                    try {
                        client.getBasicRemote().sendText(jsonPayload);
                    } catch (Exception e) {
                        System.err.println("[📡 TELEMETRY ERROR] Frame drop on session " + client.getId() + ": " + e.getMessage());
                    }
                }
            }
        }
    }

    /**
     * Initializes the standalone server instance
     */
    public static void startServer() {
        // Force strict IPv4 binding to prevent IPv6 browser resolution drops
        Server server = new Server("127.0.0.1", 8080, "", null, TelemetryServer.class);
        try {
            server.start();
            System.out.println("[🚀 CONTAINER] Embedded Grizzly WebSocket Server online at ws://127.0.0.1:8080/telemetry");
        } catch (Exception e) {
            throw new RuntimeException("Failed to launch telemetry broadcast vessel", e);
        }
    }
}