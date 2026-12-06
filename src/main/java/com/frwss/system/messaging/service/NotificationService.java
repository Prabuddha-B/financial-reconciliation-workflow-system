package com.frwss.system.messaging.service;

import com.frwss.system.messaging.exception.MessagingAccessDeniedException;
import com.frwss.system.messaging.exception.MessagingNotFoundException;
import com.frwss.system.messaging.model.Notification;
import com.frwss.system.messaging.model.NotificationPreference;
import com.frwss.system.messaging.model.NotificationType;
import com.frwss.system.messaging.repository.NotificationRepository;
import com.frwss.system.messaging.repository.NotificationPreferenceRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.util.UriComponentsBuilder;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Service for handling notifications
 *
 * Key Features:
 * 1. Create notifications for various events
 * 2. Track read/unread status
 * 3. Link to relevant pages (via link field)
 * 4. Soft delete
 */
@Service
public class NotificationService {

    private static final Logger log = LoggerFactory.getLogger(NotificationService.class);

    private final NotificationRepository notificationRepository;

    private final NotificationPreferenceRepository preferences;

    public NotificationService(NotificationRepository notificationRepository,
                               NotificationPreferenceRepository preferences) {
        this.preferences = preferences;
        this.notificationRepository = notificationRepository;
    }

    /**
     * Create a new notification
     *
     * @param recipientId Who receives this notification
     * @param senderId Who sent it (optional)
     * @param title Short title
     * @param message Detailed message
     * @param type Type of notification (MESSAGE, APPROVAL, etc.)
     * @param link URL to navigate to (optional)
     * @param entityType Type of entity referenced (optional)
     * @param entityId ID of entity referenced (optional)
     * @return the saved notification, or null when the recipient muted this category
     */
    @Transactional
    public Notification createNotification(
            Long recipientId,
            Long senderId,
            String title,
            String message,
            NotificationType type,
            String link,
            String entityType,
            String entityId) {

        if (getMutedTypes(recipientId).contains(type.name())) {
            return null;
        }

        log.info("Creating notification for user {}: {}", recipientId, title);

        Notification notification = new Notification();
        notification.setRecipientId(recipientId);
        notification.setSenderId(senderId);
        notification.setTitle(title);
        notification.setMessage(message);
        notification.setType(type.name());
        notification.setLink(link);
        notification.setEntityType(entityType);
        notification.setEntityId(entityId);
        notification.setCreatedAt(LocalDateTime.now());

        Notification savedNotification = notificationRepository.save(notification);
        log.info("✅ Notification created. ID: {}", savedNotification.getId());

        return savedNotification;
    }

    /**
     * Get all notifications for a user
     */
    @Transactional(readOnly = true)
    public List<Notification> getNotifications(Long userId) {
        return notificationRepository.findByRecipientId(userId);
    }

    /**
     * Get unread notifications for a user
     */
    @Transactional(readOnly = true)
    public List<Notification> getUnreadNotifications(Long userId) {
        return notificationRepository.findUnreadByRecipientId(userId);
    }

    /**
     * Get unread count for a user (for badge display)
     */
    @Transactional(readOnly = true)
    public long getUnreadCount(Long userId) {
        return notificationRepository.countUnreadByRecipientId(userId);
    }

    /**
     * Mark a notification as read
     */
    @Transactional
    public void markAsRead(Long notificationId, Long userId) {
        Notification notification = notificationRepository.findById(notificationId)
                .orElseThrow(() -> new MessagingNotFoundException("Notification not found"));

        if (!notification.getRecipientId().equals(userId)) {
            throw new MessagingAccessDeniedException("You are not authorized to read this notification");
        }

        if (!notification.getIsRead()) {
            notification.setIsRead(true);
            notification.setReadAt(LocalDateTime.now());
            notificationRepository.save(notification);
            log.info("Notification {} marked as read by user {}", notificationId, userId);
        }
    }

    /**
     * Mark all notifications as read for a user
     */
    @Transactional
    public void markAllAsRead(Long userId) {
        notificationRepository.markAllAsRead(userId);
        log.info("All notifications marked as read by user {}", userId);
    }

    /**
     * Delete a notification (soft delete)
     */
    @Transactional
    public void deleteNotification(Long notificationId, Long userId) {
        Notification notification = notificationRepository.findById(notificationId)
                .orElseThrow(() -> new MessagingNotFoundException("Notification not found"));

        if (!notification.getRecipientId().equals(userId)) {
            throw new MessagingAccessDeniedException("You are not authorized to delete this notification");
        }

        notification.setIsDeleted(true);
        notificationRepository.save(notification);
        log.info("🗑️ Notification {} deleted by user {}", notificationId, userId);
    }

    @Transactional(readOnly = true)
    public Set<String> getMutedTypes(Long userId) {
        return preferences.findById(userId)
                .map(preference -> Arrays.stream(preference.getMutedTypes().split(","))
                        .filter(value -> !value.isBlank()).collect(Collectors.toUnmodifiableSet()))
                .orElse(Set.of());
    }

    @Transactional
    public void saveMutedTypes(Long userId, List<String> mutedTypes) {
        Set<String> selected = Set.copyOf(mutedTypes);
        String stored = Arrays.stream(NotificationType.values())
                .map(Enum::name).filter(selected::contains).collect(Collectors.joining(","));
        preferences.save(new NotificationPreference(userId, stored));
    }

    public static String destination(Notification notification) {
        String type = notification.getType();
        String id = notification.getEntityId();
        if (id != null && id.matches("[0-9]{1,18}")
                && (NotificationType.APPROVED.name().equals(type) || NotificationType.REJECTED.name().equals(type))
                && "RECONCILIATION".equalsIgnoreCase(notification.getEntityType())) {
            return UriComponentsBuilder.fromPath("/reconciliation")
                    .queryParam("resultId", "{record}").encode().buildAndExpand(id).toUriString();
        }
        String link = notification.getLink();
        if ("/ingestion/dashboard".equals(link)) {
            return "/ingestion";
        }
        return link != null && link.matches("/[a-zA-Z0-9][a-zA-Z0-9/_-]*") ? link : null;
    }

    // ========== Business-Specific Notification Methods ==========

    /**
     * Notify that a workflow approval is needed
     */
    @Transactional
    public void notifyWorkflowApproval(Long workflowId, Long approverId, String details) {
        createNotification(
                approverId,
                null,
                "Workflow Approval Needed",
                "Workflow #" + workflowId + " requires your approval. " + details,
                NotificationType.APPROVAL,
                "/workflow/status/" + workflowId,
                "WORKFLOW",
                workflowId.toString()
        );
    }

    /**
     * Notify that reconciliation is complete
     */
    @Transactional
    public void notifyReconciliationComplete(Long userId, int exactCount, int partialCount, int orphanCount) {
        createNotification(
                userId,
                null,
                "Reconciliation Complete",
                String.format("Reconciliation completed! Exact: %d, Partial: %d, Orphans: %d",
                        exactCount, partialCount, orphanCount),
                NotificationType.RECONCILIATION,
                "/reconciliation",
                "RECONCILIATION",
                null
        );
    }

    /**
     * Notify that a record has been approved
     */
    @Transactional
    public void notifyRecordApproved(Long userId, String recordId, String recordType) {
        createNotification(
                userId,
                null,
                "Record Approved",
                recordType + " record " + recordId + " has been approved.",
                NotificationType.APPROVED,
                "/reconciliation",
                recordType,
                recordId
        );
    }

    /**
     * Notify that a record has been rejected
     */
    @Transactional
    public void notifyRecordRejected(Long userId, String recordId, String recordType) {
        createNotification(
                userId,
                null,
                "❌ Record Rejected",
                recordType + " record " + recordId + " has been rejected.",
                NotificationType.REJECTED,
                "/reconciliation",
                recordType,
                recordId
        );
    }

    /**
     * Send a system reminder notification
     */
    @Transactional
    public void notifySystemReminder(Long userId, String title, String message) {
        createNotification(
                userId,
                null,
                "🔔 " + title,
                message,
                NotificationType.REMINDER,
                null,
                "SYSTEM",
                null
        );
    }

    /**
     * Notify about a new file upload
     */
    @Transactional
    public void notifyUploadComplete(Long userId, String filename, String uploader) {
        createNotification(
                userId,
                null,
                "File Upload Complete",
                "File '" + filename + "' has been uploaded by " + uploader + ".",
                NotificationType.UPLOAD,
                "/ingestion",
                "UPLOAD",
                filename
        );
    }
}