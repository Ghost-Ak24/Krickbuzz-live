package in.krikbuzz.live.realtime;

import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;

@Configuration(proxyBeanMethods = false)
@EnableWebSocket
@Profile("!test")
class SocketConfiguration implements WebSocketConfigurer {
    private final LiveSockets sockets;
    private final List<String> origins;

    SocketConfiguration(LiveSockets sockets, @Value("${app.cors.origins}") List<String> origins) {
        this.sockets = sockets;
        this.origins = origins;
    }

    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        registry.addHandler(sockets, "/ws").setAllowedOrigins(origins.toArray(String[]::new));
    }
}
