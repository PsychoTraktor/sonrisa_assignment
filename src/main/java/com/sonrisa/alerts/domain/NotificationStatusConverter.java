package com.sonrisa.alerts.domain;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

/** DB stores lowercase (matches the V1 migration's CHECK constraint); Java keeps the enum uppercase. */
@Converter(autoApply = true)
public class NotificationStatusConverter implements AttributeConverter<NotificationStatus, String> {

    @Override
    public String convertToDatabaseColumn(NotificationStatus status) {
        return status == null ? null : status.name().toLowerCase();
    }

    @Override
    public NotificationStatus convertToEntityAttribute(String dbValue) {
        return dbValue == null ? null : NotificationStatus.valueOf(dbValue.toUpperCase());
    }
}
