package com.frwss.system.messaging.controller;

import com.frwss.system.messaging.dto.NotificationDto;
import com.frwss.system.messaging.model.Notification;
import com.frwss.system.messaging.service.NotificationService;
import com.frwss.system.model.User;
import com.frwss.system.repository.UserRepository;
import com.frwss.system.security.SecurityContextAdapter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.List;
import java.util.Locale;
import com.frwss.system.messaging.model.NotificationType;
import com.frwss.system.messaging.service.NotificationGroup;
import java.util.stream.Collectors;

/**
 * Notification pages and small JSON endpoints (under /notifications). Every action works on the
 * logged-in user's own notifications only. Unlike the messaging controller, an unknown user does
 * not cause an exception: the page shows an error and an empty list.
 */
@Controller
@RequestMapping("/notifications")
public class NotificationController {

    private static final Logger log = LoggerFactory.getLogger(NotificationController.class);

    private final NotificationService notificationService;
    private final UserRepository userRepository;
    private final SecurityContextAdapter securityContextAdapter;

    public NotificationController(
            NotificationService notificationService,
            UserRepository userRepository,
            SecurityContextAdapter securityContextAdapter) {
        this.notificationService = notificationService;
        this.userRepository = userRepository;
        this.securityContextAdapter = securityContextAdapter;
    }

    /**
     * Finds the logged-in user's id. Never throws: returns null when nobody is logged in or the
     * user is not in the database, and callers treat null as 'not authenticated'.
     */
    private Long getCurrentUserId() {
        try {
            String username = securityContextAdapter.getCurrentUsername();
            if (username == null || username.isEmpty()) {
                log.warn("Username is null or empty");
                return null;
            }
            User user = userRepository.findByUsername(username)
                    .orElse(null);
            if (user == null) {
                log.warn("User not found: {}", username);
                return null;
            }
            return user.getUserId().longValue();
        } catch (Exception e) {
            log.error("Error getting current user ID: {}", e.getMessage());
            return null;
        }
    }

    /**
     * GET /notifications. Shows the current user's notifications and unread count. Shows an error
     * and an empty list when the user cannot be identified or loading fails.
     */
    @GetMapping
    public String notifications(Model model) {
        try {
            Long userId = getCurrentUserId();
            if (userId == null) {
                log.warn("User not authenticated for notifications page");
                model.addAttribute("error", "User not authenticated");
                model.addAttribute("notifications", List.of());
                model.addAttribute("unreadCount", 0);
                return "notifications/notifications";
            }

            List<Notification> notifications = notificationService.getNotifications(userId);
            long unreadCount = notificationService.getUnreadCount(userId);

            log.info("Loaded {} notifications for user {}, {} unread",
                    notifications != null ? notifications.size() : 0,
                    userId, unreadCount);

            List<Notification> items = notifications != null ? notifications : List.of();
            model.addAttribute("notifications", items);
            model.addAttribute("notificationGroups", NotificationGroup.from(items));
            model.addAttribute("mutedTypes", notificationService.getMutedTypes(userId));
            model.addAttribute("notificationTypes", NotificationType.values());
            String role = securityContextAdapter.getCurrentUserRole();
            model.addAttribute("recommendedTypes", switch (role == null ? "" : role.toUpperCase(Locale.ROOT)) {
                case "APPROVER" -> List.of("APPROVAL", "WORKFLOW", "TASK");
                case "ENTRY_STAFF" -> List.of("UPLOAD", "RECONCILIATION", "APPROVED", "REJECTED");
                case "AUDITOR" -> List.of("RECONCILIATION", "SYSTEM", "WORKFLOW");
                default -> List.of("SYSTEM", "APPROVAL", "RECONCILIATION");
            });
            model.addAttribute("unreadCount", unreadCount);
        } catch (Exception e) {
            log.error("Error loading notifications: {}", e.getMessage(), e);
            model.addAttribute("error", "Failed to load notifications: " + e.getMessage());
            model.addAttribute("notifications", List.of());
            model.addAttribute("unreadCount", 0);
        }
        return "notifications/notifications";
    }

    @PostMapping("/preferences")
    public String updatePreferences(@RequestParam(name = "muted", required = false) List<String> muted,
                                    RedirectAttributes redirect) {
        Long userId = getCurrentUserId();
        if (userId == null) {
            redirect.addFlashAttribute("error", "Sign in to update notification preferences.");
        } else {
            notificationService.saveMutedTypes(userId, muted == null ? List.of() : muted);
            redirect.addFlashAttribute("successMessage", "Notification preferences saved.");
        }
        return "redirect:/notifications";
    }

    /**
     * POST /notifications/mark-read/{id}. Marks one of the user's notifications as read, then
     * returns to the list with a message.
     */
    @PostMapping("/mark-read/{id}")
    public String markAsRead(@PathVariable Long id, RedirectAttributes redirectAttributes) {
        try {
            Long userId = getCurrentUserId();
            if (userId == null) {
                redirectAttributes.addFlashAttribute("error", "User not authenticated");
                return "redirect:/notifications";
            }
            notificationService.markAsRead(id, userId);
            redirectAttributes.addFlashAttribute("successMessage", "✅ Notification marked as read!");
        } catch (Exception e) {
            log.error("Error marking notification as read: {}", e.getMessage());
            redirectAttributes.addFlashAttribute("error", "❌ Failed to mark notification as read: " + e.getMessage());
        }
        return "redirect:/notifications";
    }

    /**
     * POST /notifications/mark-all-read. Marks all of the user's notifications as read.
     */
    @PostMapping("/mark-all-read")
    public String markAllAsRead(RedirectAttributes redirectAttributes) {
        try {
            Long userId = getCurrentUserId();
            if (userId == null) {
                redirectAttributes.addFlashAttribute("error", "User not authenticated");
                return "redirect:/notifications";
            }
            notificationService.markAllAsRead(userId);
            redirectAttributes.addFlashAttribute("successMessage", "✅ All notifications marked as read!");
        } catch (Exception e) {
            log.error("Error marking all notifications as read: {}", e.getMessage());
            redirectAttributes.addFlashAttribute("error", "❌ Failed to mark notifications as read: " + e.getMessage());
        }
        return "redirect:/notifications";
    }

    /**
     * POST /notifications/delete/{id}. Soft-deletes one notification: it is hidden from the user
     * but stays in the database.
     */
    @PostMapping("/delete/{id}")
    public String deleteNotification(@PathVariable Long id, RedirectAttributes redirectAttributes) {
        try {
            Long userId = getCurrentUserId();
            if (userId == null) {
                redirectAttributes.addFlashAttribute("error", "User not authenticated");
                return "redirect:/notifications";
            }
            notificationService.deleteNotification(id, userId);
            redirectAttributes.addFlashAttribute("successMessage", "🗑️ Notification deleted successfully!");
        } catch (Exception e) {
            log.error("Error deleting notification: {}", e.getMessage());
            redirectAttributes.addFlashAttribute("error", "❌ Failed to delete notification: " + e.getMessage());
        }
        return "redirect:/notifications";
    }

    /**
     * GET /notifications/api/unread-count. JSON number for the bell badge in the navigation bar.
     * Returns 0 when the user is unknown or an error occurs.
     */
    @GetMapping("/api/unread-count")
    @ResponseBody
    public long getUnreadCount() {
        try {
            Long userId = getCurrentUserId();
            if (userId == null) return 0;
            return notificationService.getUnreadCount(userId);
        } catch (Exception e) {
            log.error("Error getting unread count: {}", e.getMessage());
            return 0;
        }
    }

    /**
     * GET /notifications/api/latest. JSON list of the user's 5 most recent notifications for the
     * navigation bar dropdown. Returns an empty list when the user is unknown or an error occurs.
     */
    @GetMapping("/api/latest")
    @ResponseBody
    public List<NotificationDto> getLatestNotifications() {
        try {
            Long userId = getCurrentUserId();
            if (userId == null) return List.of();

            List<Notification> notifications = notificationService.getNotifications(userId);
            if (notifications == null) return List.of();

            return NotificationGroup.from(notifications).stream()
                    .limit(5)
                    .map(NotificationGroup::latest)
                    .map(n -> {
                        NotificationDto dto = new NotificationDto();
                        dto.setId(n.getId());
                        dto.setTitle(n.getTitle());
                        dto.setMessage(n.getMessage());
                        dto.setType(n.getType());
                        dto.setIsRead(n.getIsRead());
                        dto.setLink(NotificationService.destination(n));
                        dto.setCreatedAt(n.getCreatedAt());
                        dto.setEntityType(n.getEntityType());
                        dto.setEntityId(n.getEntityId());
                        return dto;
                    })
                    .collect(Collectors.toList());
        } catch (Exception e) {
            log.error("Error getting latest notifications: {}", e.getMessage());
            return List.of();
        }
    }
}