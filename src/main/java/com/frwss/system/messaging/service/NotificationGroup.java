package com.frwss.system.messaging.service;

import com.frwss.system.messaging.model.Notification;
import com.frwss.system.messaging.model.NotificationType;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public record NotificationGroup(List<Notification> items) {
    private record Key(String type, String entityType, String entityId, String link) {}

    public NotificationGroup {
        items = List.copyOf(items);
    }

    public Notification latest() {
        return items.get(0);
    }

    public long unreadCount() {
        return items.stream().filter(item -> !Boolean.TRUE.equals(item.getIsRead())).count();
    }

    public static List<NotificationGroup> from(List<Notification> orderedNotifications) {
        Map<Object, List<Notification>> groups = new LinkedHashMap<>();
        for (Notification notification : orderedNotifications) {
            String entityId = notification.getEntityId();
            // Filenames and run summaries do not uniquely identify a business record.
            boolean groupable = entityId != null && !entityId.isBlank()
                    && !NotificationType.UPLOAD.name().equals(notification.getType());
            Object key = groupable
                    ? new Key(notification.getType(), notification.getEntityType(), entityId, notification.getLink())
                    : new Object();
            groups.computeIfAbsent(key, ignored -> new ArrayList<>()).add(notification);
        }
        return groups.values().stream().map(NotificationGroup::new).toList();
    }
}
