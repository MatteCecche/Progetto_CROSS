package server;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.Socket;
import java.util.concurrent.ConcurrentHashMap;
import java.net.InetAddress;
import java.net.InetSocketAddress;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonSyntaxException;

import server.utility.UserManager;
import server.utility.ResponseBuilder;

/*
 * Gestisce la comunicazione con un singolo client TCP
 */
public class ClientHandler implements Runnable {

    // Socket TCP per la comunicazione con il client
    private final Socket clientSocket;

    // Stream di input/output per ricevere/inviare messaggi JSON dal client
    private BufferedReader in;
    private PrintWriter out;

    // Mappa condivisa socket -> username
    private final ConcurrentHashMap<Socket, String> socketUserMap;

    // Colori terminale
    public static final String ANSI_RED = "\u001B[31m";
    public static final String ANSI_GREEN = "\u001B[32m";
    public static final String ANSI_RESET = "\u001B[0m";

    public ClientHandler(Socket clientSocket, ConcurrentHashMap<Socket, String> socketUserMap) {
        this.clientSocket = clientSocket;
        this.socketUserMap = socketUserMap;
    }

    public void run() {
        // Inizializzazione stream I/O
        try {
            in = new BufferedReader(new InputStreamReader(clientSocket.getInputStream()));
            out = new PrintWriter(clientSocket.getOutputStream(), true);

            // Loop principale
            handleClientMessages();

        } catch (IOException e) {
            System.err.println(ANSI_RED + "[ClientHandler] Errore comunicazione: " + e.getMessage() + ANSI_RESET);
        } finally {
            cleanup();
        }
    }

    // Processa i messaggi JSON
    private void handleClientMessages() throws IOException {
        String messageJson;

        while ((messageJson = in.readLine()) != null) {
            try {
                JsonObject request = JsonParser.parseString(messageJson).getAsJsonObject();

                if (!request.has("operation")) {
                    sendError(ANSI_RED + "Manca campo operation" + ANSI_RESET);
                    continue;
                }

                String operation = request.get("operation").getAsString();
                JsonObject response = processOperation(operation, request);

                out.println(response);

            } catch (JsonSyntaxException e) {
                sendError(ANSI_RED + "JSON non valido" + ANSI_RESET);
            } catch (Exception e) {
                System.err.println(ANSI_RED + "[ClientHandler] Errore: " + e.getMessage() + ANSI_RESET);
                sendError(ANSI_RED + "Errore interno" + ANSI_RESET);
            }
        }
    }

    // Operazione gestite
    private JsonObject processOperation(String operation, JsonObject request) {
        switch (operation) {
            case "login":
                return handleLogin(request);
            case "logout":
                return handleLogout(request);
            case "updateCredentials":
                return handleUpdateCredentials(request);
            case "insertLimitOrder":
                return handleInsertLimitOrder(request);
            case "insertMarketOrder":
                return handleInsertMarketOrder(request);
            case "insertStopOrder":
                return handleInsertStopOrder(request);
            case "cancelOrder":
                return handleCancelOrder(request);
            case "getPriceHistory":
                return handleGetPriceHistory(request);
            case "registerPriceAlert":
                return handleRegisterPriceAlert(request);
            default:
                return createError(103,ANSI_RED + "Operazione non supportata" + ANSI_RESET);
        }
    }

    // Operazione login
    private JsonObject handleLogin(JsonObject request) {
        try {
            if (!request.has("values")) {
                return createError(103,ANSI_RED + "Manca campo values" + ANSI_RESET);
            }

            JsonObject values = request.getAsJsonObject("values");
            String username = getString(values, "username");
            String password = getString(values, "password");

            if (!UserManager.validateLoginParams(username, password)) {
                return createError(103,ANSI_RED + "Parametri non validi" + ANSI_RESET);
            }

            if (socketUserMap.containsValue(username)) {
                return ResponseBuilder.Login.userAlreadyLogged();
            }

            if (!UserManager.validateCredentials(username, password)) {
                return ResponseBuilder.Login.wrongCredentials();
            }

            // Registra alla mappa condivisa
            socketUserMap.put(clientSocket, username);

            if (values.has("udpPort")) {
                try {
                    int udpPort = values.get("udpPort").getAsInt();
                    InetAddress clientIP = clientSocket.getInetAddress();
                    UDPNotificationService.registerClient(username, new InetSocketAddress(clientIP, udpPort));
                } catch (Exception e) {
                    System.err.println(ANSI_RED + "[ClientHandler] Errore registrazione UDP: " + e.getMessage() + ANSI_RESET);
                }
            }

            System.out.println(ANSI_GREEN + "[ClientHandler] Login: " + username + ANSI_RESET);
            return ResponseBuilder.Login.success();

        } catch (Exception e) {
            System.err.println(ANSI_RED + "[ClientHandler] Errore login: " + e.getMessage() + ANSI_RESET);
            return createError(103,ANSI_RED + "Errore interno" + ANSI_RESET);
        }
    }

    // Operazione logout
    private JsonObject handleLogout(JsonObject request) {
        try {
            String username = socketUserMap.get(clientSocket);

            if (username == null) {
                return createError(101,ANSI_RED + "Nessun utente loggato" + ANSI_RESET);
            }

            // Rimuove dalla mappa
            socketUserMap.remove(clientSocket);
            PriceNotificationService.unregisterUser(username);
            UDPNotificationService.unregisterClient(username);

            System.out.println(ANSI_GREEN + "[ClientHandler] Logout: " + username + ANSI_RESET);
            return ResponseBuilder.Logout.success();

        } catch (Exception e) {
            System.err.println(ANSI_RED + "[ClientHandler] Errore logout: " + e.getMessage() + ANSI_RESET);
            return createError(101,ANSI_RED + "Errore interno" + ANSI_RESET);
        }
    }

    // Operazione updateCredentials
    private JsonObject handleUpdateCredentials(JsonObject request) {
        try {
            if (!request.has("values")) {
                return ResponseBuilder.UpdateCredentials.otherError(ANSI_RED +"Manca campo values" + ANSI_RESET);
            }

            JsonObject values = request.getAsJsonObject("values");
            String username = getString(values, "username");
            String oldPassword = getString(values, "old_password");
            String newPassword = getString(values, "new_password");

            if (username.isEmpty() || oldPassword.isEmpty() || newPassword.isEmpty()) {
                return ResponseBuilder.UpdateCredentials.otherError(ANSI_RED + "Parametri non validi" + ANSI_RESET);
            }

            // Fa tutto su UserManager
            int result = UserManager.updatePassword(username, oldPassword, newPassword, socketUserMap);

            switch (result) {
                case 100:
                    return ResponseBuilder.UpdateCredentials.success();
                case 101:
                    return ResponseBuilder.UpdateCredentials.invalidPassword();
                case 102:
                    return ResponseBuilder.UpdateCredentials.usernameNotFound();
                case 103:
                    return ResponseBuilder.UpdateCredentials.passwordEqualToOld();
                case 104:
                    return ResponseBuilder.UpdateCredentials.userAlreadyLogged();
                default:
                    return ResponseBuilder.UpdateCredentials.otherError(ANSI_RED + "Errore aggiornamento" + ANSI_RESET);
            }

        } catch (Exception e) {
            System.err.println(ANSI_RED + "[ClientHandler] Errore updateCredentials: " + e.getMessage() + ANSI_RESET);
            return ResponseBuilder.UpdateCredentials.otherError(ANSI_RED + "Errore interno" + ANSI_RESET);
        }
    }

    // Operazione insertLimitOrder
    private JsonObject handleInsertLimitOrder(JsonObject request) {
        try {
            String username = socketUserMap.get(clientSocket);
            if (username == null) {
                return ResponseBuilder.Logout.userNotLogged();
            }

            if (!request.has("values")) {
                return ResponseBuilder.TradingOrder.error();
            }

            JsonObject values = request.getAsJsonObject("values");
            String type = getString(values, "type");
            int size = getInt(values, "size");
            int price = getInt(values, "price");

            // Fa tutto su OrderManager
            int orderId = OrderManager.insertLimitOrder(username, type, size, price);

            if (orderId == -1) {
                return ResponseBuilder.TradingOrder.error();
            }

            return ResponseBuilder.TradingOrder.success(orderId);

        } catch (Exception e) {
            System.err.println(ANSI_RED + "[ClientHandler] Errore insertLimitOrder: " + e.getMessage() + ANSI_RESET);
            return ResponseBuilder.TradingOrder.error();
        }
    }

    // Operazione insertMarketOrder
    private JsonObject handleInsertMarketOrder(JsonObject request) {
        try {
            String username = socketUserMap.get(clientSocket);
            if (username == null) {
                return ResponseBuilder.TradingOrder.error();
            }

            if (!request.has("values")) {
                return ResponseBuilder.TradingOrder.error();
            }

            JsonObject values = request.getAsJsonObject("values");
            String type = getString(values, "type");
            int size = getInt(values, "size");

            // Fa tutto su OrderManager
            int orderId = OrderManager.insertMarketOrder(username, type, size);

            if (orderId == -1) {
                return ResponseBuilder.TradingOrder.error();
            }

            JsonObject response = new JsonObject();
            response.addProperty("orderId", orderId);
            return response;

        } catch (Exception e) {
            System.err.println(ANSI_RED + "[ClientHandler] Errore insertMarketOrder: " + e.getMessage() + ANSI_RESET);
            return ResponseBuilder.TradingOrder.error();
        }
    }

    // Operazione insertStopOrder
    private JsonObject handleInsertStopOrder(JsonObject request) {
        try {
            String username = socketUserMap.get(clientSocket);
            if (username == null) {
                return ResponseBuilder.TradingOrder.error();
            }

            if (!request.has("values")) {
                return ResponseBuilder.TradingOrder.error();
            }

            JsonObject values = request.getAsJsonObject("values");
            String type = getString(values, "type");
            int size = getInt(values, "size");
            int stopPrice = getInt(values, "price");

            // Fa tutto su OrderManager
            int orderId = OrderManager.insertStopOrder(username, type, size, stopPrice);

            if (orderId == -1) {
                return ResponseBuilder.TradingOrder.error();
            }

            JsonObject response = new JsonObject();
            response.addProperty("orderId", orderId);
            return response;

        } catch (Exception e) {
            System.err.println(ANSI_RED + "[ClientHandler] Errore insertStopOrder: " + e.getMessage() + ANSI_RESET);
            return ResponseBuilder.TradingOrder.error();
        }
    }

    // Operazione cancelOrder
    private JsonObject handleCancelOrder(JsonObject request) {
        try {
            String username = socketUserMap.get(clientSocket);
            if (username == null) {
                return createError(101,ANSI_RED + "Utente non loggato" + ANSI_RESET);
            }

            if (!request.has("values")) {
                return createError(101,ANSI_RED + "Manca campo values" + ANSI_RESET);
            }

            JsonObject values = request.getAsJsonObject("values");
            int orderId = getInt(values, "orderId");

            // Fa tutto su OrderManager
            int result = OrderManager.cancelOrder(username, orderId);

            if (result == 100) {
                return ResponseBuilder.CancelOrder.success();
            } else {
                return ResponseBuilder.CancelOrder.orderError(ANSI_RED + "Impossibile cancellare ordine" + ANSI_RESET);
            }

        } catch (Exception e) {
            System.err.println(ANSI_RED + "[ClientHandler] Errore cancelOrder: " + e.getMessage() + ANSI_RESET);
            return createError(101,ANSI_RED + "Errore interno" + ANSI_RESET);
        }
    }

    // Operazione getPriceHistory
    private JsonObject handleGetPriceHistory(JsonObject request) {
        try {
            String username = socketUserMap.get(clientSocket);
            if (username == null) {
                return createError(101,ANSI_RED + "Utente non loggato" + ANSI_RESET);
            }

            if (!request.has("values")) {
                return createError(103,ANSI_RED + "Manca campo values" + ANSI_RESET);
            }

            JsonObject values = request.getAsJsonObject("values");
            if (!values.has("month")) {
                return createError(103,ANSI_RED + "Manca parametro month" + ANSI_RESET);
            }

            String month = getString(values, "month");
            if (month.isEmpty()) {
                return createError(103,ANSI_RED + "Parametro month vuoto" + ANSI_RESET);
            }

            // Fa tutto su OrderManager
            JsonObject historyData = OrderManager.getPriceHistory(month);

            if (historyData.has("error")) {
                return createError(103, historyData.get("error").getAsString());
            }

            return historyData;

        } catch (Exception e) {
            System.err.println(ANSI_RED + "[ClientHandler] Errore getPriceHistory: " + e.getMessage() + ANSI_RESET);
            return createError(103,ANSI_RED +  "Errore interno" + ANSI_RESET);
        }
    }

    // Operazione registerPriceAlert
    private JsonObject handleRegisterPriceAlert(JsonObject request) {
        try {
            String username = socketUserMap.get(clientSocket);
            if (username == null) {
                return createError(101,ANSI_RED +  "Utente non loggato" + ANSI_RESET);
            }

            if (!request.has("values")) {
                return createError(103,ANSI_RED +  "Manca campo values" + ANSI_RESET);
            }

            JsonObject values = request.getAsJsonObject("values");
            if (!values.has("thresholdPrice")) {
                return createError(103,ANSI_RED +  "Manca thresholdPrice" + ANSI_RESET);
            }

            int thresholdPrice;
            try {
                thresholdPrice = values.get("thresholdPrice").getAsInt();
            } catch (Exception e) {
                return createError(103,ANSI_RED +  "thresholdPrice non valido" + ANSI_RESET);
            }

            if (thresholdPrice <= 0) {
                return createError(103,ANSI_RED +  "thresholdPrice deve essere > 0" + ANSI_RESET);
            }

            int currentPrice = OrderManager.getCurrentMarketPrice();
            if (thresholdPrice <= currentPrice) {
                return createError(103,ANSI_RED + "thresholdPrice deve essere maggiore del prezzo corrente" + ANSI_RESET);
            }

            // Registrazione per notifica
            PriceNotificationService.registerUserForPriceNotifications(username, thresholdPrice);

            JsonObject response = new JsonObject();
            response.addProperty("response", 100);
            response.addProperty("message", "Registrazione completata");
            response.add("multicastInfo", PriceNotificationService.getMulticastInfo());

            return response;

        } catch (Exception e) {
            System.err.println(ANSI_RED + "[ClientHandler] Errore registerPriceAlert: " + e.getMessage() + ANSI_RESET);
            return createError(103,ANSI_RED + "Errore interno" + ANSI_RESET);
        }
    }

    // Preleva stringa
    private String getString(JsonObject json, String key) {
        try {
            return json.has(key) ? json.get(key).getAsString() : "";
        } catch (Exception e) {
            return "";
        }
    }

    // Preleva intero
    private int getInt(JsonObject json, String key) {
        try {
            return json.has(key) ? json.get(key).getAsInt() : 0;
        } catch (Exception e) {
            return 0;
        }
    }

    // Crea messaggio errore
    private JsonObject createError(int code, String message) {
        JsonObject response = new JsonObject();
        response.addProperty("response", code);
        response.addProperty("errorMessage", message);
        return response;
    }

    private void sendError(String message) {

        out.println(createError(103, message));
    }

    // Pulizia nell'uscita
    private void cleanup() {
        try {
            String username = socketUserMap.get(clientSocket);

            if (username != null) {
                PriceNotificationService.unregisterUser(username);
                UDPNotificationService.unregisterClient(username);
                socketUserMap.remove(clientSocket);
                System.out.println(ANSI_GREEN + "[ClientHandler] Disconnesso: " + username + ANSI_RESET);
            } else {
                System.out.println(ANSI_GREEN + "[ClientHandler] Disconnesso: anonimo" + ANSI_RESET);
            }

            if (in != null) in.close();
            if (out != null) out.close();
            if (clientSocket != null && !clientSocket.isClosed()) {
                clientSocket.close();
            }

        } catch (IOException e) {
            System.err.println(ANSI_RED + "[ClientHandler] Errore cleanup: " + e.getMessage() + ANSI_RESET);
        }
    }
}