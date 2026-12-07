package com.dispatchiq.backend.service;

import com.dispatchiq.backend.api.exception.AssignmentValidationException;
import com.dispatchiq.backend.entity.DriverProfile;
import com.dispatchiq.backend.entity.DriverStructuralState;
import com.dispatchiq.backend.entity.LocationSource;
import com.dispatchiq.backend.repository.DriverProfileRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.UUID;

@Service
public class DriverLocationService {

    private static final Duration LOCATION_TTL = Duration.ofMinutes(5);
    private static final Duration GPS_FRESHNESS = Duration.ofMinutes(2);
    private static final String KEY_PREFIX = "telemetry:driver:";

    private final DriverProfileRepository profiles;
    private final StringRedisTemplate redisTemplate;
    private final boolean allowManual;

    @Autowired
    public DriverLocationService(
            DriverProfileRepository profiles,
            @Autowired(required = false) StringRedisTemplate redisTemplate,
            @Value("${dispatchiq.location.allow-manual:false}") boolean allowManual) {
        this.profiles = profiles;
        this.redisTemplate = redisTemplate;
        this.allowManual = allowManual;
    }

    @Transactional
    public void updateLocation(UUID userId, double lat, double lng, LocationSource source) {
        if (lat < -90 || lat > 90 || lng < -180 || lng > 180) {
            throw new AssignmentValidationException("Invalid coordinates");
        }
        if (source == LocationSource.MANUAL && !allowManual) {
            throw new AssignmentValidationException("Manual location is disabled");
        }
        if (profiles.updateLocation(userId, lat, lng, source, OffsetDateTime.now()) == 0) {
            throw new AssignmentValidationException("Driver profile not found");
        }
    }

    @Transactional
    public void goOnline(UUID userId) {
        DriverProfile profile = profiles.findByUserId(userId)
                .orElseThrow(() -> new AssignmentValidationException("Driver profile not found"));
        if (!hasFreshLocation(profile)) {
            throw new AssignmentValidationException("Turn on location before going online");
        }
        if (profile.getStructuralState() == DriverStructuralState.OFFLINE
                || profile.getStructuralState() == DriverStructuralState.BREAK) {
            profile.setStructuralState(DriverStructuralState.AVAILABLE);
        }
    }

    @Transactional
    public void goOffline(UUID userId) {
        DriverProfile profile = profiles.findByUserId(userId)
                .orElseThrow(() -> new AssignmentValidationException("Driver profile not found"));
        profile.setStructuralState(DriverStructuralState.OFFLINE);
    }

    public boolean hasFreshLocation(DriverProfile profile) {
        if (profile.getCurrentLat() == null || profile.getCurrentLng() == null
                || profile.getLocationUpdatedAt() == null) {
            return false;
        }
        if (profile.getLocationSource() == LocationSource.MANUAL) {
            return allowManual;
        }
        return profile.getLocationUpdatedAt().isAfter(OffsetDateTime.now().minus(GPS_FRESHNESS));
    }

    public void persistLocation(String driverId, double lat, double lng) {
        if (redisTemplate == null) {
            return;
        }
        String payload = String.format("{\"lat\":%.6f,\"lng\":%.6f,\"ts\":%d}", lat, lng, System.currentTimeMillis());
        redisTemplate.opsForValue().set(KEY_PREFIX + driverId, payload, LOCATION_TTL);
    }
}
