package in.krikbuzz.live.push;

import java.io.IOException;
import java.net.InetAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.security.GeneralSecurityException;
import java.security.Security;
import java.time.Duration;
import java.util.Set;
import nl.martijndwars.webpush.AbstractPushService;
import nl.martijndwars.webpush.Encoding;
import nl.martijndwars.webpush.Notification;
import org.bouncycastle.jce.provider.BouncyCastleProvider;
import org.jose4j.lang.JoseException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile("!test")
class WebPushGateway implements PushGateway {
    private static final Set<String> PROVIDERS = Set.of("fcm.googleapis.com",
            "updates.push.services.mozilla.com", "web.push.apple.com");
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2))
            .followRedirects(HttpClient.Redirect.NEVER).build();
    private final String publicKey;
    private final Signer signer;

    WebPushGateway(@Value("${VAPID_PUBLIC_KEY:}") String publicKey,
                   @Value("${VAPID_PRIVATE_KEY:}") String privateKey,
                   @Value("${VAPID_SUBJECT:}") String subject) throws GeneralSecurityException {
        this.publicKey = publicKey;
        if (!publicKey.isBlank() && !privateKey.isBlank() && !subject.isBlank()) {
            Security.addProvider(new BouncyCastleProvider());
            signer = new Signer(publicKey, privateKey, subject);
        } else {
            signer = null;
        }
    }

    @Override
    public String publicKey() {
        return signer == null ? null : publicKey;
    }

    static URI destination(String endpoint) {
        var uri = URI.create(endpoint);
        if (!"https".equals(uri.getScheme()) || uri.getHost() == null || !PROVIDERS.contains(uri.getHost())
                || uri.getRawUserInfo() != null || uri.getPort() != -1 || uri.getRawFragment() != null
                || uri.getPath().length() < 2) {
            throw new IllegalArgumentException("Unsupported push endpoint");
        }
        return uri;
    }

    @Override
    public int send(String endpoint, String key, String auth, byte[] payload) {
        URI uri = destination(endpoint);
        try {
            for (var ip : InetAddress.getAllByName(uri.getHost())) {
                if (ip.isAnyLocalAddress() || ip.isLoopbackAddress() || ip.isLinkLocalAddress()
                        || ip.isSiteLocalAddress() || ip.isMulticastAddress()
                        || (ip.getAddress()[0] & 0xfe) == 0xfc) {
                    throw new IllegalStateException("Invalid provider address");
                }
            }
            return http.send(signer.request(uri, key, auth, payload), HttpResponse.BodyHandlers.discarding())
                    .statusCode();
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Push interrupted");
        } catch (IOException | GeneralSecurityException | JoseException failure) {
            throw new IllegalStateException("Push provider unavailable");
        }
    }

    // Delegate encryption and VAPID signing to the Web Push library. Keep HTTP policy local.
    static final class Signer extends AbstractPushService<Signer> {
        Signer(String pub, String priv, String subject) throws GeneralSecurityException {
            super(pub, priv, subject);
        }

        HttpRequest request(URI uri, String key, String auth, byte[] payload)
                throws GeneralSecurityException, IOException, JoseException {
            var frame = prepareRequest(new Notification(uri.toString(), key, auth, payload, 60),
                    Encoding.AES128GCM);
            var builder = HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(4));
            frame.getHeaders().forEach(builder::header);
            return builder.POST(HttpRequest.BodyPublishers.ofByteArray(frame.getBody())).build();
        }
    }
}
