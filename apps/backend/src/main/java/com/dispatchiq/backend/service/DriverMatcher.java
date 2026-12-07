package com.dispatchiq.backend.service;

import com.dispatchiq.backend.entity.AssignmentStatus;
import com.dispatchiq.backend.entity.DriverProfile;
import com.dispatchiq.backend.entity.DriverStructuralState;
import com.dispatchiq.backend.repository.AssignmentRepository;
import com.dispatchiq.backend.repository.DriverProfileRepository;
import com.dispatchiq.backend.util.GeoUtils;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

@Component
@Transactional(readOnly = true)
public class DriverMatcher {

    private static final double MAX_SEARCH_METERS = 10_000;
    private static final double EARTH_RADIUS_METERS = 6_371_000;
    public static final List<AssignmentStatus> MATCHING_LOAD =
            List.of(AssignmentStatus.ASSIGNED, AssignmentStatus.ACCEPTED, AssignmentStatus.IN_TRANSIT);
    public static final List<AssignmentStatus> ACCEPT_LOAD =
            List.of(AssignmentStatus.ACCEPTED, AssignmentStatus.IN_TRANSIT);

    private final DriverProfileRepository profiles;
    private final AssignmentRepository assignments;
    private final DriverLocationService locations;

    public DriverMatcher(
            DriverProfileRepository profiles,
            AssignmentRepository assignments,
            DriverLocationService locations) {
        this.profiles = profiles;
        this.assignments = assignments;
        this.locations = locations;
    }

    /** Eligible drivers near the pickup, nearest first. */
    public List<DriverProfile> findEligible(double pickupLat, double pickupLng) {
        if (!Double.isFinite(pickupLat) || !Double.isFinite(pickupLng)
                || pickupLat < -90 || pickupLat > 90 || pickupLng < -180 || pickupLng > 180) {
            throw new IllegalArgumentException("Invalid pickup coordinates");
        }

        double angularRadius = MAX_SEARCH_METERS / EARTH_RADIUS_METERS;
        double dLat = Math.toDegrees(angularRadius);
        double minLat = Math.max(-90, pickupLat - dLat);
        double maxLat = Math.min(90, pickupLat + dLat);

        List<DriverProfile> candidates;
        if (minLat == -90 || maxLat == 90) {
            candidates = profiles.findInBoundingBox(minLat, maxLat, -180, 180);
        } else {
            double dLng = Math.toDegrees(Math.asin(
                    Math.sin(angularRadius) / Math.cos(Math.toRadians(pickupLat))));
            candidates = findLongitudeCandidates(
                    minLat, maxLat, pickupLng - dLng, pickupLng + dLng);
        }

        return candidates.stream()
                .filter(p -> distance(p, pickupLat, pickupLng) <= MAX_SEARCH_METERS)
                .filter(p -> rejectionReason(p, pickupLat, pickupLng, MATCHING_LOAD).isEmpty())
                .sorted(Comparator.comparingDouble(p -> distance(p, pickupLat, pickupLng)))
                .toList();
    }

    /** Empty = eligible. Otherwise the reason, ready to use as an error message. */
    public Optional<String> rejectionReason(
            DriverProfile profile,
            double pickupLat,
            double pickupLng,
            Collection<AssignmentStatus> loadStatuses) {
        if (profile.getStructuralState() == DriverStructuralState.OFFLINE
                || profile.getStructuralState() == DriverStructuralState.BREAK) {
            return Optional.of("Driver is not available: " + profile.getStructuralState());
        }

        if (!locations.hasFreshLocation(profile)) {
            return Optional.of("Driver location is missing or out of date");
        }

        double meters = distance(profile, pickupLat, pickupLng);
        if (meters > profile.getProximityRadiusMeters()) {
            return Optional.of(String.format("Driver too far from pickup (%.0fm > %dm)",
                    meters, profile.getProximityRadiusMeters()));
        }

        long load = assignments.countByDriverIdAndStatusIn(profile.getUser().getId(), loadStatuses);
        if (load >= profile.getCapacityCap()) {
            return Optional.of("Driver is at capacity");
        }

        return Optional.empty();
    }

    private List<DriverProfile> findLongitudeCandidates(
            double minLat, double maxLat, double minLng, double maxLng) {
        if (minLng < -180) {
            List<DriverProfile> candidates = new ArrayList<>(
                    profiles.findInBoundingBox(minLat, maxLat, minLng + 360, 180));
            candidates.addAll(profiles.findInBoundingBox(minLat, maxLat, -180, maxLng));
            return candidates;
        }
        if (maxLng > 180) {
            List<DriverProfile> candidates = new ArrayList<>(
                    profiles.findInBoundingBox(minLat, maxLat, minLng, 180));
            candidates.addAll(profiles.findInBoundingBox(minLat, maxLat, -180, maxLng - 360));
            return candidates;
        }
        return profiles.findInBoundingBox(minLat, maxLat, minLng, maxLng);
    }

    private double distance(DriverProfile profile, double lat, double lng) {
        return GeoUtils.haversineMeters(profile.getCurrentLat(), profile.getCurrentLng(), lat, lng);
    }
}
