package com.dispatchiq.backend.service;

import com.dispatchiq.backend.api.exception.AssignmentValidationException;
import com.dispatchiq.backend.entity.DriverProfile;
import com.dispatchiq.backend.entity.DriverStructuralState;
import com.dispatchiq.backend.entity.LocationSource;
import com.dispatchiq.backend.entity.User;
import com.dispatchiq.backend.repository.DriverProfileRepository;
import com.dispatchiq.backend.repository.UserRepository;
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
    private final UserRepository users;
    private final StringRedisTemplate redisTemplate;
    private final boolean allowManual;

    @Autowired
    public DriverLocationService(
            DriverProfileRepository profiles,
            UserRepository users,
            @Autowired(required = false) StringRedisTemplate redisTemplate,
            @Value("${dispatchiq.location.allow-manual:false}") boolean allowManual) {
        this.profiles = profiles;
        this.users = users;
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

        OffsetDateTime now = OffsetDateTime.now();
        int updated = profiles.updateLocation(userId, lat, lng, source, now);
        if (updated == 0) {
            DriverProfile created = getOrCreateProfile(userId);
            created.setCurrentLat(lat);
            created.setCurrentLng(lng);
            created.setLocationSource(source);
            created.setLocationUpdatedAt(now);
            profiles.save(created);
        }
    }

    @Transactional
    public void goOnline(UUID userId) {
        DriverProfile profile = getOrCreateProfile(userId);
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
        DriverProfile profile = getOrCreateProfile(userId);
        profile.setStructuralState(DriverStructuralState.OFFLINE);
    }

    private DriverProfile getOrCreateProfile(UUID userId) {
        return profiles.findByUserId(userId).orElseGet(() -> {
            User user = users.findById(userId)
                    .orElseThrow(() -> new AssignmentValidationException("User not found"));
            DriverProfile profile = new DriverProfile();
            profile.setUser(user);
            profile.setStructuralState(DriverStructuralState.AVAILABLE);
            profile.setCapacityCap(3);
            profile.setProximityRadiusMeters(5000);
            return profiles.save(profile);
        });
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