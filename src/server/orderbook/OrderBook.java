package server.orderbook;

import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import server.OrderManager.Order;

/*
 * Gestisce le strutture dati dell'Order Book
 */
public class OrderBook {

    // Ordini BID (acquisto) organizzati per prezzo
    private static final Map<Integer, LinkedList<Order>> bidOrders = new ConcurrentHashMap<>();

    // Ordini ASK (vendita) organizzati per prezzo
    private static final Map<Integer, LinkedList<Order>> askOrders = new ConcurrentHashMap<>();

    // Colori
    public static final String ANSI_GREEN = "\u001B[32m";
    public static final String ANSI_RESET = "\u001B[0m";

    // Aggiunge ordine bid
    public static void addToBidBook(Order order) {
        bidOrders.computeIfAbsent(order.getPrice(), k -> new LinkedList<>()).addLast(order);
        System.out.println(ANSI_GREEN + "[OrderBook] Aggiunto BID: " + order.getOrderId() + ANSI_RESET);
    }

    // Aggiunge ordine ask
    public static void addToAskBook(Order order) {
        askOrders.computeIfAbsent(order.getPrice(), k -> new LinkedList<>()).addLast(order);
        System.out.println(ANSI_GREEN + "[OrderBook] Aggiunto ASK: " + order.getOrderId() + ANSI_RESET);
    }

    // Metodo per rimuovere ordine
    public static boolean removeOrder(Order order) {
        Map<Integer, LinkedList<Order>> book = "bid".equals(order.getType()) ? bidOrders : askOrders;
        LinkedList<Order> ordersAtPrice = book.get(order.getPrice());

        if (ordersAtPrice != null) {
            boolean removed = ordersAtPrice.remove(order);

            if (ordersAtPrice.isEmpty()) {
                book.remove(order.getPrice());
            }

            if (removed) {
                System.out.println(ANSI_GREEN + "[OrderBook] Rimosso ordine " + order.getOrderId() + ANSI_RESET);
            }

            return removed;
        }

        return false;
    }

    // Ritorna bid più alto
    public static Integer getBestBidPrice() {

        return bidOrders.keySet().stream().max(Integer::compareTo).orElse(null);
    }

    // Ritorna ask più piccolo
    public static Integer getBestAskPrice() {

        return askOrders.keySet().stream().min(Integer::compareTo).orElse(null);
    }

    // Ritorna lista ordini bid al prezzo specificato
    public static LinkedList<Order> getBidOrdersAtPrice(int price) {

        return bidOrders.get(price);
    }

    // Ritorna lista ordini ask al prezzo specificato
    public static LinkedList<Order> getAskOrdersAtPrice(int price) {

        return askOrders.get(price);
    }

    // Verifica se c'è liquidità sufficiente per eseguire ordine
    public static boolean hasLiquidity(String orderType, int requiredSize) {
        Map<Integer, LinkedList<Order>> bookToCheck = "bid".equals(orderType) ? askOrders : bidOrders;

        int availableLiquidity = bookToCheck.values().stream().flatMap(List::stream).mapToInt(Order::getRemainingSize).sum();

        return availableLiquidity >= requiredSize;
    }

    public static Map<Integer, LinkedList<Order>> getBidOrdersMap() {

        return bidOrders;
    }

    public static Map<Integer, LinkedList<Order>> getAskOrdersMap() {

        return askOrders;
    }
}