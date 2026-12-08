package com.dispatchiq.backend.api.controller;

import com.dispatchiq.backend.api.dto.DriverAssignmentDetailsDto;
import com.dispatchiq.backend.api.dto.TrackingDto;
import com.dispatchiq.backend.service.CurrentUserService;
import com.dispatchiq.backend.service.TrackingService;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1")
@Tag(name = "tracking", description = "Delivery tracking and assignment details")
public class TrackingController {

    private final TrackingService tracking;
    private final CurrentUserService currentUser;

    public TrackingController(TrackingService tracking, CurrentUserService currentUser) {
        this.tracking = tracking;
        this.currentUser = currentUser;
    }

    /** Customer (own delivery) or staff (any delivery). */
    @GetMapping("/tracking/deliveries/{deliveryId}")
    @PreAuthorize("hasAnyAuthority('CUSTOMER', 'DISPATCHER', 'ADMIN', 'MANAGER')")
    public ResponseEntity<TrackingDto> track(@PathVariable UUID deliveryId, Authentication auth) {
        return ResponseEntity.ok(tracking.trackForCustomer(deliveryId, currentUser.id(), isStaff(auth)));
    }

    @GetMapping("/driver/me/assignments")
    @PreAuthorize("hasAnyAuthority('DRIVER', 'DISPATCHER')")
    public ResponseEntity<List<DriverAssignmentDetailsDto>> myAssignments(Authentication auth) {
        return ResponseEntity.ok(tracking.detailsForDriver(currentUser.id(), isStaff(auth)));
    }

    @GetMapping("/tracking/assignments/{id}")
    @PreAuthorize("hasAnyAuthority('DRIVER', 'DISPATCHER', 'ADMIN', 'MANAGER')")
    public ResponseEntity<DriverAssignmentDetailsDto> assignmentDetails(@PathVariable UUID id, Authentication auth) {
        return ResponseEntity.ok(tracking.detailsForAssignment(id, currentUser.id(), isStaff(auth)));
    }

    private boolean isStaff(Authentication auth) {
        return auth.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .anyMatch(r -> r.equals("DISPATCHER") || r.equals("ADMIN") || r.equals("MANAGER"));
    }
}