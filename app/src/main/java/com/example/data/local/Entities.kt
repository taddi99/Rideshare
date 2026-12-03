package com.example.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
  tableName = "users",
  indices = [Index(value = ["email"], unique = true)],
)
data class UserEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  @ColumnInfo(name = "full_name") val fullName: String,
  val email: String,
  val phone: String,
  @ColumnInfo(name = "password_hash") val passwordHash: String,
  val role: String = "rider",
  @ColumnInfo(name = "is_email_verified") val isEmailVerified: Boolean = false,
  @ColumnInfo(name = "created_at") val createdAt: Long = System.currentTimeMillis(),
)

@Entity(
  tableName = "email_verifications",
  foreignKeys =
    [
      ForeignKey(
        entity = UserEntity::class,
        parentColumns = ["id"],
        childColumns = ["user_id"],
        onDelete = ForeignKey.CASCADE,
      )
    ],
  indices = [Index(value = ["user_id"]), Index(value = ["email"])],
)
data class EmailVerificationEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  @ColumnInfo(name = "user_id") val userId: Long,
  val email: String,
  @ColumnInfo(name = "code_hash") val codeHash: String,
  @ColumnInfo(name = "expires_at") val expiresAt: Long,
  @ColumnInfo(name = "is_used") val isUsed: Boolean = false,
  @ColumnInfo(name = "created_at") val createdAt: Long = System.currentTimeMillis(),
)

@Entity(
  tableName = "driver_profiles",
  foreignKeys =
    [
      ForeignKey(
        entity = UserEntity::class,
        parentColumns = ["id"],
        childColumns = ["user_id"],
        onDelete = ForeignKey.CASCADE,
      ),
      ForeignKey(
        entity = UserEntity::class,
        parentColumns = ["id"],
        childColumns = ["reviewed_by"],
        onDelete = ForeignKey.SET_NULL,
      ),
    ],
  indices = [Index(value = ["user_id"], unique = true), Index(value = ["reviewed_by"])],
)
data class DriverProfileEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  @ColumnInfo(name = "user_id") val userId: Long,
  @ColumnInfo(name = "physical_address") val physicalAddress: String,
  @ColumnInfo(name = "emergency_contact_name") val emergencyContactName: String,
  @ColumnInfo(name = "emergency_contact_phone") val emergencyContactPhone: String,
  @ColumnInfo(name = "id_type") val idType: String,
  @ColumnInfo(name = "id_number") val idNumber: String,
  @ColumnInfo(name = "license_number") val licenseNumber: String,
  @ColumnInfo(name = "application_status") val applicationStatus: String = "pending",
  @ColumnInfo(name = "review_notes") val reviewNotes: String? = null,
  @ColumnInfo(name = "submitted_at") val submittedAt: Long = System.currentTimeMillis(),
  @ColumnInfo(name = "reviewed_at") val reviewedAt: Long? = null,
  @ColumnInfo(name = "reviewed_by") val reviewedBy: Long? = null,
)

@Entity(
  tableName = "vehicles",
  foreignKeys =
    [
      ForeignKey(
        entity = DriverProfileEntity::class,
        parentColumns = ["id"],
        childColumns = ["driver_profile_id"],
        onDelete = ForeignKey.CASCADE,
      )
    ],
  indices =
    [
      Index(value = ["driver_profile_id"], unique = true),
      Index(value = ["license_plate"], unique = true),
    ],
)
data class VehicleEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  @ColumnInfo(name = "driver_profile_id") val driverProfileId: Long,
  val make: String,
  val model: String,
  @ColumnInfo(name = "production_year") val productionYear: Int,
  val color: String,
  @ColumnInfo(name = "seating_capacity") val seatingCapacity: Int,
  @ColumnInfo(name = "license_plate") val licensePlate: String,
)

@Entity(
  tableName = "driver_documents",
  foreignKeys =
    [
      ForeignKey(
        entity = DriverProfileEntity::class,
        parentColumns = ["id"],
        childColumns = ["driver_profile_id"],
        onDelete = ForeignKey.CASCADE,
      )
    ],
  indices = [Index(value = ["driver_profile_id"])],
)
data class DriverDocumentEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  @ColumnInfo(name = "driver_profile_id") val driverProfileId: Long,
  @ColumnInfo(name = "document_type") val documentType: String,
  @ColumnInfo(name = "file_url") val fileUrl: String,
  @ColumnInfo(name = "uploaded_at") val uploadedAt: Long = System.currentTimeMillis(),
)

@Entity(
  tableName = "saved_locations",
  foreignKeys =
    [
      ForeignKey(
        entity = UserEntity::class,
        parentColumns = ["id"],
        childColumns = ["user_id"],
        onDelete = ForeignKey.CASCADE,
      )
    ],
  indices = [Index(value = ["user_id"])],
)
data class SavedLocationEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  @ColumnInfo(name = "user_id") val userId: Long,
  val label: String,
  val address: String,
  val latitude: Double? = null,
  val longitude: Double? = null,
  @ColumnInfo(name = "created_at") val createdAt: Long = System.currentTimeMillis(),
)

@Entity(
  tableName = "rides",
  foreignKeys =
    [
      ForeignKey(
        entity = UserEntity::class,
        parentColumns = ["id"],
        childColumns = ["rider_id"],
        onDelete = ForeignKey.CASCADE,
      ),
      ForeignKey(
        entity = DriverProfileEntity::class,
        parentColumns = ["id"],
        childColumns = ["driver_profile_id"],
        onDelete = ForeignKey.SET_NULL,
      ),
    ],
  indices = [Index(value = ["rider_id"]), Index(value = ["driver_profile_id"])],
)
data class RideEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  @ColumnInfo(name = "rider_id") val riderId: Long,
  @ColumnInfo(name = "driver_profile_id") val driverProfileId: Long? = null,
  @ColumnInfo(name = "pickup_address") val pickupAddress: String,
  @ColumnInfo(name = "dropoff_address") val dropoffAddress: String,
  @ColumnInfo(name = "pickup_lat") val pickupLat: Double? = null,
  @ColumnInfo(name = "pickup_lng") val pickupLng: Double? = null,
  @ColumnInfo(name = "dropoff_lat") val dropoffLat: Double? = null,
  @ColumnInfo(name = "dropoff_lng") val dropoffLng: Double? = null,
  @ColumnInfo(name = "proposed_fare") val proposedFare: Double,
  @ColumnInfo(name = "final_agreed_fare") val finalAgreedFare: Double? = null,
  @ColumnInfo(name = "boarding_pin") val boardingPin: String? = null,
  val status: String = "searching",
  @ColumnInfo(name = "created_at") val createdAt: Long = System.currentTimeMillis(),
  @ColumnInfo(name = "started_at") val startedAt: Long? = null,
  @ColumnInfo(name = "completed_at") val completedAt: Long? = null,
)

@Entity(
  tableName = "ride_bids",
  foreignKeys =
    [
      ForeignKey(
        entity = RideEntity::class,
        parentColumns = ["id"],
        childColumns = ["ride_id"],
        onDelete = ForeignKey.CASCADE,
      ),
      ForeignKey(
        entity = DriverProfileEntity::class,
        parentColumns = ["id"],
        childColumns = ["driver_profile_id"],
        onDelete = ForeignKey.CASCADE,
      ),
    ],
  indices = [Index(value = ["ride_id"]), Index(value = ["driver_profile_id"])],
)
data class RideBidEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  @ColumnInfo(name = "ride_id") val rideId: Long,
  @ColumnInfo(name = "driver_profile_id") val driverProfileId: Long,
  @ColumnInfo(name = "bid_amount") val bidAmount: Double,
  val notes: String? = null,
  val status: String = "pending",
  @ColumnInfo(name = "created_at") val createdAt: Long = System.currentTimeMillis(),
)

@Entity(
  tableName = "ratings",
  foreignKeys =
    [
      ForeignKey(
        entity = RideEntity::class,
        parentColumns = ["id"],
        childColumns = ["ride_id"],
        onDelete = ForeignKey.CASCADE,
      ),
      ForeignKey(
        entity = UserEntity::class,
        parentColumns = ["id"],
        childColumns = ["rider_id"],
        onDelete = ForeignKey.CASCADE,
      ),
      ForeignKey(
        entity = DriverProfileEntity::class,
        parentColumns = ["id"],
        childColumns = ["driver_profile_id"],
        onDelete = ForeignKey.CASCADE,
      ),
    ],
  indices =
    [
      Index(value = ["ride_id"], unique = true),
      Index(value = ["rider_id"]),
      Index(value = ["driver_profile_id"]),
    ],
)
data class RatingEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  @ColumnInfo(name = "ride_id") val rideId: Long,
  @ColumnInfo(name = "rider_id") val riderId: Long,
  @ColumnInfo(name = "driver_profile_id") val driverProfileId: Long,
  @ColumnInfo(name = "rating_score") val ratingScore: Int,
  @ColumnInfo(name = "feedback_text") val feedbackText: String? = null,
  @ColumnInfo(name = "created_at") val createdAt: Long = System.currentTimeMillis(),
)
