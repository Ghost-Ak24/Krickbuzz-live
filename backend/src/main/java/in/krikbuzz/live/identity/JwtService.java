package in.krikbuzz.live.identity;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import in.krikbuzz.live.shared.CurrentUser.Principal;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.Base64;
import java.util.List;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;
import org.springframework.stereotype.Service;

@Service
@Profile("!test")
class JwtService {
    private static final String ISSUER = "krikbuzz-live";
    private static final String AUDIENCE = "krikbuzz-api";
    private final AccountRepository accounts;
    private final Clock clock;
    private final int ttl;
    private final JwtEncoder encoder;
    private final JwtDecoder decoder;

    JwtService(AccountRepository accounts, Clock clock, @Value("${JWT_SECRET:}") String secret,
               @Value("${JWT_TTL_SECONDS:3600}") int ttl, Environment environment) {
        this.accounts = accounts;
        this.clock = clock;
        if (ttl < 1 || ttl > 86400) throw new IllegalStateException("Invalid JWT lifetime");
        this.ttl = ttl;
        var key = new SecretKeySpec(keyBytes(secret, environment.matchesProfiles("local")), "HmacSHA256");
        encoder = new NimbusJwtEncoder(new ImmutableSecret<>(key));
        var verifier = NimbusJwtDecoder.withSecretKey(key).macAlgorithm(MacAlgorithm.HS256).build();
        verifier.setJwtValidator(jwt -> {
            var now = clock.instant();
            if (ISSUER.equals(jwt.getClaimAsString("iss"))
                    && jwt.getAudience() != null && jwt.getAudience().contains(AUDIENCE)
                    && jwt.getSubject() != null && jwt.getSubject().matches("[1-9][0-9]{0,18}")
                    && jwt.getIssuedAt() != null && !jwt.getIssuedAt().isAfter(now)
                    && jwt.getExpiresAt() != null && jwt.getExpiresAt().isAfter(now)
                    && !jwt.getExpiresAt().isAfter(jwt.getIssuedAt().plusSeconds(ttl))
                    && (jwt.getNotBefore() == null || !jwt.getNotBefore().isAfter(now))) {
                return OAuth2TokenValidatorResult.success();
            }
            return OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token"));
        });
        decoder = verifier;
    }

    private static byte[] keyBytes(String value, boolean local) {
        try {
            var bytes = Base64.getDecoder().decode(value);
            if (bytes.length >= 32) return bytes;
        } catch (IllegalArgumentException ignored) {
            // Older local installs used a raw secret.
        }
        var raw = value.getBytes(StandardCharsets.UTF_8);
        if (local && !value.isBlank() && raw.length >= 32) return raw;
        throw new IllegalStateException("JWT_SECRET must encode at least 32 bytes");
    }

    String issue(Principal principal) {
        var now = clock.instant();
        var claims = JwtClaimsSet.builder().issuer(ISSUER).subject(Long.toString(principal.id()))
                .audience(List.of(AUDIENCE)).issuedAt(now).expiresAt(now.plusSeconds(ttl)).build();
        var header = JwsHeader.with(MacAlgorithm.HS256).build();
        return encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
    }

    JwtDecoder decoder() { return decoder; }
    int lifetimeSeconds() { return ttl; }

    UsernamePasswordAuthenticationToken authenticate(Jwt jwt) {
        long id;
        try {
            id = Long.parseLong(jwt.getSubject());
        } catch (NumberFormatException invalid) {
            throw new InvalidBearerTokenException("Invalid subject");
        }
        var principal = accounts.findById(id).filter(Account::enabled).map(Account::principal)
                .orElseThrow(() -> new InvalidBearerTokenException("Inactive account"));
        return UsernamePasswordAuthenticationToken.authenticated(principal, null,
                List.of(new SimpleGrantedAuthority("ROLE_" + principal.role())));
    }
}
