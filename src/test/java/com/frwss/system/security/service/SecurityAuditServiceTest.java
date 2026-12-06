package com.frwss.system.security.service;

import com.frwss.system.security.model.SecurityAuditLog;
import com.frwss.system.security.repository.SecurityAuditLogRepository;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class SecurityAuditServiceTest {
    @Test
    void firstEventStartsTheChainAndSecondEventLinksToTheFirst() {
        var repository = mock(SecurityAuditLogRepository.class);
        var service = new SecurityAuditService(repository);
        var captured = ArgumentCaptor.forClass(SecurityAuditLog.class);
        when(repository.findTopByOrderByLogIdDesc()).thenReturn(Optional.empty());

        service.log(17, "reviewer", "LOGIN", "SUCCESS", "127.0.0.1", "Signed in");
        verify(repository).save(captured.capture());
        var first = captured.getValue();
        assertThat(first.getPreviousHash()).isEqualTo("GENESIS");
        assertThat(first.getCurrentHash()).matches("[0-9a-f]{64}");
        assertThat(first.getCreatedAt().getNano() % 1000).isZero();

        when(repository.findTopByOrderByLogIdDesc()).thenReturn(Optional.of(first));
        service.log(17, "reviewer", "LOGOUT", "SUCCESS", "127.0.0.1", "Signed out");

        var linked = ArgumentCaptor.forClass(SecurityAuditLog.class);
        verify(repository, times(2)).save(linked.capture());
        var second = linked.getAllValues().get(1);
        assertThat(second.getPreviousHash()).isEqualTo(first.getCurrentHash());
        assertThat(second.getCurrentHash()).isNotEqualTo(first.getCurrentHash());
        assertThat(second.getEventType()).isEqualTo("LOGOUT");
    }
}
