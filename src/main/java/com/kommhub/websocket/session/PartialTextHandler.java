package com.kommhub.websocket.session;

import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.WebSocketMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.WebSocketHandlerDecorator;

/**
 * Receives text messages in container-buffer sized pieces and hands the wrapped handler whole messages.
 * <p>
 * The container allocates its text buffer in full for every connection, so it is kept small (see
 * {@code WebSocketConfig}) and a large message only takes memory while it is actually arriving.
 */
public class PartialTextHandler extends WebSocketHandlerDecorator {

    private static final String ATTRIBUTE = PartialTextHandler.class.getName() + ".parts";

    private final int maxMessageChars;

    public PartialTextHandler(WebSocketHandler delegate, int maxMessageChars) {
        super(delegate);
        this.maxMessageChars = maxMessageChars;
    }

    @Override
    public boolean supportsPartialMessages() {
        return true;
    }

    @Override
    public void handleMessage(WebSocketSession session, WebSocketMessage<?> message) throws Exception {
        if (!(message instanceof TextMessage text)) {
            super.handleMessage(session, message);
            return;
        }

        // What is left of a refused message still arrives after the close: it must not be taken for a new one.
        if (!session.isOpen()) return;

        // The pieces of one connection arrive one after another, so the builder needs no locking.
        StringBuilder parts = (StringBuilder) session.getAttributes().get(ATTRIBUTE);
        int length = (parts == null ? 0 : parts.length()) + text.getPayload().length();
        if (length > maxMessageChars) {
            session.getAttributes().remove(ATTRIBUTE);
            session.close(CloseStatus.TOO_BIG_TO_PROCESS);
            return;
        }

        if (parts == null) {
            if (text.isLast()) {
                super.handleMessage(session, text);
                return;
            }
            parts = new StringBuilder();
            session.getAttributes().put(ATTRIBUTE, parts);
        }
        parts.append(text.getPayload());

        if (text.isLast()) {
            session.getAttributes().remove(ATTRIBUTE);
            super.handleMessage(session, new TextMessage(parts));
        }
    }
}
