package in.krikbuzz.live.identity;

import com.fasterxml.jackson.databind.ObjectMapper;
import in.krikbuzz.live.shared.ApiError;
import in.krikbuzz.live.shared.CurrentUser;
import java.util.List;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.util.matcher.IpAddressMatcher;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

@Configuration(proxyBeanMethods = false)
class SecurityConfiguration {
    @Bean
    CurrentUser currentUser() {
        return () -> {
            var auth = SecurityContextHolder.getContext().getAuthentication();
            if (auth != null && auth.isAuthenticated() && auth.getPrincipal() instanceof CurrentUser.Principal user) {
                return user;
            }
            throw new AuthenticationCredentialsNotFoundException("Authentication required");
        };
    }

    @Bean
    SecurityFilterChain security(HttpSecurity http, ObjectMapper mapper,
            ObjectProvider<JwtService> services,
            @Value("${app.cors.origins}") List<String> origins) throws Exception {
        var cors = new CorsConfiguration();
        cors.setAllowedOrigins(origins);
        cors.setAllowedMethods(List.of("GET", "POST", "DELETE"));
        cors.setAllowedHeaders(List.of("Authorization", "Content-Type"));
        var source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/**", cors);

        AuthenticationEntryPoint unauthorized = (req, res, ex) -> {
            res.setStatus(401);
            res.setHeader("WWW-Authenticate", "Bearer");
            res.setContentType(MediaType.APPLICATION_JSON_VALUE);
            mapper.writeValue(res.getOutputStream(), ApiError.of("UNAUTHORIZED", "Authentication required"));
        };
        var tokens = services.getIfAvailable();
        if (tokens != null) {
            http.oauth2ResourceServer(server -> server.authenticationEntryPoint(unauthorized)
                    .bearerTokenResolver(new SessionCookie())
                    .jwt(jwt -> jwt.decoder(tokens.decoder()).jwtAuthenticationConverter(tokens::authenticate)));
        }
        var ipv4 = new IpAddressMatcher("127.0.0.0/8");
        var ipv6 = new IpAddressMatcher("::1");
        // Cookie actions require the non-simple, same-origin SessionCookie.HEADER.
        return http.cors(c -> c.configurationSource(source)).csrf(csrf -> csrf.disable())
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(a -> a
                        .requestMatchers(HttpMethod.GET, "/api/health", "/ws", "/api/matches",
                                "/api/matches/*/balls", "/api/matches/*/scorecard", "/api/matches/*/leaderboard",
                                "/api/matches/*/chat", "/api/matches/*/push/key").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/ready").access((authentication, context) ->
                                new org.springframework.security.authorization.AuthorizationDecision(
                                        ipv4.matches(context.getRequest()) || ipv6.matches(context.getRequest())))
                        .requestMatchers(HttpMethod.POST, "/api/auth/signup", "/api/auth/login", "/api/auth/logout").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/auth/session").authenticated()
                        .requestMatchers(HttpMethod.POST, "/api/matches/*/simulate").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.POST, "/api/matches/*/predictions", "/api/matches/*/chat",
                                "/api/matches/*/ask", "/api/matches/*/push").hasAnyRole("FAN", "ADMIN")
                        .requestMatchers(HttpMethod.GET, "/api/matches/*/predictions/me").hasAnyRole("FAN", "ADMIN")
                        .requestMatchers(HttpMethod.DELETE, "/api/matches/*/push/*").hasAnyRole("FAN", "ADMIN")
                        .anyRequest().denyAll())
                .exceptionHandling(errors -> errors.authenticationEntryPoint(unauthorized).accessDeniedHandler((req, res, ex) -> {
                    res.setStatus(403);
                    res.setContentType(MediaType.APPLICATION_JSON_VALUE);
                    mapper.writeValue(res.getOutputStream(), ApiError.of("FORBIDDEN", "Access denied"));
                }))
                .build();
    }
}
