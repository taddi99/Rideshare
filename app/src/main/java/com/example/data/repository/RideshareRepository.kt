package com.example.data.repository

import android.content.Context
import com.example.data.local.DriverDocumentEntity
import com.example.data.local.DriverProfileEntity
import com.example.data.local.EmailVerificationEntity
import com.example.data.local.RatingEntity
import com.example.data.local.RideBidEntity
import com.example.data.local.RideEntity
import com.example.data.local.RideshareDatabase
import com.example.data.local.SavedLocationEntity
import com.example.data.local.UserEntity
import com.example.data.local.VehicleEntity
import com.example.data.model.ApplicationStatus
import com.example.data.model.DocumentType
import com.example.data.model.IdType
import com.example.data.model.RideStatus
import com.example.data.model.UserRole
import com.example.data.security.SecurityUtils
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.update

data class SimulatedEmail(
  val id: Long,
  val recipient: String,
  val subject: String,
  val code: String,
  val bodyPreview: String,
  val sentAt: Long,
  val isRead: Boolean = false,
)

data class DriverApplicationDetails(
  val profile: DriverProfileEntity,
  val user: UserEntity,
  val vehicle: VehicleEntity?,
  val documents: List<DriverDocumentEntity>,
  val averageRating: Double,
  val completedTrips: Int,
)

data class RideBidDetails(
  val bid: RideBidEntity,
  val driverProfile: DriverProfileEntity,
  val driverUser: UserEntity,
  val vehicle: VehicleEntity?,
  val averageRating: Double,
  val completedTrips: Int,
)

data class RideDetails(
  val ride: RideEntity,
  val rider: UserEntity,
  val driverUser: UserEntity?,
  val driverProfile: DriverProfileEntity?,
  val vehicle: VehicleEntity?,
  val bids: List<RideBidDetails>,
  val rating: RatingEntity?,
)

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class RideshareRepository(context: Context) {
  private val db = RideshareDatabase.getInstance(context)
  private val dao = db.dao()
  private val prefs = context.getSharedPreferences("rideshare_session", Context.MODE_PRIVATE)

  private val _currentUserId = MutableStateFlow<Long?>(loadPersistedUserId())
  val currentUserId: StateFlow<Long?> = _currentUserId.asStateFlow()

  private val _emailInbox = MutableStateFlow<List<SimulatedEmail>>(emptyList())
  val emailInbox: StateFlow<List<SimulatedEmail>> = _emailInbox.asStateFlow()

  private fun loadPersistedUserId(): Long? {
    val id = prefs.getLong("user_id", -1L)
    return if (id > 0L) id else null
  }

  private fun persistUserId(userId: Long?) {
    if (userId == null) {
      prefs.edit().remove("user_id").apply()
    } else {
      prefs.edit().putLong("user_id", userId).apply()
    }
    _currentUserId.value = userId
  }

  suspend fun initialize() {
    RideshareDatabase.seedIfEmpty(db)
    val persistedId = _currentUserId.value
    if (persistedId == null || dao.getUserById(persistedId) == null) {
      // Default to the seeded verified rider for immediate usability, while Auth & OTP remains accessible
      val rider = dao.getUserByEmail("tadiwa.rider@rideshare.app")
      if (rider != null) {
        persistUserId(rider.id)
      }
    }
  }

  val currentUser: Flow<UserEntity?> =
    _currentUserId.flatMapLatest { id ->
      if (id == null) flowOf(null) else dao.observeUserById(id)
    }

  val allUsers: Flow<List<UserEntity>> = dao.observeAllUsers()

  val savedLocations: Flow<List<SavedLocationEntity>> =
    _currentUserId.flatMapLatest { id ->
      if (id == null) flowOf(emptyList()) else dao.observeSavedLocations(id)
    }

  val currentDriverProfile: Flow<DriverProfileEntity?> =
    _currentUserId.flatMapLatest { id ->
      if (id == null) flowOf(null) else dao.observeDriverProfileByUserId(id)
    }

  val allDriverApplications: Flow<List<DriverApplicationDetails>> =
    combine(
      dao.observeAllDriverProfiles(),
      dao.observeAllUsers(),
      dao.observeAllVehicles(),
      dao.observeAllDriverDocuments(),
      combine(dao.observeAllRatings(), dao.observeAllRides()) { ratings, rides -> ratings to rides },
    ) { profiles, users, vehicles, docs, (ratings, rides) ->
      val usersById = users.associateBy { it.id }
      val vehiclesByProfile = vehicles.associateBy { it.driverProfileId }
      val docsByProfile = docs.groupBy { it.driverProfileId }
      val ratingsByProfile = ratings.groupBy { it.driverProfileId }
      val completedByProfile =
        rides.filter { it.status == RideStatus.COMPLETED.dbValue && it.driverProfileId != null }
          .groupBy { it.driverProfileId!! }

      profiles.mapNotNull { profile ->
        val user = usersById[profile.userId] ?: return@mapNotNull null
        val driverRatings = ratingsByProfile[profile.id].orEmpty()
        val avg =
          if (driverRatings.isEmpty()) 5.0
          else driverRatings.map { it.ratingScore }.average()
        DriverApplicationDetails(
          profile = profile,
          user = user,
          vehicle = vehiclesByProfile[profile.id],
          documents = docsByProfile[profile.id].orEmpty(),
          averageRating = avg,
          completedTrips = completedByProfile[profile.id]?.size ?: 0,
        )
      }
    }

  val allRideDetails: Flow<List<RideDetails>> =
    combine(
      dao.observeAllRides(),
      dao.observeAllBids(),
      allDriverApplications,
      dao.observeAllUsers(),
      dao.observeAllRatings(),
    ) { rides, bids, driverApps, users, ratings ->
      val usersById = users.associateBy { it.id }
      val appsById = driverApps.associateBy { it.profile.id }
      val bidsByRide = bids.groupBy { it.rideId }
      val ratingsByRide = ratings.associateBy { it.rideId }

      rides.mapNotNull { ride ->
        val rider = usersById[ride.riderId] ?: return@mapNotNull null
        val assignedApp = ride.driverProfileId?.let { appsById[it] }
        val rideBidDetails =
          bidsByRide[ride.id].orEmpty().mapNotNull { bid ->
            val app = appsById[bid.driverProfileId] ?: return@mapNotNull null
            RideBidDetails(
              bid = bid,
              driverProfile = app.profile,
              driverUser = app.user,
              vehicle = app.vehicle,
              averageRating = app.averageRating,
              completedTrips = app.completedTrips,
            )
          }
        RideDetails(
          ride = ride,
          rider = rider,
          driverUser = assignedApp?.user,
          driverProfile = assignedApp?.profile,
          vehicle = assignedApp?.vehicle,
          bids = rideBidDetails,
          rating = ratingsByRide[ride.id],
        )
      }
    }

  // ==========================================
  // 1. AUTH & EMAIL OTP VERIFICATION
  // ==========================================

  suspend fun registerUser(
    fullName: String,
    email: String,
    phone: String,
    password: String,
    role: UserRole,
  ): Result<String> {
    val cleanName = fullName.trim()
    val cleanEmail = email.trim().lowercase()
    val cleanPhone = phone.trim()

    if (cleanName.length < 2) return Result.failure(IllegalArgumentException("Enter your full name."))
    if (!SecurityUtils.isValidEmail(cleanEmail)) {
      return Result.failure(IllegalArgumentException("Enter a valid email address."))
    }
    if (cleanPhone.length < 7) {
      return Result.failure(IllegalArgumentException("Enter a valid phone number."))
    }
    if (password.length < 6) {
      return Result.failure(IllegalArgumentException("Password must be at least 6 characters."))
    }
    if (dao.getUserByEmail(cleanEmail) != null) {
      return Result.failure(IllegalArgumentException("An account with this email already exists."))
    }

    val assignedRole = if (role == UserRole.DRIVER) UserRole.DRIVER else UserRole.RIDER
    val userId =
      dao.insertUser(
        UserEntity(
          fullName = cleanName,
          email = cleanEmail,
          phone = cleanPhone,
          passwordHash = SecurityUtils.hashSecret(password),
          role = assignedRole.dbValue,
          isEmailVerified = false,
        )
      )

    dispatchVerificationCode(userId, cleanEmail, cleanName)
    return Result.success("Account created! Check the Verification Inbox for your 6-digit code.")
  }

  suspend fun resendVerificationCode(email: String): Result<String> {
    val cleanEmail = email.trim().lowercase()
    val user =
      dao.getUserByEmail(cleanEmail)
        ?: return Result.failure(IllegalArgumentException("No account found for $cleanEmail."))
    if (user.isEmailVerified) {
      return Result.failure(IllegalStateException("Email is already verified. You can log in."))
    }
    dispatchVerificationCode(user.id, cleanEmail, user.fullName)
    return Result.success("A new 6-digit verification code was sent to $cleanEmail.")
  }

  private suspend fun dispatchVerificationCode(userId: Long, email: String, name: String) {
    val code = SecurityUtils.generateSixDigitOtp()
    val codeHash = SecurityUtils.hashSecret(code)
    val now = System.currentTimeMillis()
    val expiresAt = now + 15 * 60 * 1000L

    dao.insertEmailVerification(
      EmailVerificationEntity(
        userId = userId,
        email = email,
        codeHash = codeHash,
        expiresAt = expiresAt,
      )
    )

    val simulated =
      SimulatedEmail(
        id = now,
        recipient = email,
        subject = "Verify your Rideshare account",
        code = code,
        bodyPreview =
          "Hi $name, welcome to Rideshare. Your 6-digit verification code is $code (expires in 15 minutes).",
        sentAt = now,
      )
    _emailInbox.update { current -> listOf(simulated) + current.take(9) }
  }

  fun markAllEmailsRead() {
    _emailInbox.update { list -> list.map { it.copy(isRead = true) } }
  }

  suspend fun verifyEmailCode(email: String, code: String): Result<UserEntity> {
    val cleanEmail = email.trim().lowercase()
    val cleanCode = code.trim()
    if (cleanCode.length != 6 || cleanCode.any { !it.isDigit() }) {
      return Result.failure(IllegalArgumentException("Enter the 6-digit numeric verification code."))
    }

    val record =
      dao.getActiveVerification(cleanEmail, System.currentTimeMillis())
        ?: return Result.failure(
          IllegalArgumentException("Verification code is expired or not found.")
        )

    if (!SecurityUtils.verifySecret(cleanCode, record.codeHash)) {
      return Result.failure(IllegalArgumentException("Incorrect verification code."))
    }

    dao.completeEmailVerification(record.id, record.userId)
    val user =
      dao.getUserById(record.userId)
        ?: return Result.failure(IllegalStateException("User not found."))
    persistUserId(user.id)
    return Result.success(user)
  }

  suspend fun login(email: String, password: String): Result<UserEntity> {
    val cleanEmail = email.trim().lowercase()
    val user =
      dao.getUserByEmail(cleanEmail)
        ?: return Result.failure(IllegalArgumentException("Invalid email or password."))

    if (!SecurityUtils.verifySecret(password, user.passwordHash)) {
      return Result.failure(IllegalArgumentException("Invalid email or password."))
    }
    if (!user.isEmailVerified) {
      return Result.failure(
        IllegalStateException("Please verify your email address with your 6-digit OTP first.")
      )
    }

    persistUserId(user.id)
    return Result.success(user)
  }

  suspend fun quickSwitchUser(userId: Long): Result<UserEntity> {
    val user =
      dao.getUserById(userId)
        ?: return Result.failure(IllegalArgumentException("User account not found."))
    persistUserId(user.id)
    return Result.success(user)
  }

  fun logout() {
    persistUserId(null)
  }

  // ==========================================
  // 2. DRIVER ONBOARDING
  // ==========================================

  suspend fun submitDriverOnboarding(
    physicalAddress: String,
    emergencyContactName: String,
    emergencyContactPhone: String,
    idType: IdType,
    idNumber: String,
    licenseNumber: String,
    make: String,
    model: String,
    productionYear: Int,
    color: String,
    seatingCapacity: Int,
    licensePlate: String,
    documents: Map<DocumentType, String>,
  ): Result<String> {
    val userId = _currentUserId.value ?: return Result.failure(IllegalStateException("Sign in first."))
    val user = dao.getUserById(userId) ?: return Result.failure(IllegalStateException("User missing."))
    if (user.role != UserRole.DRIVER.dbValue) {
      return Result.failure(IllegalStateException("Switch to a Driver account to submit onboarding."))
    }
    if (physicalAddress.isBlank() || idNumber.isBlank() || licenseNumber.isBlank()) {
      return Result.failure(IllegalArgumentException("Complete all personal and license details."))
    }
    if (emergencyContactName.isBlank() || emergencyContactPhone.isBlank()) {
      return Result.failure(IllegalArgumentException("Provide an emergency contact name and phone."))
    }
    if (make.isBlank() || model.isBlank() || color.isBlank() || licensePlate.isBlank()) {
      return Result.failure(IllegalArgumentException("Complete all vehicle details."))
    }
    if (productionYear !in 1995..2027) {
      return Result.failure(IllegalArgumentException("Enter a valid vehicle production year."))
    }
    if (seatingCapacity !in 1..14) {
      return Result.failure(IllegalArgumentException("Seating capacity must be between 1 and 14."))
    }
    if (documents.isEmpty()) {
      return Result.failure(IllegalArgumentException("Attach at least one verification document."))
    }

    val existing = dao.getDriverProfileByUserId(userId)
    val profile =
      DriverProfileEntity(
        userId = userId,
        physicalAddress = physicalAddress.trim(),
        emergencyContactName = emergencyContactName.trim(),
        emergencyContactPhone = emergencyContactPhone.trim(),
        idType = idType.dbValue,
        idNumber = idNumber.trim(),
        licenseNumber = licenseNumber.trim(),
        applicationStatus = ApplicationStatus.PENDING.dbValue,
        reviewNotes = null,
        submittedAt = System.currentTimeMillis(),
        reviewedAt = null,
        reviewedBy = null,
      )
    val vehicle =
      VehicleEntity(
        driverProfileId = existing?.id ?: 0L,
        make = make.trim(),
        model = model.trim(),
        productionYear = productionYear,
        color = color.trim(),
        seatingCapacity = seatingCapacity,
        licensePlate = licensePlate.trim().uppercase(),
      )
    val docEntities =
      documents.entries.map { (type, uri) ->
        DriverDocumentEntity(
          driverProfileId = existing?.id ?: 0L,
          documentType = type.dbValue,
          fileUrl = uri,
        )
      }

    return try {
      dao.submitOrResubmitDriverOnboarding(existing?.id, profile, vehicle, docEntities)
      Result.success("Driver application submitted and awaiting Admin review.")
    } catch (e: Exception) {
      Result.failure(
        IllegalArgumentException("License plate may already be registered. Check your vehicle details.")
      )
    }
  }

  // ==========================================
  // 3. ADMIN APPLICATION REVIEW
  // ==========================================

  suspend fun reviewDriverApplication(
    profileId: Long,
    approve: Boolean,
    reviewNotes: String?,
  ): Result<String> {
    val adminId = _currentUserId.value ?: return Result.failure(IllegalStateException("Sign in first."))
    val admin = dao.getUserById(adminId) ?: return Result.failure(IllegalStateException("User missing."))
    if (admin.role != UserRole.ADMIN.dbValue) {
      return Result.failure(IllegalStateException("Only Admins can review driver applications."))
    }

    val status =
      if (approve) ApplicationStatus.APPROVED.dbValue else ApplicationStatus.REJECTED.dbValue
    dao.reviewDriverApplication(
      profileId = profileId,
      status = status,
      reviewNotes = reviewNotes?.trim()?.takeIf { it.isNotEmpty() },
      reviewedAt = System.currentTimeMillis(),
      reviewedBy = adminId,
    )
    return Result.success(
      if (approve) "Driver approved and activated for ride bidding."
      else "Driver application rejected."
    )
  }

  // ==========================================
  // 4. RIDER SAVED PLACES, PROPOSALS, BIDDING & RATINGS
  // ==========================================

  suspend fun addSavedLocation(label: String, address: String): Result<Unit> {
    val userId = _currentUserId.value ?: return Result.failure(IllegalStateException("Sign in first."))
    if (label.isBlank() || address.isBlank()) {
      return Result.failure(IllegalArgumentException("Enter both label and address."))
    }
    dao.insertSavedLocation(
      SavedLocationEntity(
        userId = userId,
        label = label.trim(),
        address = address.trim(),
      )
    )
    return Result.success(Unit)
  }

  suspend fun deleteSavedLocation(locationId: Long) {
    val userId = _currentUserId.value ?: return
    dao.deleteSavedLocation(locationId, userId)
  }

  suspend fun proposeRide(
    pickupAddress: String,
    dropoffAddress: String,
    proposedFare: Double,
  ): Result<Long> {
    val userId = _currentUserId.value ?: return Result.failure(IllegalStateException("Sign in first."))
    val user = dao.getUserById(userId) ?: return Result.failure(IllegalStateException("User missing."))
    if (user.role != UserRole.RIDER.dbValue) {
      return Result.failure(IllegalStateException("Switch to a Rider account to propose a ride."))
    }
    if (pickupAddress.isBlank() || dropoffAddress.isBlank()) {
      return Result.failure(IllegalArgumentException("Enter both pickup and drop-off addresses."))
    }
    if (proposedFare <= 0.0) {
      return Result.failure(IllegalArgumentException("Proposed fare must be greater than $0.00."))
    }

    val rideId =
      dao.insertRide(
        RideEntity(
          riderId = userId,
          pickupAddress = pickupAddress.trim(),
          dropoffAddress = dropoffAddress.trim(),
          proposedFare = proposedFare,
          status = RideStatus.SEARCHING.dbValue,
        )
      )
    return Result.success(rideId)
  }

  suspend fun cancelSearchingRide(rideId: Long): Result<Unit> {
    val userId = _currentUserId.value ?: return Result.failure(IllegalStateException("Sign in first."))
    dao.cancelSearchingRide(rideId, userId)
    return Result.success(Unit)
  }

  suspend fun acceptBid(rideId: Long, bidId: Long): Result<String> {
    val userId = _currentUserId.value ?: return Result.failure(IllegalStateException("Sign in first."))
    val ride = dao.getRideById(rideId) ?: return Result.failure(IllegalArgumentException("Ride not found."))
    if (ride.riderId != userId) {
      return Result.failure(IllegalStateException("Only the ride creator can accept a bid."))
    }
    if (ride.status != RideStatus.SEARCHING.dbValue) {
      return Result.failure(IllegalStateException("This ride is no longer accepting bids."))
    }
    val bid = dao.getBidById(bidId, rideId) ?: return Result.failure(IllegalArgumentException("Bid not found."))

    val pin = SecurityUtils.generateFourDigitPin()
    dao.acceptBidTransaction(
      rideId = rideId,
      bidId = bidId,
      driverProfileId = bid.driverProfileId,
      agreedFare = bid.bidAmount,
      boardingPin = pin,
    )
    return Result.success(pin)
  }

  suspend fun submitRating(rideId: Long, score: Int, feedback: String?): Result<Unit> {
    val userId = _currentUserId.value ?: return Result.failure(IllegalStateException("Sign in first."))
    val ride = dao.getRideById(rideId) ?: return Result.failure(IllegalArgumentException("Ride not found."))
    if (ride.riderId != userId) {
      return Result.failure(IllegalStateException("Only the rider who booked this trip can rate it."))
    }
    if (ride.status != RideStatus.COMPLETED.dbValue) {
      return Result.failure(IllegalStateException("Ratings can only be submitted after trip completion."))
    }
    val driverProfileId =
      ride.driverProfileId
        ?: return Result.failure(IllegalStateException("No driver assigned to this ride."))
    if (score !in 1..5) {
      return Result.failure(IllegalArgumentException("Select a rating from 1 to 5 stars."))
    }
    dao.insertRating(
      RatingEntity(
        rideId = rideId,
        riderId = userId,
        driverProfileId = driverProfileId,
        ratingScore = score,
        feedbackText = feedback?.trim()?.takeIf { it.isNotEmpty() },
      )
    )
    return Result.success(Unit)
  }

  // ==========================================
  // 5. DRIVER BIDDING, PIN VERIFICATION & COMPLETION
  // ==========================================

  suspend fun submitDriverBid(rideId: Long, bidAmount: Double, notes: String?): Result<String> {
    val userId = _currentUserId.value ?: return Result.failure(IllegalStateException("Sign in first."))
    val profile =
      dao.getDriverProfileByUserId(userId)
        ?: return Result.failure(IllegalStateException("Complete driver onboarding first."))
    if (profile.applicationStatus != ApplicationStatus.APPROVED.dbValue) {
      return Result.failure(IllegalStateException("Only approved drivers can bid on rides."))
    }
    if (bidAmount <= 0.0) {
      return Result.failure(IllegalArgumentException("Bid amount must be greater than $0.00."))
    }
    val ride = dao.getRideById(rideId) ?: return Result.failure(IllegalArgumentException("Ride not found."))
    if (ride.status != RideStatus.SEARCHING.dbValue) {
      return Result.failure(IllegalStateException("Ride is no longer open for bids."))
    }

    dao.insertBid(
      RideBidEntity(
        rideId = rideId,
        driverProfileId = profile.id,
        bidAmount = bidAmount,
        notes = notes?.trim()?.takeIf { it.isNotEmpty() },
      )
    )
    return Result.success("Offer sent to rider!")
  }

  suspend fun verifyBoardingPinAndStart(rideId: Long, enteredPin: String): Result<Unit> {
    val userId = _currentUserId.value ?: return Result.failure(IllegalStateException("Sign in first."))
    val profile =
      dao.getDriverProfileByUserId(userId)
        ?: return Result.failure(IllegalStateException("Driver profile not found."))
    val ride = dao.getRideById(rideId) ?: return Result.failure(IllegalArgumentException("Ride not found."))
    if (ride.driverProfileId != profile.id) {
      return Result.failure(IllegalStateException("You are not the assigned driver for this ride."))
    }
    if (ride.status != RideStatus.ACCEPTED.dbValue) {
      return Result.failure(IllegalStateException("Ride is not waiting for boarding PIN."))
    }
    if (ride.boardingPin != enteredPin.trim()) {
      return Result.failure(IllegalArgumentException("Invalid 4-digit boarding PIN."))
    }

    dao.startTrip(rideId, System.currentTimeMillis())
    return Result.success(Unit)
  }

  suspend fun completeTrip(rideId: Long): Result<Unit> {
    val userId = _currentUserId.value ?: return Result.failure(IllegalStateException("Sign in first."))
    val profile =
      dao.getDriverProfileByUserId(userId)
        ?: return Result.failure(IllegalStateException("Driver profile not found."))
    val ride = dao.getRideById(rideId) ?: return Result.failure(IllegalArgumentException("Ride not found."))
    if (ride.driverProfileId != profile.id) {
      return Result.failure(IllegalStateException("You are not the assigned driver for this ride."))
    }
    if (ride.status != RideStatus.IN_TRANSIT.dbValue) {
      return Result.failure(IllegalStateException("Trip must be in transit before completion."))
    }

    dao.completeTrip(rideId, System.currentTimeMillis())
    return Result.success(Unit)
  }
}
