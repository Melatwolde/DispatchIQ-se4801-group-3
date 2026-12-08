package com.dispatchiq.backend.service;

import com.dispatchiq.backend.api.dto.DriverAssignmentDetailsDto;
import com.dispatchiq.backend.api.dto.TrackingDto;
import com.dispatchiq.backend.api.exception.AssignmentValidationException;
import com.dispatchiq.backend.entity.*;
import com.dispatchiq.backend.repository.AssignmentRepository;
import com.dispatchiq.backend.repository.DeliveryRepository;
import com.dispatchiq.backend.repository.DriverProfileRepository;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
public class TrackingService {

    private static final List<AssignmentStatus> LIVE =
            List.of(AssignmentStatus.ASSIGNED, AssignmentStatus.ACCEPTED, AssignmentStatus.IN_TRANSIT);

    private final DeliveryRepository deliveries;
    private final AssignmentRepository assignments;
    private final DriverProfileRepository profiles;
    private final JdbcTemplate jdbc;

    public TrackingService(DeliveryRepository deliveries, AssignmentRepository assignments,
                           DriverProfileRepository profiles, JdbcTemplate jdbc) {
        this.deliveries = deliveries;
        this.assignments = assignments;
        this.profiles = profiles;
        this.jdbc = jdbc;
    }

    /** Customer: who is delivering my order, and where are they. */
    @Transactional(readOnly = true)
    public TrackingDto trackForCustomer(UUID deliveryId, UUID requesterId, boolean staff) {
        Delivery d = deliveries.findById(deliveryId)
                .orElseThrow(() -> new AssignmentValidationException("Delivery not found"));
        if (!staff && !d.getCustomer().getId().equals(requesterId)) {
            throw new AccessDeniedException("Not your delivery");
        }

        Double pLat = d.getPickupCoords() != null ? d.getPickupCoords().getY() : null;
        Double pLng = d.getPickupCoords() != null ? d.getPickupCoords().getX() : null;
        Double dLat = d.getDropoffCoords() != null ? d.getDropoffCoords().getY() : null;
        Double dLng = d.getDropoffCoords() != null ? d.getDropoffCoords().getX() : null;

        Assignment a = assignments.findByDeliveryIdAndStatusIn(deliveryId, LIVE)
                .stream().findFirst().orElse(null);
        if (a == null) {
            return new TrackingDto(d.getStatus().name(), null, d.getPickupAddress(), d.getDropoffAddress(),
                    pLat, pLng, dLat, dLng, null, null, null, null, null, null);
        }

        User driver = a.getDriver();
        DriverProfile p = profiles.findByUserId(driver.getId()).orElse(null);
        return new TrackingDto(d.getStatus().name(), a.getStatus().name(),
                d.getPickupAddress(), d.getDropoffAddress(), pLat, pLng, dLat, dLng,
                driver.getFullName(), formatPhone(driver.getPhone()),
                plateFor(driver.getId()),
                p != null ? p.getCurrentLat() : null,
                p != null ? p.getCurrentLng() : null,
                p != null ? p.getLocationUpdatedAt() : null);
    }

    
    /** Drivers get their own live assignments. Staff (dispatcher/admin/manager) get all live ones. */
    @Transactional(readOnly = true)
    public List<DriverAssignmentDetailsDto> detailsForDriver(UUID userId, boolean staff) {
        List<Assignment> list = staff
                ? assignments.findByStatusInOrderByCreatedAtDesc(LIVE)
                : assignments.findByDriverIdAndStatusInOrderByCreatedAtDesc(userId, LIVE);
        return list.stream().map(this::toDetails).toList();
    }

    /** One assignment by id: the assigned driver, or staff (dispatcher/admin/manager). */
    @Transactional(readOnly = true)
    public DriverAssignmentDetailsDto detailsForAssignment(UUID assignmentId, UUID requesterId, boolean staff) {
        Assignment a = assignments.findById(assignmentId)
                .orElseThrow(() -> new AssignmentValidationException("Assignment not found"));
        if (!staff && !a.getDriver().getId().equals(requesterId)) {
            throw new AccessDeniedException("Not your assignment");
        }
        return toDetails(a);
    }

    private DriverAssignmentDetailsDto toDetails(Assignment a) {
        Delivery d = a.getDelivery();
        User c = d.getCustomer();
        return new DriverAssignmentDetailsDto(
                a.getId().toString(), d.getId().toString(), a.getStatus().name(), a.getPriority(),
                a.getPickupAddress(), a.getDropoffAddress(),
                a.getPickupLat(), a.getPickupLng(), a.getDropoffLat(), a.getDropoffLng(),
                c.getFullName(), formatPhone(c.getPhone()),
                d.getSpecialInstructions(), a.getNotes(),
                d.getRequestedPickupTime(), d.getDeadline());
    }

    private String plateFor(UUID driverId) {
        List<String> plates = jdbc.queryForList(
                "SELECT license_plate FROM vehicles WHERE driver_id = ? LIMIT 1", String.class, driverId);
        return plates.isEmpty() ? null : plates.get(0);
    }

    /** phone is a BIGINT, so a leading 0 or + is lost. Rebuild a dialable number (Ethiopia assumed). */
    private String formatPhone(Long phone) {
        if (phone == null) return null;
        String s = String.valueOf(phone);
        if (s.startsWith("251")) return "+" + s;
        if (s.length() == 9) return "+251" + s;
        return s;
    }

    
}