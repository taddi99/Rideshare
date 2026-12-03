package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface RideshareDao {
  // ==========================================
  // USERS & EMAIL VERIFICATION
  // ==========================================
  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertUser(user: UserEntity): Long

  @Query("SELECT * FROM users WHERE email = :email LIMIT 1")
  suspend fun getUserByEmail(email: String): UserEntity?

  @Query("SELECT * FROM users WHERE id = :id LIMIT 1")
  suspend fun getUserById(id: Long): UserEntity?

  @Query("SELECT * FROM users WHERE id = :id LIMIT 1")
  fun observeUserById(id: Long): Flow<UserEntity?>

  @Query("SELECT * FROM users ORDER BY id ASC")
  fun observeAllUsers(): Flow<List<UserEntity>>

  @Query("SELECT COUNT(*) FROM users")
  suspend fun getUserCount(): Int

  @Query("UPDATE users SET is_email_verified = 1 WHERE id = :userId")
  suspend fun markUserEmailVerified(userId: Long)

  @Insert
  suspend fun insertEmailVerification(verification: EmailVerificationEntity): Long

  @Query(
    "SELECT * FROM email_verifications WHERE email = :email AND is_used = 0 AND expires_at > :now ORDER BY id DESC LIMIT 1"
  )
  suspend fun getActiveVerification(email: String, now: Long): EmailVerificationEntity?

  @Query("UPDATE email_verifications SET is_used = 1 WHERE id = :id")
  suspend fun markVerificationUsed(id: Long)

  @Transaction
  suspend fun completeEmailVerification(verificationId: Long, userId: Long) {
    markVerificationUsed(verificationId)
    markUserEmailVerified(userId)
  }

  // ==========================================
  // DRIVER PROFILES, VEHICLES & DOCUMENTS
  // ==========================================
  @Insert
  suspend fun insertDriverProfile(profile: DriverProfileEntity): Long

  @Update
  suspend fun updateDriverProfile(profile: DriverProfileEntity)

  @Query("SELECT * FROM driver_profiles WHERE user_id = :userId LIMIT 1")
  suspend fun getDriverProfileByUserId(userId: Long): DriverProfileEntity?

  @Query("SELECT * FROM driver_profiles WHERE user_id = :userId LIMIT 1")
  fun observeDriverProfileByUserId(userId: Long): Flow<DriverProfileEntity?>

  @Query("SELECT * FROM driver_profiles ORDER BY submitted_at DESC")
  fun observeAllDriverProfiles(): Flow<List<DriverProfileEntity>>

  @Insert
  suspend fun insertVehicle(vehicle: VehicleEntity): Long

  @Query("DELETE FROM vehicles WHERE driver_profile_id = :driverProfileId")
  suspend fun deleteVehiclesForDriver(driverProfileId: Long)

  @Query("SELECT * FROM vehicles")
  fun observeAllVehicles(): Flow<List<VehicleEntity>>

  @Insert
  suspend fun insertDriverDocuments(documents: List<DriverDocumentEntity>)

  @Query("DELETE FROM driver_documents WHERE driver_profile_id = :driverProfileId")
  suspend fun deleteDocumentsForDriver(driverProfileId: Long)

  @Query("SELECT * FROM driver_documents")
  fun observeAllDriverDocuments(): Flow<List<DriverDocumentEntity>>

  @Transaction
  suspend fun submitOrResubmitDriverOnboarding(
    existingProfileId: Long?,
    profile: DriverProfileEntity,
    vehicle: VehicleEntity,
    documents: List<DriverDocumentEntity>,
  ): Long {
    val profileId =
      if (existingProfileId == null) {
        insertDriverProfile(profile)
      } else {
        updateDriverProfile(profile.copy(id = existingProfileId))
        deleteVehiclesForDriver(existingProfileId)
        deleteDocumentsForDriver(existingProfileId)
        existingProfileId
      }
    insertVehicle(vehicle.copy(driverProfileId = profileId))
    if (documents.isNotEmpty()) {
      insertDriverDocuments(documents.map { it.copy(driverProfileId = profileId) })
    }
    return profileId
  }

  @Query(
    """
    UPDATE driver_profiles
    SET application_status = :status,
        review_notes = :reviewNotes,
        reviewed_at = :reviewedAt,
        reviewed_by = :reviewedBy
    WHERE id = :profileId
    """
  )
  suspend fun reviewDriverApplication(
    profileId: Long,
    status: String,
    reviewNotes: String?,
    reviewedAt: Long,
    reviewedBy: Long,
  )

  // ==========================================
  // SAVED LOCATIONS
  // ==========================================
  @Insert
  suspend fun insertSavedLocation(location: SavedLocationEntity): Long

  @Query("DELETE FROM saved_locations WHERE id = :id AND user_id = :userId")
  suspend fun deleteSavedLocation(id: Long, userId: Long)

  @Query("SELECT * FROM saved_locations WHERE user_id = :userId ORDER BY created_at DESC")
  fun observeSavedLocations(userId: Long): Flow<List<SavedLocationEntity>>

  // ==========================================
  // RIDES, BIDS & RATINGS
  // ==========================================
  @Insert
  suspend fun insertRide(ride: RideEntity): Long

  @Query("SELECT * FROM rides WHERE id = :rideId LIMIT 1")
  suspend fun getRideById(rideId: Long): RideEntity?

  @Query("SELECT * FROM rides ORDER BY created_at DESC")
  fun observeAllRides(): Flow<List<RideEntity>>

  @Query("UPDATE rides SET status = 'cancelled' WHERE id = :rideId AND rider_id = :riderId AND status = 'searching'")
  suspend fun cancelSearchingRide(rideId: Long, riderId: Long)

  @Insert
  suspend fun insertBid(bid: RideBidEntity): Long

  @Query("SELECT * FROM ride_bids WHERE id = :bidId AND ride_id = :rideId LIMIT 1")
  suspend fun getBidById(bidId: Long, rideId: Long): RideBidEntity?

  @Query("SELECT * FROM ride_bids ORDER BY created_at DESC")
  fun observeAllBids(): Flow<List<RideBidEntity>>

  @Query(
    """
    UPDATE rides
    SET driver_profile_id = :driverProfileId,
        final_agreed_fare = :agreedFare,
        boarding_pin = :boardingPin,
        status = 'accepted'
    WHERE id = :rideId
    """
  )
  suspend fun assignDriverToRide(
    rideId: Long,
    driverProfileId: Long,
    agreedFare: Double,
    boardingPin: String,
  )

  @Query("UPDATE ride_bids SET status = 'accepted' WHERE id = :bidId")
  suspend fun markBidAccepted(bidId: Long)

  @Query("UPDATE ride_bids SET status = 'rejected' WHERE ride_id = :rideId AND id != :acceptedBidId")
  suspend fun rejectOtherBids(rideId: Long, acceptedBidId: Long)

  @Transaction
  suspend fun acceptBidTransaction(
    rideId: Long,
    bidId: Long,
    driverProfileId: Long,
    agreedFare: Double,
    boardingPin: String,
  ) {
    assignDriverToRide(rideId, driverProfileId, agreedFare, boardingPin)
    markBidAccepted(bidId)
    rejectOtherBids(rideId, bidId)
  }

  @Query("UPDATE rides SET status = 'in_transit', started_at = :startedAt WHERE id = :rideId")
  suspend fun startTrip(rideId: Long, startedAt: Long)

  @Query("UPDATE rides SET status = 'completed', completed_at = :completedAt WHERE id = :rideId")
  suspend fun completeTrip(rideId: Long, completedAt: Long)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertRating(rating: RatingEntity): Long

  @Query("SELECT * FROM ratings ORDER BY created_at DESC")
  fun observeAllRatings(): Flow<List<RatingEntity>>
}
