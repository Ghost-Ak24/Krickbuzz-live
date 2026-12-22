package in.krikbuzz.live.identity;

import in.krikbuzz.live.shared.CurrentUser.Principal;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
@Profile("!test")
class AuthController {
    private final AccountService accounts;
    private final JwtService tokens;

    AuthController(AccountService accounts, JwtService tokens) {
        this.accounts = accounts;
        this.tokens = tokens;
    }

    record Signup(@NotBlank @Email @Size(max = 254) String email, @NotBlank String password,
                  @NotBlank @Size(max = 60) String name) {
        Signup { email = AccountService.normalize(email); }
        @Override public String toString() { return "Signup[redacted]"; }
    }
    record Login(@NotBlank @Email @Size(max = 254) String email, @NotBlank String password) {
        Login { email = AccountService.normalize(email); }
        @Override public String toString() { return "Login[redacted]"; }
    }
    record Auth(String token, Principal user) {
        @Override public String toString() { return "Auth[redacted]"; }
    }

    @PostMapping("/signup")
    @ResponseStatus(HttpStatus.CREATED)
    Auth signup(@Valid @RequestBody Signup input) {
        return response(accounts.signup(input.email(), input.name(), input.password()));
    }

    @PostMapping("/login")
    Auth login(@Valid @RequestBody Login input) {
        return response(accounts.login(input.email(), input.password()));
    }

    private Auth response(Principal principal) {
        return new Auth(tokens.issue(principal), principal);
    }
}
