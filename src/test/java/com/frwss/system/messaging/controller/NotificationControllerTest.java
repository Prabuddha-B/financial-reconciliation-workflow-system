package com.frwss.system.messaging.controller;

import com.frwss.system.messaging.model.Notification;
import com.frwss.system.messaging.service.NotificationService;
import com.frwss.system.model.User;
import com.frwss.system.repository.UserRepository;
import com.frwss.system.security.SecurityContextAdapter;
import org.junit.jupiter.api.Test;
import org.springframework.ui.ExtendedModelMap;
import org.springframework.web.servlet.mvc.support.RedirectAttributesModelMap;

import java.util.List;
import java.util.Optional;
import java.util.stream.LongStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class NotificationControllerTest {
    private final NotificationService service = mock(NotificationService.class);
    private final UserRepository users = mock(UserRepository.class);
    private final SecurityContextAdapter security = mock(SecurityContextAdapter.class);
    private final NotificationController controller = new NotificationController(service, users, security);

    @Test
    void unknownUserGetsEmptyPageAndBadgeCount() {
        var model = new ExtendedModelMap();

        assertThat(controller.notifications(model)).isEqualTo("notifications/notifications");
        assertThat(model.asMap()).containsEntry("notifications", List.of()).containsEntry("unreadCount", 0);
        assertThat(controller.getUnreadCount()).isZero();
        verifyNoInteractions(service);
    }

    @Test
    void latestNotificationsAreLimitedAndMappedForCurrentUser() {
        signIn();
        var rows = LongStream.rangeClosed(1, 7).mapToObj(id -> {
            var row = new Notification();
            row.setId(id);
            row.setTitle("Notice " + id);
            return row;
        }).toList();
        when(service.getNotifications(42L)).thenReturn(rows);

        assertThat(controller.getLatestNotifications())
                .extracting(dto -> dto.getTitle())
                .containsExactly("Notice 1", "Notice 2", "Notice 3", "Notice 4", "Notice 5");
    }

    @Test
    void markReadUsesTheSignedInUserAndRedirects() {
        signIn();

        assertThat(controller.markAsRead(7L, new RedirectAttributesModelMap())).isEqualTo("redirect:/notifications");
        verify(service).markAsRead(7L, 42L);
    }

    private void signIn() {
        var account = new User();
        account.setUserId(42);
        when(security.getCurrentUsername()).thenReturn("reviewer");
        when(users.findByUsername("reviewer")).thenReturn(Optional.of(account));
    }
}
