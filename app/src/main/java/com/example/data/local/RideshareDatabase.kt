package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.example.data.security.SecurityUtils

@Database(
  entities =
    [
      UserEntity::class,
      EmailVerificationEntity::class,
      DriverProfileEntity::class,
      VehicleEntity::class,
      DriverDocumentEntity::class,
      SavedLocationEntity::class,
      RideEntity::class,
      RideBidEntity::class,
      RatingEntity::class,
    ],
  version = 1,
  exportSchema = false,
)
abstract class RideshareDatabase : RoomDatabase() {
  abstract fun dao(): RideshareDao

  companion object {
    @Volatile private var INSTANCE: RideshareDatabase? = null

    fun getInstance(context: Context): RideshareDatabase {
      return INSTANCE
        ?: synchronized(this) {
          val instance =
            Room.databaseBuilder(
                context.applicationContext,
                RideshareDatabase::class.java,
                "rideshare.db",
              )
              .fallbackToDestructiveMigration(dropAllTables = true)
              .build()
          INSTANCE = instance
          instance
        }
    }

    suspend fun seedIfEmpty(db: RideshareDatabase) {
      val dao = db.dao()
      if (dao.getUserCount() > 0) return

      val now = System.currentTimeMillis()
      val defaultPasswordHash = SecurityUtils.hashSecret("Rideshare2026!")

      // 1. Admin Account
      val adminId =
        dao.insertUser(
          UserEntity(
            fullName = "Platform Admin",
            email = "admin@rideshare.app",
            phone = "+263 77 100 0001",
            passwordHash = defaultPasswordHash,
            role = "admin",
            isEmailVerified = true,
            createdAt = now - 86_400_000L * 14,
          )
        )

      // 2. Verified Rider Account
      val riderId =
        dao.insertUser(
          UserEntity(
            fullName = "Tadiwa Chirinda",
            email = "tadiwa.rider@rideshare.app",
            phone = "+263 77 234 8910",
            passwordHash = defaultPasswordHash,
            role = "rider",
            isEmailVerified = true,
            createdAt = now - 86_400_000L * 10,
          )
        )

      // 3. Approved Driver #1 (Michael K.)
      val michaelUserId =
        dao.insertUser(
          UserEntity(
            fullName = "Michael K.",
            email = "michael.driver@rideshare.app",
            phone = "+263 77 451 9920",
            passwordHash = defaultPasswordHash,
            role = "driver",
            isEmailVerified = true,
            createdAt = now - 86_400_000L * 12,
          )
        )

      val michaelProfileId =
        dao.insertDriverProfile(
          DriverProfileEntity(
            userId = michaelUserId,
            physicalAddress = "14 Borrowdale Rd, Harare",
            emergencyContactName = "Grace K.",
            emergencyContactPhone = "+263 77 451 9921",
            idType = "national_id",
            idNumber = "63-204118-K19",
            licenseNumber = "DL-ZW-88412",
            applicationStatus = "approved",
            reviewNotes = "All identity and vehicle inspection documents verified.",
            submittedAt = now - 86_400_000L * 11,
            reviewedAt = now - 86_400_000L * 10,
            reviewedBy = adminId,
          )
        )

      dao.insertVehicle(
        VehicleEntity(
          driverProfileId = michaelProfileId,
          make = "Honda",
          model = "Fit",
          productionYear = 2019,
          color = "Silver",
          seatingCapacity = 4,
          licensePlate = "AFG-8812",
        )
      )

      dao.insertDriverDocuments(
        listOf(
          DriverDocumentEntity(
            driverProfileId = michaelProfileId,
            documentType = "identity_photo",
            fileUrl = "sample://national_id_michael.jpg",
          ),
          DriverDocumentEntity(
            driverProfileId = michaelProfileId,
            documentType = "drivers_license_front",
            fileUrl = "sample://license_front_michael.jpg",
          ),
          DriverDocumentEntity(
            driverProfileId = michaelProfileId,
            documentType = "vehicle_logbook",
            fileUrl = "sample://logbook_afg8812.pdf",
          ),
          DriverDocumentEntity(
            driverProfileId = michaelProfileId,
            documentType = "vehicle_insurance",
            fileUrl = "sample://insurance_afg8812.pdf",
          ),
        )
      )

      // 4. Approved Driver #2 (Tariro M.) for multi-bid competition
      val tariroUserId =
        dao.insertUser(
          UserEntity(
            fullName = "Tariro M.",
            email = "tariro.driver@rideshare.app",
            phone = "+263 77 812 3304",
            passwordHash = defaultPasswordHash,
            role = "driver",
            isEmailVerified = true,
            createdAt = now - 86_400_000L * 9,
          )
        )

      val tariroProfileId =
        dao.insertDriverProfile(
          DriverProfileEntity(
            userId = tariroUserId,
            physicalAddress = "88 Josiah Tongogara Ave, Harare",
            emergencyContactName = "Farai M.",
            emergencyContactPhone = "+263 77 812 3305",
            idType = "national_id",
            idNumber = "63-188420-M22",
            licenseNumber = "DL-ZW-77301",
            applicationStatus = "approved",
            reviewNotes = "Verified and active.",
            submittedAt = now - 86_400_000L * 8,
            reviewedAt = now - 86_400_000L * 7,
            reviewedBy = adminId,
          )
        )

      dao.insertVehicle(
        VehicleEntity(
          driverProfileId = tariroProfileId,
          make = "Toyota",
          model = "Aqua",
          productionYear = 2020,
          color = "Pearl White",
          seatingCapacity = 4,
          licensePlate = "AFK-3109",
        )
      )

      // 5. Pending Driver Application (Jane Doe — for Admin Review)
      val janeUserId =
        dao.insertUser(
          UserEntity(
            fullName = "Jane Doe",
            email = "jane.driver@rideshare.app",
            phone = "+263 71 609 4412",
            passwordHash = defaultPasswordHash,
            role = "driver",
            isEmailVerified = true,
            createdAt = now - 3_600_000L * 2,
          )
        )

      val janeProfileId =
        dao.insertDriverProfile(
          DriverProfileEntity(
            userId = janeUserId,
            physicalAddress = "27 Lomagundi Rd, Avondale, Harare",
            emergencyContactName = "David Doe",
            emergencyContactPhone = "+263 71 609 4413",
            idType = "national_id",
            idNumber = "63-199281-Z45",
            licenseNumber = "DL-ZW-91044",
            applicationStatus = "pending",
            submittedAt = now - 600_000L,
          )
        )

      dao.insertVehicle(
        VehicleEntity(
          driverProfileId = janeProfileId,
          make = "Toyota",
          model = "Vitz",
          productionYear = 2018,
          color = "Midnight Blue",
          seatingCapacity = 4,
          licensePlate = "AGE-4921",
        )
      )

      dao.insertDriverDocuments(
        listOf(
          DriverDocumentEntity(
            driverProfileId = janeProfileId,
            documentType = "identity_photo",
            fileUrl = "sample://national_id_jane.jpg",
          ),
          DriverDocumentEntity(
            driverProfileId = janeProfileId,
            documentType = "drivers_license_front",
            fileUrl = "sample://license_front_jane.jpg",
          ),
          DriverDocumentEntity(
            driverProfileId = janeProfileId,
            documentType = "vehicle_logbook",
            fileUrl = "sample://logbook_age4921.pdf",
          ),
        )
      )

      // 6. Saved Locations for Rider
      dao.insertSavedLocation(
        SavedLocationEntity(
          userId = riderId,
          label = "Home",
          address = "19 Baines Ave, Avenues, Harare",
          latitude = -17.8195,
          longitude = 31.0456,
        )
      )
      dao.insertSavedLocation(
        SavedLocationEntity(
          userId = riderId,
          label = "Work",
          address = "Samora Machel Ave, CBD, Harare",
          latitude = -17.8292,
          longitude = 31.0522,
        )
      )
      dao.insertSavedLocation(
        SavedLocationEntity(
          userId = riderId,
          label = "Avondale",
          address = "Avondale Shopping Centre, Harare",
          latitude = -17.8012,
          longitude = 31.0365,
        )
      )

      // 7. Completed + Rated historical ride (gives Michael K. a real 4.9/5 rating)
      val pastRideId =
        dao.insertRide(
          RideEntity(
            riderId = riderId,
            driverProfileId = michaelProfileId,
            pickupAddress = "19 Baines Ave, Harare",
            dropoffAddress = "Borrowdale Sam Levy's Village",
            proposedFare = 7.50,
            finalAgreedFare = 7.50,
            boardingPin = "4192",
            status = "completed",
            createdAt = now - 86_400_000L * 2,
            startedAt = now - 86_400_000L * 2 + 300_000L,
            completedAt = now - 86_400_000L * 2 + 1_500_000L,
          )
        )

      dao.insertRating(
        RatingEntity(
          rideId = pastRideId,
          riderId = riderId,
          driverProfileId = michaelProfileId,
          ratingScore = 5,
          feedbackText = "Punctual pickup and spotless car.",
        )
      )

      // 8. Live Searching Ride with Incoming Driver Bids (for immediate bidding UX)
      val activeRideId =
        dao.insertRide(
          RideEntity(
            riderId = riderId,
            pickupAddress = "Samora Machel Ave, Harare",
            dropoffAddress = "Avondale Shopping Centre",
            proposedFare = 5.00,
            status = "searching",
            createdAt = now - 180_000L,
          )
        )

      dao.insertBid(
        RideBidEntity(
          rideId = activeRideId,
          driverProfileId = michaelProfileId,
          bidAmount = 5.00,
          notes = "2 mins away, ready to pick up.",
          status = "pending",
          createdAt = now - 120_000L,
        )
      )

      dao.insertBid(
        RideBidEntity(
          rideId = activeRideId,
          driverProfileId = tariroProfileId,
          bidAmount = 6.00,
          notes = "AC on, slight traffic on King George Rd.",
          status = "pending",
          createdAt = now - 60_000L,
        )
      )
    }
  }
}
