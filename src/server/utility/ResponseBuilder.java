package server.utility;

import com.google.gson.JsonObject;

/*
 * Costruisce le risposte JSON standardizzate per le operazioni
 */
public class ResponseBuilder {

    // UPDATE CREDENTIALS
    public static class UpdateCredentials {
        public static JsonObject success() {
            JsonObject response = new JsonObject();
            response.addProperty("response", 100);
            response.addProperty("errorMessage", "Password aggiornata con successo");
            return response;
        }

        public static JsonObject invalidPassword() {
            JsonObject response = new JsonObject();
            response.addProperty("response", 101);
            response.addProperty("errorMessage", "Password non valida");
            return response;
        }

        public static JsonObject usernameNotFound() {
            JsonObject response = new JsonObject();
            response.addProperty("response", 102);
            response.addProperty("errorMessage", "Username non trovato o password attuale errata");
            return response;
        }

        public static JsonObject passwordEqualToOld() {
            JsonObject response = new JsonObject();
            response.addProperty("response", 103);
            response.addProperty("errorMessage", "La nuova password deve essere diversa dalla vecchia");
            return response;
        }

        public static JsonObject userAlreadyLogged() {
            JsonObject response = new JsonObject();
            response.addProperty("response", 104);
            response.addProperty("errorMessage", "Impossibile aggiornare password: utente attualmente loggato");
            return response;
        }

        public static JsonObject otherError(String message) {
            JsonObject response = new JsonObject();
            response.addProperty("response", 105);
            response.addProperty("errorMessage", message);
            return response;
        }
    }

    // LOGIN
    public static class Login {
        public static JsonObject success() {
            JsonObject response = new JsonObject();
            response.addProperty("response", 100);
            response.addProperty("errorMessage", "Login effettuato con successo");
            return response;
        }

        public static JsonObject wrongCredentials() {
            JsonObject response = new JsonObject();
            response.addProperty("response", 101);
            response.addProperty("errorMessage", "Credenziali non valide");
            return response;
        }

        public static JsonObject userAlreadyLogged() {
            JsonObject response = new JsonObject();
            response.addProperty("response", 102);
            response.addProperty("errorMessage", "Utente già loggato");
            return response;
        }

        public static JsonObject otherError(String message) {
            JsonObject response = new JsonObject();
            response.addProperty("response", 103);
            response.addProperty("errorMessage", message);
            return response;
        }
    }

    // LOGOUT
    public static class Logout {
        public static JsonObject success() {
            JsonObject response = new JsonObject();
            response.addProperty("response", 100);
            response.addProperty("errorMessage", "Logout effettuato con successo");
            return response;
        }

        public static JsonObject userNotLogged() {
            JsonObject response = new JsonObject();
            response.addProperty("response", 101);
            response.addProperty("errorMessage", "Utente non loggato");
            return response;
        }
    }

    // TRADING ORDER
    public static class TradingOrder {
        public static JsonObject success(int orderId) {
            JsonObject response = new JsonObject();
            response.addProperty("orderId", orderId);
            return response;
        }

        public static JsonObject error() {
            JsonObject response = new JsonObject();
            response.addProperty("orderId", -1);
            return response;
        }
    }

    // CANCEL ORDER
    public static class CancelOrder {
        public static JsonObject success() {
            JsonObject response = new JsonObject();
            response.addProperty("response", 100);
            response.addProperty("errorMessage", "Ordine cancellato con successo");
            return response;
        }

        public static JsonObject orderError(String message) {
            JsonObject response = new JsonObject();
            response.addProperty("response", 101);
            response.addProperty("errorMessage", message);
            return response;
        }
    }
}