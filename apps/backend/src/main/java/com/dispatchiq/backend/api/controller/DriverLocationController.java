package com.dispatchiq.backend.api.controller;

import com.dispatchiq.backend.entity.LocationSource;
import com.dispatchiq.backend.service.CurrentUserService;
import com.dispatchiq.backend.service.DriverLocationService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/drivers/me")
@PreAuthorize("hasAnyAuthority('DRIVER', 'DISPATCHER')")
public class DriverLocationController {

    private final DriverLocationService service;
    private final CurrentUserService currentUser;

    public DriverLocationController(DriverLocationService service, CurrentUserService currentUser) {
        this.service = service;
        this.currentUser = currentUser;
    }

    public record LocationRequest(
            @DecimalMin("-90") @DecimalMax("90") double lat,
            @DecimalMin("-180") @DecimalMax("180") double lng,
            @NotNull LocationSource source) {}

    @PutMapping("/location")
    public ResponseEntity<Void> update(@Valid @RequestBody LocationRequest request) {
        service.updateLocation(currentUser.id(), request.lat(), request.lng(), request.source());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/online")
    public ResponseEntity<Void> online() {
        service.goOnline(currentUser.id());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/offline")
    public ResponseEntity<Void> offline() {
        service.goOffline(currentUser.id());
        return ResponseEntity.noContent().build();
    }
}