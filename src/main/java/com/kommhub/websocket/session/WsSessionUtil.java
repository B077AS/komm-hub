package com.kommhub.websocket.session;

import com.kommhub.websocket.security.AppHandshakeInterceptor;
import com.kommhub.security.CustomUserDetails;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.web.socket.WebSocketSession;

import java.util.UUID;

public class WsSessionUtil {

    public static UUID getUserId(WebSocketSession session) {
        if (session.getPrincipal() instanceof UsernamePasswordAuthenticationToken auth
                && auth.getPrincipal() instanceof CustomUserDetails userDetails) {
            return userDetails.getUser().getUserId();
        }
        return null;
    }

    /**
     * Whether the client gets a picture by asking for the attachment. Older ones only show pictures that are inside
     * the message, which holds up everything else on the connection while it is transferred.
     */
    public static boolean fetchesImages(WebSocketSession session) {
        return Boolean.TRUE.equals(session.getAttributes().get(AppHandshakeInterceptor.ATTR_FETCHES_IMAGES));
    }
}
