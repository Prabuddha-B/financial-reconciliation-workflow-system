package com.frwss.system.messaging.service;

import com.frwss.system.messaging.model.Notification;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class NotificationGroupTest {
    @Test
    void onlyRepeatedEventsForTheSameRecordAndCategoryAreGrouped() {
        var newest = alert("APPROVED", "17", true);
        var differentRecord = alert("APPROVED", "18", false);
        var differentCategory = alert("REJECTED", "17", false);
        var older = alert("APPROVED", "17", false);

        var groups = NotificationGroup.from(List.of(newest, differentRecord, differentCategory, older));

        assertThat(groups).extracting(NotificationGroup::latest)
                .containsExactly(newest, differentRecord, differentCategory);
        assertThat(groups.get(0).items()).containsExactly(newest, older);
        assertThat(groups.get(0).unreadCount()).isEqualTo(1);
    }

    @Test
    void unrelatedRunsAndUploadsWithIdenticalFilenamesStaySeparate() {
        var groups = NotificationGroup.from(List.of(
                alert("RECONCILIATION", null, false), alert("RECONCILIATION", null, false),
                alert("UPLOAD", "entries.csv", false), alert("UPLOAD", "entries.csv", false)));

        assertThat(groups).hasSize(4).allSatisfy(group -> assertThat(group.items()).hasSize(1));
    }

    @Test
    void onlyKnownLocalTargetsAreExposed() {
        var row = alert("MESSAGE", "17", false);
        row.setLink("//outside.example/path");
        assertThat(NotificationService.destination(row)).isNull();
        row.setLink("/messages/view/17");
        assertThat(NotificationService.destination(row)).isEqualTo("/messages/view/17");
        row.setLink("/ingestion/dashboard");
        assertThat(NotificationService.destination(row)).isEqualTo("/ingestion");
    }

    private Notification alert(String type, String record, boolean read) {
        var alert = new Notification();
        alert.setType(type);
        alert.setEntityType("RECONCILIATION");
        alert.setEntityId(record);
        alert.setIsRead(read);
        return alert;
    }
}
