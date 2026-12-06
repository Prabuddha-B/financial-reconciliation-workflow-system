package com.frwss.system.security.service;

import com.frwss.system.audit.model.AuditActionType;
import com.frwss.system.audit.service.AuditService;
import com.frwss.system.model.User;
import com.frwss.system.repository.UserRepository;
import com.frwss.system.security.SecurityContextAdapter;
import com.frwss.system.security.dto.CreateUserRequest;
import com.frwss.system.security.exception.DuplicateUsernameException;
import com.frwss.system.security.model.Role;
import com.frwss.system.security.repository.RoleRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class UserManagementServiceTest {
    private final UserRepository users = mock(UserRepository.class);
    private final RoleRepository roles = mock(RoleRepository.class);
    private final AuditService audit = mock(AuditService.class);
    private final PasswordEncoder encoder = mock(PasswordEncoder.class);
    private final SecurityContextAdapter current = mock(SecurityContextAdapter.class);
    private final UserManagementService service = new UserManagementService(users, roles, audit, encoder, current);

    @Test
    void createsEnabledUserWithEncodedCredentialsAndAuditEntry() {
        Role auditor = role("ROLE_AUDITOR");
        when(roles.findByName("ROLE_AUDITOR")).thenReturn(Optional.of(auditor));
        when(users.findMaxUserId()).thenReturn(10);
        when(encoder.encode("fixture-password")).thenReturn("password-hash");
        when(encoder.encode("1234")).thenReturn("pin-hash");
        when(current.getCurrentUsername()).thenReturn("admin");

        service.createUser(request("1234", "1234"));

        var saved = ArgumentCaptor.forClass(User.class);
        verify(users).save(saved.capture());
        User user = saved.getValue();
        assertThat(user.getUserId()).isEqualTo(11);
        assertThat(user.getPassword()).isEqualTo("password-hash");
        assertThat(user.getPinHash()).isEqualTo("pin-hash");
        assertThat(user.isEnabled()).isTrue();
        assertThat(user.getRoles()).containsExactly(auditor);
        verify(audit).log(eq(AuditActionType.USER_CREATED), eq("User"), eq("11"), eq("admin"), anyString());
    }

    @ParameterizedTest
    @CsvSource(value = {
            "NULL|1234|PIN is required",
            "1234|NULL|Confirm PIN is required",
            "abc|abc|PIN must contain",
            "1234|5678|PINs do not match",
            "1234|1234|Invalid role selected"
    }, delimiter = '|', nullValues = "NULL")
    void rejectsInvalidCreationBeforePersisting(String pin, String confirmation, String reason) {
        assertThatThrownBy(() -> service.createUser(request(pin, confirmation)))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining(reason);
        verify(users, never()).save(any());
        verifyNoInteractions(encoder, audit);
    }

    @Test
    void rejectsDuplicateUsername() {
        when(users.findByUsername("reviewer")).thenReturn(Optional.of(new User()));

        assertThatThrownBy(() -> service.createUser(request("1234", "1234")))
                .isInstanceOf(DuplicateUsernameException.class);
        verify(users, never()).save(any());
    }

    @ParameterizedTest
    @CsvSource({
            "reviewer,true,ROLE_AUDITOR,current account",
            "other,false,ROLE_AUDITOR,disabled",
            "other,true,ROLE_ADMIN,same role"
    })
    void rejectsIneligibleSwitchTargets(String username, boolean enabled, String roleName, String reason) {
        arrangeSwitchTarget(username, enabled, roleName);

        assertThatThrownBy(() -> service.validateSwitchAccount(9))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining(reason);
    }

    @Test
    void returnsEnabledSwitchTargetWithSameRole() {
        User target = arrangeSwitchTarget("other", true, "ROLE_AUDITOR");

        assertThat(service.validateSwitchAccount(9)).isSameAs(target);
    }

    private User arrangeSwitchTarget(String username, boolean enabled, String roleName) {
        User user = new User();
        user.setUsername(username);
        user.setEnabled(enabled);
        user.setRoles(Set.of(role(roleName)));
        when(current.getCurrentUsername()).thenReturn("reviewer");
        when(current.getCurrentUserRole()).thenReturn("AUDITOR");
        when(users.findById(9)).thenReturn(Optional.of(user));
        return user;
    }

    private Role role(String name) {
        Role role = mock(Role.class);
        when(role.getName()).thenReturn(name);
        return role;
    }

    private CreateUserRequest request(String pin, String confirmation) {
        var request = new CreateUserRequest();
        request.setUsername("reviewer");
        request.setPassword("fixture-password");
        request.setRole("ROLE_AUDITOR");
        request.setPin(pin);
        request.setConfirmPin(confirmation);
        return request;
    }
}
