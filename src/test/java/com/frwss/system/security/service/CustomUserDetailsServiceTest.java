package com.frwss.system.security.service;

import com.frwss.system.model.User;
import com.frwss.system.repository.UserRepository;
import com.frwss.system.security.model.Role;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.userdetails.UsernameNotFoundException;

import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class CustomUserDetailsServiceTest {
    private final UserRepository users = mock(UserRepository.class);
    private final CustomUserDetailsService service = new CustomUserDetailsService(users);

    @Test
    void mapsPersistedAuthoritiesAndDisabledStatus() {
        User account = new User();
        account.setUsername("reviewer");
        account.setPassword("example-encoded-value");
        account.setEnabled(false);
        Role role = mock(Role.class);
        when(role.getName()).thenReturn("ROLE_AUDITOR");
        account.setRoles(Set.of(role));
        when(users.findByUsername("reviewer")).thenReturn(Optional.of(account));

        var details = service.loadUserByUsername("reviewer");

        assertThat(details.getUsername()).isEqualTo("reviewer");
        assertThat(details.isEnabled()).isFalse();
        assertThat(details.getAuthorities()).extracting(GrantedAuthority::getAuthority)
                .containsExactly("ROLE_AUDITOR");
    }

    @Test
    void rejectsUnknownAccount() {
        when(users.findByUsername("missing")).thenReturn(Optional.empty());

        assertThrows(UsernameNotFoundException.class, () -> service.loadUserByUsername("missing"));
    }
}
