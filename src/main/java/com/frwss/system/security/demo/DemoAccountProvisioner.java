package com.frwss.system.security.demo;

import com.frwss.system.audit.model.AuditActionType;
import com.frwss.system.audit.service.AuditService;
import com.frwss.system.model.User;
import com.frwss.system.repository.UserRepository;
import com.frwss.system.security.model.Role;
import com.frwss.system.security.repository.RoleRepository;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.annotation.Order;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.net.URI;
import java.time.LocalDateTime;
import java.util.Set;
import java.util.UUID;

/** Initializes only the reserved demo identity; never overwrites an existing account. */
@Component
@Order(100)
@ConditionalOnProperty(prefix = "frwss.demo", name = "enabled", havingValue = "true")
public class DemoAccountProvisioner implements ApplicationRunner {
    private final UserRepository users;
    private final RoleRepository roles;
    private final PasswordEncoder encoder;
    private final AuditService audit;
    private final Environment environment;

    public DemoAccountProvisioner(UserRepository users, RoleRepository roles, PasswordEncoder encoder,
                                  AuditService audit, Environment environment) {
        this.users = users;
        this.roles = roles;
        this.encoder = encoder;
        this.audit = audit;
        this.environment = environment;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        verifyIsolatedDatabase(environment);
        User existing = users.findByUsername(DemoAccessPolicy.USERNAME).orElse(null);
        if (existing != null) {
            if (existing.getRoles().size() != 1 || existing.getRoles().stream()
                    .noneMatch(role -> DemoAccessPolicy.ROLE.equals(role.getName()))) {
                throw new IllegalStateException("Reserved demo username belongs to a different role");
            }
            return; // Do not reset passwords, IDs, roles, or disabled accounts on restart.
        }

        Role role = roles.findByName(DemoAccessPolicy.ROLE).orElseGet(() -> {
            Role created = new Role();
            created.setName(DemoAccessPolicy.ROLE);
            created.setDescription("Interactive demonstration visitor");
            return roles.save(created);
        });
        User demo = new User();
        demo.setUserId(users.findMaxUserId() + 1);
        demo.setUsername(DemoAccessPolicy.USERNAME);
        demo.setRole(DemoAccessPolicy.ROLE);
        demo.setRoles(Set.of(role));
        demo.setPassword(encoder.encode(UUID.randomUUID().toString() + UUID.randomUUID()));
        demo.setEnabled(true);
        demo.setCreatedAt(LocalDateTime.now());
        users.save(demo);
        audit.log(AuditActionType.USER_CREATED, "User", demo.getUserId().toString(), "SYSTEM",
                "Created dedicated interactive demonstration account");
    }

    public static void verifyIsolatedDatabase(Environment environment) {
        if (!environment.acceptsProfiles(Profiles.of("prod"))) return;
        String expected = environment.getProperty("frwss.demo.expected-db-host", "");
        String jdbc = environment.getProperty("spring.datasource.url", "");
        if (expected.isBlank() || !jdbc.startsWith("jdbc:postgresql://")
                || !expected.equalsIgnoreCase(URI.create(jdbc.substring(5)).getHost())) {
            throw new IllegalStateException("Demo mode requires the configured isolated database host");
        }
    }
}
