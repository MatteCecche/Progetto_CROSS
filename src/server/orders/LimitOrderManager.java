package server.orders;

import server.OrderManager.Order;
import server.orderbook.OrderBook;
import server.orderbook.MatchingEngine;

/*
 * Gestisce gli ordini Limit
 */
public class LimitOrderManager {

    // Colori
    public static final String ANSI_RED = "\u001B[31m";
    public static final String ANSI_GREEN = "\u001B[32m";
    public static final String ANSI_RESET = "\u001B[0m";

    // Inserisce limit order nel book ed esegue matching
    public static boolean insertLimitOrder(Order order, MatchingEngine.TradeExecutor tradeExecutor) {
        // Controlli
        try {
            if (!"limit".equals(order.getOrderType())) {
                System.err.println(ANSI_RED + "[LimitOrderManager] Errore: Ordine non è di tipo 'limit'" + ANSI_RESET);
                return false;
            }

            if (!isValidLimitOrder(order)) {
                System.err.println(ANSI_RED + "[LimitOrderManager] Errore: Parametri non validi"+ ANSI_RESET);
                return false;
            }

            System.out.println(ANSI_GREEN + "[LimitOrderManager] Inserimento Limit Order " + order.getOrderId()+ ANSI_RESET);

            // Aggiungo al book
            if ("bid".equals(order.getType())) {
                OrderBook.addToBidBook(order);
            } else {
                OrderBook.addToAskBook(order);
            }

            // Provo match
            MatchingEngine.performLimitOrderMatching(tradeExecutor);

            return true;

        } catch (Exception e) {
            System.err.println(ANSI_RED + "[LimitOrderManager] Errore: " + e.getMessage()+ ANSI_RESET);
            return false;
        }
    }

    // Valida parametri limit order
    private static boolean isValidLimitOrder(Order order) {
        if (!isValidOrderType(order.getType())) {
            return false;
        }
        if (order.getSize() <= 0) {
            return false;
        }
        if (order.getPrice() <= 0) {
            return false;
        }

        return true;
    }

    // Controlla tipo ordine (bid o ask)
    private static boolean isValidOrderType(String type) {
        return "bid".equals(type) || "ask".equals(type);
    }
}