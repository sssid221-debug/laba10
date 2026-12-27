package chat;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Обслуживает одного клиента в отдельном потоке. */
public class ClientHandler implements Runnable {
    private static final Logger log = LoggerFactory.getLogger(ClientHandler.class);
    private final Socket socket;
    private final ChatServer server;
    private PrintWriter out;
    private String nick;

    ClientHandler(Socket socket, ChatServer server) {
        this.socket = socket;
        this.server = server;
    }

    synchronized void send(String line) { out.println(line); }

    @Override
    public void run() {
        try (socket;
             BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
             PrintWriter writer = new PrintWriter(socket.getOutputStream(), true, StandardCharsets.UTF_8)) {
            out = writer;
            if (!login(in.readLine())) return;
            String line;
            while ((line = in.readLine()) != null && !line.equals(Protocol.QUIT)) {
                handle(line);
            }
        } catch (IOException e) {
            log.warn("Соединение с {} прервано: {}", nick, e.getMessage());
        } finally {
            if (nick != null) {
                server.remove(nick, this);
                log.info("Пользователь отключился: {}", nick);
            }
        }
    }

    private boolean login(String name) {
        if (name == null || !name.matches("[\\p{L}\\p{N}_-]{1,20}") || name.equalsIgnoreCase("ALL")) {
            log.warn("Недопустимый никнейм: {}", name);
            send("ERR\tНикнейм: 1-20 букв, цифр, _ или -, кроме ALL");
            return false;
        }
        synchronized (this) {   // "OK" должен уйти раньше любых сообщений
            if (!server.register(name, this)) {
                log.warn("Никнейм занят: {}", name);
                send("ERR\tНикнейм уже занят");
                return false;
            }
            nick = name;
            send("OK");
        }
        log.info("Пользователь подключился: {}", nick);
        return true;
    }

    private void handle(String line) {
        String[] parts = line.split("\t", 3);
        if (line.equals(Protocol.LIST)) {
            send("USERS\t" + String.join(",", server.users()));
        } else if (parts.length >= 2 && parts[0].equals(Protocol.ALL)) {
            String text = line.substring(Protocol.ALL.length() + 1);
            log.info("Сообщение {} -> ALL: {}", nick, text);
            server.broadcast("MSG\t[" + nick + " -> ALL]: " + text);
        } else if (parts.length == 3 && parts[0].equals(Protocol.PRIVATE)) {
            log.info("Сообщение {} -> {}: {}", nick, parts[1], parts[2]);
            ClientHandler target = server.find(parts[1]);
            if (target == null) {
                log.warn("Получатель {} не найден (отправитель {})", parts[1], nick);
                send("ERR\tПользователь " + parts[1] + " не в сети");
            } else {
                target.send("MSG\t[" + nick + " -> " + parts[1] + "]: " + parts[2]);
                send("MSG\tОтправлено пользователю " + parts[1]);
            }
        } else {
            log.warn("Некорректный запрос от {}: {}", nick, line);
            send("ERR\tНекорректный запрос");
        }
    }
}
