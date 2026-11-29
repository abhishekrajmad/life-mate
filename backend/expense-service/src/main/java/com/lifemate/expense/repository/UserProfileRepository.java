package com.lifemate.expense.repository;

import com.lifemate.expense.entity.UserProfile;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface UserProfileRepository extends JpaRepository<UserProfile, String> {

    @Modifying(flushAutomatically = true)
    @Query(value = "INSERT INTO user_profiles (user_id) VALUES (:userId) " +
            "ON CONFLICT (user_id) DO NOTHING", nativeQuery = true)
    void insertIfMissing(@Param("userId") String userId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT profile FROM UserProfile profile WHERE profile.userId = :userId")
    Optional<UserProfile> findByUserIdForUpdate(@Param("userId") String userId);
}
