package in.krikbuzz.live.identity;

import in.krikbuzz.live.shared.CurrentUser.Principal;
import in.krikbuzz.live.shared.CurrentUser.Role;
import jakarta.persistence.*;

@Entity
@Table(name = "users")
class Account {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String email;
    private String name;
    private String passwordHash;
    @Enumerated(EnumType.STRING)
    @Column(columnDefinition = "varchar(32)")
    private Role role;
    private boolean enabled = true;

    protected Account() {}

    Account(String email, String name, String passwordHash, Role role) {
        this.email = email;
        this.name = name;
        this.passwordHash = passwordHash;
        this.role = role;
    }

    Principal principal() { return new Principal(id, name, role); }
    boolean enabled() { return enabled; }
    String passwordHash() { return passwordHash; }
}
