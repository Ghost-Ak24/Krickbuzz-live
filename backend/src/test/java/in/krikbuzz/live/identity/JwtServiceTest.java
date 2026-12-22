package in.krikbuzz.live.identity;

import in.krikbuzz.live.shared.CurrentUser.Principal;
import in.krikbuzz.live.shared.CurrentUser.Role;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Base64;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.security.oauth2.jwt.JwtException;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.mock;

class JwtServiceTest {
    private JwtService service(String key, int seconds) {
        return new JwtService(mock(AccountRepository.class),
                Clock.fixed(Instant.ofEpochSecond(seconds), ZoneOffset.UTC), key, 60, new MockEnvironment());
    }

    @Test
    void productionRejectsShortKeys() {
        assertThatIllegalStateException().isThrownBy(() -> service("short", 0));
    }

    @Test
    void pinnedSignatureAndExactExpiry() {
        String key = Base64.getEncoder().encodeToString(new byte[32]);
        var tokens = service(key, 100);
        String token = tokens.issue(new Principal(42, "Example", Role.FAN));
        assertThat(tokens.decoder().decode(token).getSubject()).isEqualTo("42");
        assertThatThrownBy(() -> service(key, 160).decoder().decode(token)).isInstanceOf(JwtException.class);
        int signature = token.lastIndexOf('.') + 1;
        String modified = token.substring(0, signature) + (token.charAt(signature) == 'a' ? 'b' : 'a')
                + token.substring(signature + 1);
        assertThatThrownBy(() -> tokens.decoder().decode(modified)).isInstanceOf(JwtException.class);
    }
}
