package chat;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class ChatServer {
    private static final Logger log = LoggerFactory.getLogger(ChatServer.class);
    private final Map<String, ClientHandler> clients = new ConcurrentHashMap<>();

    public static void main(String[] args) {
        int port = args.length > 0 ? Integer.parseInt(args[0]) : 8080;
        new ChatServer().run(port);
    }

    private void run(int port) {
        try (ServerSocket server = new ServerSocket(port)) {
            log.info("Сервер запущен на порту {}", port);
            while (true) {
                Socket socket = server.accept();
                new Thread(new ClientHandler(socket, this)).start();
            }
        } catch (IOException e) {
            log.error("Ошибка сервера", e);
        }
    }

    boolean register(String nick, ClientHandler handler) {
        return clients.putIfAbsent(nick, handler) == null;
    }

    void remove(String nick, ClientHandler handler) { clients.remove(nick, handler); }

    ClientHandler find(String nick) { return clients.get(nick); }

    List<String> users() { return clients.keySet().stream().sorted().toList(); }

    void broadcast(String line) { clients.values().forEach(c -> c.send(line)); }
}
