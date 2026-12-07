package com.dispatchiq.backend.service;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.dispatchiq.backend.api.dto.AssignmentAcceptResponse;
import com.dispatchiq.backend.api.exception.AssignmentConflictException;
import com.dispatchiq.backend.api.exception.AssignmentValidationException;
import com.dispatchiq.backend.entity.Assignment;
import com.dispatchiq.backend.entity.AssignmentStatus;
import com.dispatchiq.backend.entity.Delivery;
import com.dispatchiq.backend.entity.DeliveryStatus;
import com.dispatchiq.backend.entity.DriverProfile;
import com.dispatchiq.backend.entity.DriverStructuralState;
import com.dispatchiq.backend.repository.AssignmentRepository;
import com.dispatchiq.backend.repository.DeliveryRepository;
import com.dispatchiq.backend.repository.DriverProfileRepository;

@Service
public class AssignmentAcceptServiceImpl implements AssignmentAcceptService {

    private static final List<AssignmentStatus> ACCEPTED_STATUSES = List.of(
            AssignmentStatus.ACCEPTED,
            AssignmentStatus.IN_TRANSIT,
            AssignmentStatus.COMPLETED);

    private final AssignmentRepository assignmentRepository;
    private final DeliveryRepository deliveryRepository;
    private final DriverProfileRepository driverProfileRepository;
    private final DriverMatcher driverMatcher;

    public AssignmentAcceptServiceImpl(
            AssignmentRepository assignmentRepository,
            DeliveryRepository deliveryRepository,
            DriverProfileRepository driverProfileRepository,
            DriverMatcher driverMatcher) {
        this.assignmentRepository = assignmentRepository;
        this.deliveryRepository = deliveryRepository;
        this.driverProfileRepository = driverProfileRepository;
        this.driverMatcher = driverMatcher;
    }

    @Override
    @Transactional
    public AssignmentAcceptResponse acceptAssignment(UUID assignmentId, UUID driverId,  boolean dispatcherOverride) {
        Assignment assignment = assignmentRepository.findByIdForUpdate(assignmentId)
                .orElseThrow(() -> new AssignmentValidationException("Assignment not found"));

        if (!assignment.getDriver().getId().equals(driverId)) {
            throw new AssignmentValidationException("Assignment is assigned to another driver");
        }

        Delivery delivery = deliveryRepository.findByIdForUpdate(assignment.getDelivery().getId())
                .orElseThrow(() -> new AssignmentValidationException("Delivery not found"));

        if (assignment.getStatus() == AssignmentStatus.ACCEPTED) {
            return toResponse(assignment, "Assignment already accepted");
        }
        if (assignment.getStatus() != AssignmentStatus.ASSIGNED) {
            throw new AssignmentValidationException(
                    "Assignment is not in assignable state: " + assignment.getStatus());
        }

        boolean anotherAssignmentAccepted = assignmentRepository
                .findByDeliveryIdAndStatusIn(delivery.getId(), ACCEPTED_STATUSES)
                .stream()
                .anyMatch(active -> !active.getId().equals(assignmentId));
        if (anotherAssignmentAccepted) {
            throw new AssignmentConflictException("This delivery was already accepted by another assignment");
        }

        DriverProfile profile = driverProfileRepository.findByUserId(driverId)
            .orElseThrow(() -> new AssignmentValidationException("Driver profile not found"));

        if (!dispatcherOverride) {
            driverMatcher.rejectionReason(
                            profile,
                            assignment.getPickupLat(),
                            assignment.getPickupLng(),
                            DriverMatcher.ACCEPT_LOAD)
                    .ifPresent(reason -> {
                        throw new AssignmentValidationException(reason);
                    });
        }

        assignment.setStatus(AssignmentStatus.ACCEPTED);
        assignment.setAcceptedAt(OffsetDateTime.now());
        delivery.setStatus(DeliveryStatus.ASSIGNED);
        profile.setStructuralState(DriverStructuralState.ON_DELIVERY);

        assignmentRepository.save(assignment);
        deliveryRepository.save(delivery);
        driverProfileRepository.save(profile);

        return toResponse(assignment, "Assignment accepted successfully");
    }

    private AssignmentAcceptResponse toResponse(Assignment assignment, String message) {
        return new AssignmentAcceptResponse(
                assignment.getId().toString(),
                assignment.getStatus().name(),
                message,
                assignment.getDelivery().getId().toString(),
                assignment.getAcceptedAt());
    }
}
