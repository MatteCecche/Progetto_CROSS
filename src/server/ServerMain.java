package server;

import java.io.File;
import java.io.FileReader;
import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.rmi.registry.LocateRegistry;
import java.rmi.registry.Registry;
import java.util.Properties;
import java.util.Scanner;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/*
 * Server principale del sistema CROSS
 */
public class ServerMain {

    // Flag per terminazione del server
    private static volatile boolean running = true;

    // Socket principale per connessioni TCP dei client
    private static ServerSocket serverSocket;

    // Thread pool per gestire i client
    private static ExecutorService pool;

    // Associazione socket dell'utente al suo username
    private static final ConcurrentHashMap<Socket, String> socketUserMap = new ConcurrentHashMap<>();

    // Thread separato per ascoltare comandi da terminale
    private static Thread terminalListener;

    // Colori terminale
    public static final String ANSI_RED = "\u001B[31m";
    public static final String ANSI_GREEN = "\u001B[32m";
    public static final String ANSI_RESET = "\u001B[0m";
    public static final String ANSI_CYAN = "\u001B[36m";


    public static void main(String[] args) {
        System.out.println();
        System.out.println(ANSI_CYAN + "==================== Avvio Server CROSS =====================" + ANSI_RESET);

        // Carica configurazione
        Properties config;
        try {
            config = loadConfiguration();
        } catch (IOException e) {
            System.err.println(ANSI_RED + "[Server] Impossibile caricare configurazione: " + e.getMessage() + ANSI_RESET);
            System.exit(1);
            return;
        }

        // Parsing parametri
        int tcpPort;
        int rmiPort;
        int socketTimeout;
        String multicastAddress;
        int multicastPort;

        try {
            tcpPort = parseRequiredIntProperty(config, "TCP.port");
            rmiPort = parseRequiredIntProperty(config, "RMI.port");
            socketTimeout = parseRequiredIntProperty(config, "socket.timeout");
            multicastAddress = parseRequiredStringProperty(config);
            multicastPort = parseRequiredIntProperty(config, "multicast.port");
        } catch (IllegalArgumentException e) {
            System.err.println(ANSI_RED + "[Server] Errore parsing configurazione: " + e.getMessage() + ANSI_RESET);
            System.exit(1);
            return;
        }

        try {
            // Avvia connessione RMI
            startRMIServer(rmiPort);
            OrderManager.initialize();

            // Avvio servizi notifiche
            PriceNotificationService.initialize(multicastAddress, multicastPort);
            UDPNotificationService.initialize();

        } catch (Exception e) {
            System.err.println(ANSI_RED + "[Server] Errore avvio servizi: " + e.getMessage() + ANSI_RESET);
            e.printStackTrace();
            System.exit(1);
        }

        // Avvia connessione TCP
        try {
            startTCPServer(tcpPort, socketTimeout);
        } catch (Exception e) {
            System.err.println(ANSI_RED + "[Server] Errore avvio TCP: " + e.getMessage() + ANSI_RESET);
            System.exit(1);
        } finally {
            shutdownServer();
        }
    }

    // Carica configurazioni
    private static Properties loadConfiguration() throws IOException {
        Properties prop = new Properties();
        File configFile = new File("src/server/server.properties");

        if (!configFile.exists()) {
            throw new IOException(ANSI_RED + "File configurazione non trovato: " + configFile.getPath() + ANSI_RESET);
        }

        try (FileReader reader = new FileReader(configFile)) {
            prop.load(reader);
        }

        return prop;
    }

    // Avvia connessione RMI
    private static void startRMIServer(int rmiPort) throws Exception {
        RegistrazioneRMIImpl rmiImpl = new RegistrazioneRMIImpl();
        LocateRegistry.createRegistry(rmiPort);
        Registry registry = LocateRegistry.getRegistry(rmiPort);
        registry.rebind("server-rmi", rmiImpl);
    }

    // Avvia TCP
    private static void startTCPServer(int tcpPort, int socketTimeout) throws IOException {
        pool = Executors.newCachedThreadPool();
        serverSocket = new ServerSocket(tcpPort);
        serverSocket.setSoTimeout(1000);

        // Thread per ascoltare comandi terminale
        terminalListener = new Thread(() -> listenForTerminalCommands());
        terminalListener.start();

        while (running) {
            try {
                Socket clientSocket = serverSocket.accept();
                clientSocket.setSoTimeout(socketTimeout);

                System.out.println(ANSI_GREEN + "[Server] Nuova connessione: " + clientSocket.getRemoteSocketAddress() + ANSI_RESET);

                ClientHandler handler = new ClientHandler(clientSocket, socketUserMap);
                pool.submit(handler);
            } catch (SocketTimeoutException e) {
                    // Ignora
            } catch (IOException e) {
                if (running) {
                    System.err.println(ANSI_RED + "[Server] Errore connessione client: " + e.getMessage() + ANSI_RESET);
                }
            }
        }
    }

    // Legge il comando 'esci' dal terminale
    private static void listenForTerminalCommands() {
        Scanner scanner = new Scanner(System.in);
        System.out.println(ANSI_CYAN + "=============== Digitare 'esci' per terminare ===============" + ANSI_RESET);

        while (running) {
            try {
                String command = scanner.nextLine().trim().toLowerCase();

                if ("esci".equals(command)) {
                    running = false;

                    if (serverSocket != null && !serverSocket.isClosed()) {
                        serverSocket.close();
                    }
                    break;

                } else if (!command.isEmpty()) {
                    System.out.println(ANSI_RED + "[Server] Comando non riconosciuto" + ANSI_RESET);
                }
            } catch (Exception e) {
                if (running) {
                    System.err.println(ANSI_RED + "[Server] Errore lettura comando: " + e.getMessage() + ANSI_RESET);
                }
            }
        }

        scanner.close();
    }

    // Chiusura server
    private static void shutdownServer() {
        try {
            running = false;

            // Attesa thread terminale
            if (terminalListener != null && terminalListener.isAlive()) {
                terminalListener.join(2000);
            }

            // Chiusura thread pool
            if (pool != null) {
                pool.shutdown();
                if (!pool.awaitTermination(5, TimeUnit.SECONDS)) {
                    pool.shutdownNow();
                }
            }

            if (serverSocket != null && !serverSocket.isClosed()) {
                serverSocket.close();
            }

            // Chiusura servizi notifiche
            PriceNotificationService.shutdown();
            UDPNotificationService.shutdown();
            socketUserMap.clear();

            System.out.println(ANSI_CYAN + "=================== Chiusura Server CROSS ===================" + ANSI_RESET);
            System.out.println();
            System.exit(0);

        } catch (Exception e) {
            System.err.println(ANSI_RED + "[Server] Errore shutdown: " + e.getMessage() + ANSI_RESET);
            System.exit(1);
        }
    }

    // Parsing intero
    private static int parseRequiredIntProperty(Properties props, String key) {
        String value = props.getProperty(key);

        if (value == null || value.trim().isEmpty()) {
            throw new IllegalArgumentException(ANSI_RED + "Parametro mancante: " + key + ANSI_RESET);
        }

        try {
            return Integer.parseInt(value.trim());
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(ANSI_RED + "Valore non valido per " + key + ": " + value + ANSI_RESET);
        }
    }

    // Parsing stringa
    private static String parseRequiredStringProperty(Properties props) {
        String value = props.getProperty("multicast.address");

        if (value == null || value.trim().isEmpty()) {
            throw new IllegalArgumentException(ANSI_RED + "Parametro mancante: " + "multicast.address" + ANSI_RESET);
        }

        return value.trim();
    }
}