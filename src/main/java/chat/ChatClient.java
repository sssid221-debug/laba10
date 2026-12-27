package chat;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.Socket;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

public class ChatClient {
    private final BlockingQueue<String> userLists = new LinkedBlockingQueue<>();
    private final BufferedReader console;
    private volatile boolean closing;

    private ChatClient(BufferedReader console) { this.console = console; }

    public static void main(String[] args) throws Exception {
        String host = args.length > 0 ? args[0] : "localhost";
        int port = args.length > 1 ? Integer.parseInt(args[1]) : 8080;
        Charset charset = Charset.forName(System.getProperty("stdin.encoding", Charset.defaultCharset().name()));
        new ChatClient(new BufferedReader(new InputStreamReader(System.in, charset))).run(host, port);
    }

    private void run(String host, int port) throws InterruptedException {
        try {
            String nick = prompt("Ваш никнейм: ");
            if (nick == null) return;
            try (Socket socket = new Socket(host, port);
                 BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
                 PrintWriter out = new PrintWriter(socket.getOutputStream(), true, StandardCharsets.UTF_8)) {
                out.println(nick);
                String answer = in.readLine();
                if (!"OK".equals(answer)) {
                    System.out.println(answer == null ? "Сервер закрыл соединение" : answer.replace("ERR\t", "Ошибка: "));
                    return;
                }
                Thread reader = new Thread(() -> receive(in));
                reader.setDaemon(true);
                reader.start();
                menu(nick, out);
                closing = true;
                out.println(Protocol.QUIT);
                socket.shutdownOutput();
                reader.join(2000);   // ждём, пока сервер закроет соединение
            }
        } catch (IOException e) {
            System.out.println("Ошибка соединения: " + e.getMessage());
        }
    }

    private void receive(BufferedReader in) {
        try {
            String line;
            while ((line = in.readLine()) != null) {
                String[] parts = line.split("\t", 2);
                if (parts[0].equals("USERS")) userLists.add(parts[1]);
                else if (parts[0].equals("MSG")) System.out.println(parts[1]);
                else System.out.println("Ошибка: " + parts[1]);
            }
        } catch (IOException e) {
            if (!closing) System.out.println("Ошибка чтения: " + e.getMessage());
        }
        if (!closing) {
            System.out.println("Соединение с сервером потеряно");
            System.exit(1);
        }
    }

    private void menu(String nick, PrintWriter out) throws IOException, InterruptedException {
        while (true) {
            String choice = prompt("\n1 - личное, 2 - всем, 0 - выход\n");
            if (choice == null || choice.equals("0")) return;
            if (choice.equals("1")) {
                String target = chooseUser(nick, out);
                if (target == null) continue;
                String text = prompt("Сообщение: ");
                if (text != null && !text.isBlank()) out.println(Protocol.PRIVATE + "\t" + target + "\t" + text);
            } else if (choice.equals("2")) {
                String text = prompt("Сообщение: ");
                if (text != null && !text.isBlank()) out.println(Protocol.ALL + "\t" + text);
            } else {
                System.out.println("Неизвестная команда");
            }
        }
    }

    private String chooseUser(String nick, PrintWriter out) throws IOException, InterruptedException {
        userLists.clear();
        out.println(Protocol.LIST);
        String list = userLists.poll(5, TimeUnit.SECONDS);
        if (list == null) {
            System.out.println("Сервер не прислал список");
            return null;
        }
        List<String> users = new ArrayList<>(List.of(list.split(",")));
        users.remove(nick);
        if (users.isEmpty()) {
            System.out.println("Других пользователей нет");
            return null;
        }
        for (int i = 0; i < users.size(); i++) System.out.println((i + 1) + ". " + users.get(i));
        String number = prompt("Номер получателя: ");
        try {
            return users.get(Integer.parseInt(number) - 1);
        } catch (NumberFormatException | IndexOutOfBoundsException e) {
            System.out.println("Неверный номер");
            return null;
        }
    }

    private String prompt(String text) throws IOException {
        System.out.print(text);
        String line = console.readLine();
        return line == null ? null : line.strip();
    }
}
