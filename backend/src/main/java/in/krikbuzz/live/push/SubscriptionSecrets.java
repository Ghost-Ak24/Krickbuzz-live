package in.krikbuzz.live.push;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile("!test")
class SubscriptionSecrets {
    private final SecureRandom random = new SecureRandom();
    private final SecretKeySpec key;

    SubscriptionSecrets(@Value("${PUSH_STORAGE_KEY:}") String encoded) {
        key = encoded.isBlank() ? null : new SecretKeySpec(Base64.getDecoder().decode(encoded), "AES");
        if (key != null && key.getEncoded().length != 32) {
            throw new IllegalArgumentException("PUSH_STORAGE_KEY must encode 32 bytes");
        }
    }

    boolean enabled() { return key != null; }

    String seal(String plain, byte[] binding) {
        byte[] iv = new byte[12];
        random.nextBytes(iv);
        byte[] data = crypt(Cipher.ENCRYPT_MODE, iv, binding, plain.getBytes(StandardCharsets.UTF_8));
        return Base64.getEncoder().encodeToString(ByteBuffer.allocate(12 + data.length).put(iv).put(data).array());
    }

    String open(String encoded, byte[] binding) {
        ByteBuffer input = ByteBuffer.wrap(Base64.getDecoder().decode(encoded));
        byte[] iv = new byte[12];
        input.get(iv);
        byte[] data = new byte[input.remaining()];
        input.get(data);
        return new String(crypt(Cipher.DECRYPT_MODE, iv, binding, data), StandardCharsets.UTF_8);
    }

    private byte[] crypt(int mode, byte[] iv, byte[] binding, byte[] input) {
        try {
            var cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(mode, key, new GCMParameterSpec(128, iv));
            cipher.updateAAD(binding);
            return cipher.doFinal(input);
        } catch (GeneralSecurityException failure) {
            throw new IllegalStateException("Cannot process subscription");
        }
    }
}
