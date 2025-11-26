package server.orders;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import server.OrderManager.Order;
import server.utility.PriceCalculator;
import server.orderbook.MatchingEngine;

/*
 * Gestisce gli Stop Orders
 */
public class StopOrderManager {

    private static final Map<Integer, Order> stopOrders = new ConcurrentHashMap<>();

    // Colori
    public static final String ANSI_RED = "\u001B[31m";
    public static final String ANSI_GREEN = "\u001B[32m";
    public static final String ANSI_RESET = "\u001B[0m";

    // Aggiunge stopOrder alla mappa
    public static void addStopOrder(Order stopOrder) {
        if (!"stop".equals(stopOrder.getOrderType())) {
            throw new IllegalArgumentException(ANSI_RED + "[StopOrderManager] Solo ordini di tipo 'stop' possono essere aggiunti" + ANSI_RESET);
        }

        stopOrders.put(stopOrder.getOrderId(), stopOrder);
        System.out.println(ANSI_GREEN + "[StopOrderManager] Aggiunto StopOrder " + stopOrder.getOrderId() + ANSI_RESET);
    }

    // Rimuove stopOrder
    public static boolean removeStopOrder(int orderId) {
        Order removed = stopOrders.remove(orderId);

        if (removed != null) {
            System.out.println(ANSI_GREEN + "[StopOrderManager] Rimosso StopOrder " + orderId + ANSI_RESET);
            return true;
        }

        return false;
    }

    // Valida stop price rispetto a prezzo corrente
    public static boolean isValidStopPrice(String orderType, int stopPrice, int currentMarketPrice) {
        return PriceCalculator.isValidStopPrice(orderType, stopPrice, currentMarketPrice);
    }

    // Controlla e attiva stop orders quando prezzo cambia
    public static synchronized void checkAndActivateStopOrders(int newPrice, MatchingEngine.TradeExecutor tradeExecutor) {
        List<Order> activatedOrders = new ArrayList<>();

        for (Order order : stopOrders.values()) {
            if (shouldActivateStopOrder(order, newPrice)) {
                activatedOrders.add(order);
            }
        }

        if (activatedOrders.isEmpty()) {
            return;
        }

        // Attiva gli ordini come Market Orders
        for (Order order : activatedOrders) {
            activateStopOrder(order, tradeExecutor);
        }
    }

    // Verifica se stopOrder deve essere attivato
    private static boolean shouldActivateStopOrder(Order stopOrder, int currentPrice) {
        String orderType = stopOrder.getType();
        int stopPrice = stopOrder.getStopPrice();

        if ("bid".equals(orderType)) {
            return currentPrice >= stopPrice;
        } else if ("ask".equals(orderType)) {
            return currentPrice <= stopPrice;
        }

        return false;
    }

    // Converte stopOrder in market order ed esegue
    private static void activateStopOrder(Order stopOrder, MatchingEngine.TradeExecutor tradeExecutor) {
        stopOrders.remove(stopOrder.getOrderId());

        System.out.println(ANSI_GREEN + "[StopOrderManager] STOP TRIGGER: Order " + stopOrder.getOrderId() + " attivato come Market Order" + ANSI_RESET);

        if (tradeExecutor != null) {
            MarketOrderManager.insertMarketOrder(stopOrder, tradeExecutor);
        } else {
            System.err.println(ANSI_RED + "[StopOrderManager] ERRORE: TradeExecutor null per order " + stopOrder.getOrderId() + ANSI_RESET);
        }
    }
}