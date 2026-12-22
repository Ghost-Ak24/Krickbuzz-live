package in.krikbuzz.live.push;

import java.security.KeyPairGenerator;
import java.security.Security;
import java.security.spec.ECGenParameterSpec;
import java.util.Base64;
import nl.martijndwars.webpush.Utils;
import org.bouncycastle.jce.interfaces.ECPrivateKey;
import org.bouncycastle.jce.interfaces.ECPublicKey;
import org.bouncycastle.jce.provider.BouncyCastleProvider;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.*;

class WebPushGatewayTest {
    @Test
    void acceptsOnlyFixedHttpsProviderAuthorities() {
        for (String endpoint : new String[]{"http://fcm.googleapis.com/a", "https://127.0.0.1/a",
                "https://fcm.googleapis.com.evil.test/a", "https://user@fcm.googleapis.com/a",
                "https://fcm.googleapis.com:443/a", "https://fcm.googleapis.com/a#fragment"}) {
            assertThatIllegalArgumentException().isThrownBy(() -> WebPushGateway.destination(endpoint));
        }
    }

    @Test
    void preparesEncryptedRequestWithoutNetwork() throws Exception {
        Security.addProvider(new BouncyCastleProvider());
        var generator = KeyPairGenerator.getInstance("ECDH", "BC");
        generator.initialize(new ECGenParameterSpec("secp256r1"));
        var server = generator.generateKeyPair();
        var browser = generator.generateKeyPair();
        var encoder = Base64.getUrlEncoder().withoutPadding();
        var signer = new WebPushGateway.Signer(
                encoder.encodeToString(Utils.encode((ECPublicKey) server.getPublic())),
                encoder.encodeToString(Utils.encode((ECPrivateKey) server.getPrivate())),
                "mailto:test@example.org");
        var request = signer.request(WebPushGateway.destination("https://fcm.googleapis.com/fixture"),
                encoder.encodeToString(Utils.encode((ECPublicKey) browser.getPublic())),
                encoder.encodeToString(new byte[16]), "wicket".getBytes());
        assertThat(request.headers().firstValue("Content-Encoding")).contains("aes128gcm");
        assertThat(request.headers().firstValue("Authorization").isPresent()).isTrue();
        assertThat(request.method()).isEqualTo("POST");
    }
}
