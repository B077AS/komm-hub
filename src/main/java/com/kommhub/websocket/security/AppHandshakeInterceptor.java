package com.kommhub.websocket.security;

import com.kommhub.service.auth.AppSessions;
import com.kommhub.security.CustomUserDetails;
import com.kommhub.security.CustomUserDetailsService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.server.HandshakeInterceptor;

import java.util.Map;

@Slf4j
@Component
@RequiredArgsConstructor
public class AppHandshakeInterceptor implements HandshakeInterceptor {

    public static final String ATTR_FETCHES_IMAGES = "fetchesImages";

    /** {@code fetch}: the client downloads pictures itself. Without it, they are put inside the messages. */
    private static final String IMAGES_HEADER = "X-Komm-Images";
    public static final String ATTR_TOKEN = "token";
    public static final String ATTR_DEVICE_ID = "deviceId";

    private final AppSessions sessions;
    private final CustomUserDetailsService userDetailsService;

    @Override
    public boolean beforeHandshake(ServerHttpRequest request, ServerHttpResponse response,
                                   WebSocketHandler wsHandler, Map<String, Object> attributes) {
        try {
            String token = extractToken(request);
            if (token == null) {
                log.warn("WebSocket handshake rejected - no token");
                return false;
            }

            var session = sessions.find(token);
            if (session.isEmpty()) {
                log.warn("WebSocket handshake rejected - unknown session");
                return false;
            }
            CustomUserDetails userDetails = (CustomUserDetails) userDetailsService.loadUserById(session.get().userId());
            attributes.put(ATTR_TOKEN, token);
            attributes.put(ATTR_DEVICE_ID, session.get().deviceId());

            UsernamePasswordAuthenticationToken auth = new UsernamePasswordAuthenticationToken(userDetails, null, userDetails.getAuthorities());

            // Store in attributes - read by JwtHandshakeHandler.determineUser()
            attributes.put("principal", auth);
            attributes.put(ATTR_FETCHES_IMAGES, "fetch".equals(request.getHeaders().getFirst(IMAGES_HEADER)));

            log.debug("WebSocket handshake authenticated: {}", userDetails.getUsername());
            return true;

        } catch (Exception e) {
            log.warn("WebSocket handshake rejected - {}", e.getMessage());
            return false;
        }
    }

    @Override
    public void afterHandshake(ServerHttpRequest request, ServerHttpResponse response,
                               WebSocketHandler wsHandler, Exception exception) {}

    private String extractToken(ServerHttpRequest request) {
        String authHeader = request.getHeaders().getFirst("Authorization");
        if (authHeader != null && authHeader.startsWith("Bearer ")) {
            return authHeader.substring(7);
        }
        return null;
    }
}