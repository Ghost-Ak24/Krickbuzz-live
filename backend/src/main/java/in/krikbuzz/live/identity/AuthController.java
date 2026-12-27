package in.krikbuzz.live.identity;

import com.fasterxml.jackson.annotation.JsonInclude;
import in.krikbuzz.live.shared.CurrentUser.Principal;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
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
    @JsonInclude(JsonInclude.Include.NON_NULL)
    record Auth(String token, Principal user) {
        @Override public String toString() { return "Auth[redacted]"; }
    }

    @PostMapping("/signup")
    @ResponseStatus(HttpStatus.CREATED)
    Auth signup(@Valid @RequestBody Signup input, HttpServletRequest request, HttpServletResponse response) {
        return authenticate(accounts.signup(input.email(), input.name(), input.password()), request, response);
    }

    @PostMapping("/login")
    Auth login(@Valid @RequestBody Login input, HttpServletRequest request, HttpServletResponse response) {
        return authenticate(accounts.login(input.email(), input.password()), request, response);
    }

    @GetMapping("/session")
    Auth session(@AuthenticationPrincipal Principal user) {
        return new Auth(null, user);
    }

    @PostMapping(value = "/logout", headers = SessionCookie.HEADER + "=1")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void logout(HttpServletResponse response) {
        SessionCookie.write(response, "", 0);
    }

    private Auth authenticate(Principal user, HttpServletRequest request, HttpServletResponse response) {
        String token = tokens.issue(user);
        if (!SessionCookie.requested(request)) return new Auth(token, user);
        SessionCookie.write(response, token, tokens.lifetimeSeconds());
        return new Auth(null, user);
    }
}
