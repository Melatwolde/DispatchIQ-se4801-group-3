package com.dispatchiq.backend.api.dto;

import java.time.OffsetDateTime;

public record TrackingDto(
        String deliveryStatus,
        String assignmentStatus,
        String pickupAddress,
        String dropoffAddress,
        Double pickupLat, Double pickupLng,
        Double dropoffLat, Double dropoffLng,
        String driverName,
        String driverPhone,
        String vehiclePlate,
        Double driverLat, Double driverLng,
        OffsetDateTime driverLocationUpdatedAt
) {}