package chat;

/** Команды клиента: одна строка UTF-8, поля разделены табуляцией. */
final class Protocol {
    static final String LIST = "LIST";
    static final String ALL = "ALL";
    static final String PRIVATE = "PM";
    static final String QUIT = "QUIT";

    private Protocol() {}
}
