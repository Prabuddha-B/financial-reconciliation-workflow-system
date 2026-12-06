package com.frwss.system.integration;

import com.frwss.system.messaging.service.MessageService;
import com.frwss.system.messaging.service.NotificationService;
import com.frwss.system.model.User;
import com.frwss.system.repository.UserRepository;
import jakarta.persistence.EntityManager;
import com.frwss.system.reconciliation.model.MatchedSourceType;
import com.frwss.system.reconciliation.model.ReconciliationResult;
import com.frwss.system.reconciliation.model.ReconciliationStatus;
import com.frwss.system.reconciliation.repository.ReconciliationResultRepository;
import org.springframework.web.context.WebApplicationContext;
import java.time.LocalDateTime;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.springframework.test.web.servlet.setup.MockMvcBuilders.webAppContextSetup;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class MessagingIntegrationTest {
    @Autowired private UserRepository users;
    @Autowired private MessageService messages;
    @Autowired private NotificationService notifications;
    @Autowired private EntityManager entityManager;
    @Autowired private WebApplicationContext context;
    @Autowired private ReconciliationResultRepository results;

    @Test
    void sendPersistsMessageAndNotificationAndSupportsReading() {
        long sender = createUser(91001, "message-test-sender");
        long recipient = createUser(91002, "message-test-recipient");

        var sent = messages.sendMessage(sender, recipient, "Review request", "Please review the record.", null, null);
        entityManager.flush();
        entityManager.clear();

        assertThat(messages.getInbox(recipient)).extracting(message -> message.getSubject())
                .containsExactly("Review request");
        assertThat(messages.getSentMessages(sender)).extracting(message -> message.getId())
                .containsExactly(sent.getId());
        assertThat(notifications.getUnreadNotifications(recipient))
                .extracting(notification -> notification.getLink())
                .containsExactly("/messages/view/" + sent.getId());
        assertThat(messages.getUnreadCount(recipient)).isEqualTo(1);

        messages.markAsRead(sent.getId(), recipient);
        entityManager.flush();
        entityManager.clear();

        assertThat(messages.getUnreadCount(recipient)).isZero();
    }

    @Test
    void groupsRepeatedAlertsLinksToTheirResultAndPersistsScopedPreferences() throws Exception {
        long recipient = createUser(91003, "notification-reviewer");
        long other = createUser(91004, "notification-other");
        var result = new ReconciliationResult();
        result.setAccountingRecordId("ACC-NOTIFICATION");
        result.setMatchedSourceType(MatchedSourceType.RECEIPT);
        result.setStatus(ReconciliationStatus.APPROVED);
        result.setReconciledAt(LocalDateTime.now());
        long resultId = results.saveAndFlush(result).getId();
        notifications.notifyRecordApproved(recipient, Long.toString(resultId), "RECONCILIATION");
        notifications.notifyRecordApproved(recipient, Long.toString(resultId), "RECONCILIATION");
        entityManager.flush();
        entityManager.clear();

        var mvc = webAppContextSetup(context).apply(springSecurity()).build();
        var reviewer = user("notification-reviewer").roles("AUDITOR");
        String destination = "/reconciliation?resultId=" + resultId;
        mvc.perform(get("/notifications").with(reviewer))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("2 events")))
                .andExpect(content().string(containsString("Recommended for your role")))
                .andExpect(content().string(containsString(destination)));
        mvc.perform(get("/notifications/api/latest").with(reviewer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].link").value(destination));
        mvc.perform(get("/reconciliation").param("resultId", Long.toString(resultId)).with(reviewer))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("ACC-NOTIFICATION")));

        mvc.perform(post("/notifications/preferences").with(reviewer).with(csrf())
                        .param("muted", "APPROVED", "INVALID").param("userId", Long.toString(other)))
                .andExpect(redirectedUrl("/notifications"));
        entityManager.flush();
        entityManager.clear();
        assertThat(notifications.getMutedTypes(recipient)).containsExactly("APPROVED");
        assertThat(notifications.getMutedTypes(other)).isEmpty();
        notifications.notifyRecordApproved(recipient, Long.toString(resultId), "RECONCILIATION");
        notifications.notifyRecordApproved(other, Long.toString(resultId), "RECONCILIATION");
        assertThat(notifications.getNotifications(recipient)).hasSize(2);
        assertThat(notifications.getNotifications(other)).hasSize(1);

        mvc.perform(post("/notifications/preferences").with(reviewer).with(csrf()))
                .andExpect(redirectedUrl("/notifications"));
        assertThat(notifications.getMutedTypes(recipient)).isEmpty();
        notifications.notifyRecordApproved(recipient, Long.toString(resultId), "RECONCILIATION");
        assertThat(notifications.getUnreadCount(recipient)).isEqualTo(3);
    }

    private long createUser(int id, String username) {
        User user = new User();
        user.setUserId(id);
        user.setUsername(username);
        user.setPassword("fixture-only");
        user.setRole("AUDITOR");
        return users.save(user).getUserId();
    }
}
