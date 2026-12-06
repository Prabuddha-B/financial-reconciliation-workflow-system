package com.frwss.system.messaging.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "notification_preferences")
public class NotificationPreference {
    @Id
    private Long userId;

    @Column(nullable = false)
    private String mutedTypes;

    protected NotificationPreference() {
    }

    public NotificationPreference(Long userId, String mutedTypes) {
        this.userId = userId;
        this.mutedTypes = mutedTypes;
    }

    public String getMutedTypes() {
        return mutedTypes;
    }
}
