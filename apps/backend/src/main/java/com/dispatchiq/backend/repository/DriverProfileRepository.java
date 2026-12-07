package com.dispatchiq.backend.repository;

import com.dispatchiq.backend.entity.DriverProfile;
import com.dispatchiq.backend.entity.LocationSource;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface DriverProfileRepository extends JpaRepository<DriverProfile, UUID> {

    Optional<DriverProfile> findByUserId(UUID userId);

    @Modifying
    @Query("""
        update DriverProfile p
        set p.currentLat = :lat, p.currentLng = :lng,
            p.locationSource = :src, p.locationUpdatedAt = :at
        where p.user.id = :userId
        """)
    int updateLocation(UUID userId, double lat, double lng, LocationSource src, OffsetDateTime at);

    @Query(value = """
        select * from driver_profiles
        where structural_state in ('AVAILABLE', 'ON_DELIVERY')
          and current_lat between :minLat and :maxLat
          and current_lng between :minLng and :maxLng
        """, nativeQuery = true)
    List<DriverProfile> findInBoundingBox(double minLat, double maxLat, double minLng, double maxLng);
}