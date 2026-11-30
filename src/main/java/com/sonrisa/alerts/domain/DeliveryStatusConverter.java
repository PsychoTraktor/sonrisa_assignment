package com.sonrisa.alerts.domain;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

/** DB stores lowercase (matches the V1 migration's CHECK constraint); Java keeps the enum uppercase. */
@Converter(autoApply = true)
public class DeliveryStatusConverter implements AttributeConverter<DeliveryStatus, String> {

    @Override
    public String convertToDatabaseColumn(DeliveryStatus status) {
        return status == null ? null : status.name().toLowerCase();
    }

    @Override
    public DeliveryStatus convertToEntityAttribute(String dbValue) {
        return dbValue == null ? null : DeliveryStatus.valueOf(dbValue.toUpperCase());
    }
}
