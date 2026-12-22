package in.krikbuzz.live.identity;

import in.krikbuzz.live.shared.CurrentUser.Principal;
import in.krikbuzz.live.shared.CurrentUser.Role;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
@Profile("!test")
class AccountService implements ApplicationRunner {
    private final AccountRepository accounts;
    private final BCryptPasswordEncoder passwords = new BCryptPasswordEncoder(12);
    private final String dummyHash = passwords.encode("unused-login-fixture");
    private final String adminEmail;
    private final String adminPassword;

    AccountService(AccountRepository accounts, @Value("${ADMIN_EMAIL:}") String adminEmail,
                   @Value("${ADMIN_PASSWORD:}") String adminPassword) {
        this.accounts = accounts;
        this.adminEmail = normalize(adminEmail);
        this.adminPassword = adminPassword;
    }

    static String normalize(String email) {
        return email == null ? null : email.strip().toLowerCase(Locale.ROOT);
    }

    private static boolean validPassword(String password) {
        return !password.isBlank() && password.codePointCount(0, password.length()) >= 10
                && password.getBytes(StandardCharsets.UTF_8).length <= 72;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (adminEmail.isBlank() && adminPassword.isEmpty()) return;
        if (!adminEmail.contains("@") || adminEmail.length() > 254 || !validPassword(adminPassword)) {
            throw new IllegalStateException("Invalid bootstrap settings");
        }
        Optional<Account> existing = accounts.findByEmail(adminEmail);
        if (existing.isEmpty()) {
            try {
                create(adminEmail, "Administrator", adminPassword, Role.ADMIN);
                return;
            } catch (DataIntegrityViolationException concurrentBoot) {
                existing = accounts.findByEmail(adminEmail);
            }
        }
        if (existing.isEmpty() || existing.get().principal().role() != Role.ADMIN) {
            throw new IllegalStateException("Administrator bootstrap conflict");
        }
    }

    Principal signup(String email, String name, String password) {
        if (!validPassword(password)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        if (adminEmail.equals(email)) throw new ResponseStatusException(HttpStatus.CONFLICT);
        try {
            return create(email, name.strip(), password, Role.FAN);
        } catch (DataIntegrityViolationException duplicate) {
            throw new ResponseStatusException(HttpStatus.CONFLICT);
        }
    }

    private Principal create(String email, String name, String password, Role role) {
        return accounts.saveAndFlush(new Account(email, name, passwords.encode(password), role)).principal();
    }

    Principal login(String email, String password) {
        var account = accounts.findByEmail(email);
        if (!validPassword(password) || !passwords.matches(password,
                account.map(Account::passwordHash).orElse(dummyHash))
                || account.isEmpty() || !account.get().enabled()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        }
        return account.get().principal();
    }
}
