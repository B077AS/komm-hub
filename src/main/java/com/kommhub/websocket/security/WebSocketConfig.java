package com.kommhub.websocket.security;

import com.kommhub.websocket.session.PartialTextHandler;
import com.kommhub.websocket.session.SerializedSendHandler;
import com.kommhub.websocket.managers.AppSessionsManager;
import com.kommhub.websocket.managers.InstallationSessionsManager;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;
import org.springframework.web.socket.server.standard.ServletServerContainerFactoryBean;

@Slf4j
@Configuration
@EnableWebSocket
@RequiredArgsConstructor
public class WebSocketConfig implements WebSocketConfigurer {

    private final AppSessionsManager appSessionsManager;
    private final AppHandshakeInterceptor authInterceptor;
    private final InstallationHandshakeInterceptor installationHandshakeInterceptor;
    private final JwtHandshakeHandler handshakeHandler;
    private final InstallationSessionsManager installationSessionsManager;

    /** A client's largest message is a 50,000-character code DM, about 300,000 characters once JSON-escaped. */
    private static final int MAX_APP_MESSAGE_CHARS = 1024 * 1024;
    /** Installations answer proxied requests (permissions, bans), which grow with the size of a community. */
    private static final int MAX_INSTALLATION_MESSAGE_CHARS = 15 * 1024 * 1024;

    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        registry.addHandler(managed(appSessionsManager, MAX_APP_MESSAGE_CHARS), "/ws")
                .addInterceptors(authInterceptor)
                .setHandshakeHandler(handshakeHandler)
                .setAllowedOriginPatterns("*");

        registry.addHandler(managed(installationSessionsManager, MAX_INSTALLATION_MESSAGE_CHARS), "/ws/installations")
                .addInterceptors(installationHandshakeInterceptor)
                .setAllowedOriginPatterns("*");
    }

    private static WebSocketHandler managed(WebSocketHandler handler, int maxMessageChars) {
        return new SerializedSendHandler(new PartialTextHandler(handler, maxMessageChars));
    }

    @Bean
    public ServletServerContainerFactoryBean createWebSocketContainer() {
        ServletServerContainerFactoryBean container = new ServletServerContainerFactoryBean();
        // Allocated in full for every connection (two bytes a character): this is only the size of one piece, not
        // the largest message, which PartialTextHandler limits per endpoint.
        container.setMaxTextMessageBufferSize(16 * 1024);
        return container;
    }
}