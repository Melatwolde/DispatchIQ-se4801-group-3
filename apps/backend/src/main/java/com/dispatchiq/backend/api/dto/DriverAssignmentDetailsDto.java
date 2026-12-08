package com.dispatchiq.backend.api.dto;

import java.time.OffsetDateTime;

public record DriverAssignmentDetailsDto(
        String assignmentId,
        String deliveryId,
        String status,
        int priority,
        String pickupAddress,
        String dropoffAddress,
        double pickupLat, double pickupLng,
        double dropoffLat, double dropoffLng,
        String customerName,
        String customerPhone,
        String specialInstructions,
        String notes,
        OffsetDateTime requestedPickupTime,
        OffsetDateTime deadline
) {}