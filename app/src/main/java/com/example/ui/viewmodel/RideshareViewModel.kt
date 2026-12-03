package com.example.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.SavedLocationEntity
import com.example.data.local.UserEntity
import com.example.data.model.DocumentType
import com.example.data.model.IdType
import com.example.data.model.RideStatus
import com.example.data.model.UserRole
import com.example.data.model.WorkspaceTab
import com.example.data.repository.DriverApplicationDetails
import com.example.data.repository.RideDetails
import com.example.data.repository.RideshareRepository
import com.example.data.repository.SimulatedEmail
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class UiFeedback(
  val message: String,
  val isError: Boolean = false,
  val timestamp: Long = System.currentTimeMillis(),
)

data class RideshareUiState(
  val isReady: Boolean = false,
  val currentUser: UserEntity? = null,
  val allUsers: List<UserEntity> = emptyList(),
  val activeTab: WorkspaceTab = WorkspaceTab.AUTH,
  val emailInbox: List<SimulatedEmail> = emptyList(),
  val unreadEmailCount: Int = 0,
  val pendingVerificationEmail: String = "",
  val savedLocations: List<SavedLocationEntity> = emptyList(),
  val riderRides: List<RideDetails> = emptyList(),
  val driverApplication: DriverApplicationDetails? = null,
  val searchingRides: List<RideDetails> = emptyList(),
  val driverAssignedRides: List<RideDetails> = emptyList(),
  val allDriverApplications: List<DriverApplicationDetails> = emptyList(),
  val allPlatformRides: List<RideDetails> = emptyList(),
  val feedback: UiFeedback? = null,
)

class RideshareViewModel(application: Application) : AndroidViewModel(application) {
  private val repo = RideshareRepository(application.applicationContext)

  private val activeTab = MutableStateFlow(WorkspaceTab.RIDER)
  private val pendingVerificationEmail = MutableStateFlow("")
  private val feedback = MutableStateFlow<UiFeedback?>(null)
  private val isReady = MutableStateFlow(false)

  init {
    viewModelScope.launch {
      repo.initialize()
      isReady.value = true
    }
  }

  private val baseFlow =
    combine(
      isReady,
      repo.currentUser,
      repo.allUsers,
      activeTab,
      repo.emailInbox,
    ) { ready, user, users, tab, inbox ->
      BaseSnapshot(ready, user, users, tab, inbox)
    }

  private val domainFlow =
    combine(
      repo.savedLocations,
      repo.allDriverApplications,
      repo.allRideDetails,
      pendingVerificationEmail,
      feedback,
    ) { locations, driverApps, rides, pendingEmail, uiFeedback ->
      DomainSnapshot(locations, driverApps, rides, pendingEmail, uiFeedback)
    }

  val uiState: StateFlow<RideshareUiState> =
    combine(baseFlow, domainFlow) { base, domain ->
        val user = base.currentUser
        val riderRides =
          if (user != null) domain.rides.filter { it.ride.riderId == user.id } else emptyList()
        val driverApp =
          if (user != null) domain.driverApps.firstOrNull { it.user.id == user.id } else null
        val searchingRides =
          domain.rides.filter { it.ride.status == RideStatus.SEARCHING.dbValue }
        val driverAssignedRides =
          if (driverApp != null) {
            domain.rides.filter { it.ride.driverProfileId == driverApp.profile.id }
          } else {
            emptyList()
          }

        RideshareUiState(
          isReady = base.isReady,
          currentUser = user,
          allUsers = base.allUsers,
          activeTab = base.activeTab,
          emailInbox = base.emailInbox,
          unreadEmailCount = base.emailInbox.count { !it.isRead },
          pendingVerificationEmail = domain.pendingVerificationEmail,
          savedLocations = domain.savedLocations,
          riderRides = riderRides,
          driverApplication = driverApp,
          searchingRides = searchingRides,
          driverAssignedRides = driverAssignedRides,
          allDriverApplications = domain.driverApps,
          allPlatformRides = domain.rides,
          feedback = domain.feedback,
        )
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = RideshareUiState(),
      )

  fun selectTab(tab: WorkspaceTab) {
    activeTab.value = tab
  }

  fun clearFeedback() {
    feedback.value = null
  }

  fun markInboxRead() {
    repo.markAllEmailsRead()
  }

  private fun postSuccess(message: String) {
    feedback.value = UiFeedback(message = message, isError = false)
  }

  private fun postError(error: Throwable) {
    feedback.value =
      UiFeedback(message = error.message ?: "Something went wrong.", isError = true)
  }

  // ==========================================
  // AUTH & EMAIL OTP ACTIONS
  // ==========================================

  fun register(
    fullName: String,
    email: String,
    phone: String,
    password: String,
    role: UserRole,
  ) {
    viewModelScope.launch {
      repo.registerUser(fullName, email, phone, password, role).fold(
        onSuccess = { msg ->
          pendingVerificationEmail.value = email.trim().lowercase()
          postSuccess(msg)
        },
        onFailure = { postError(it) },
      )
    }
  }

  fun resendOtp(email: String) {
    viewModelScope.launch {
      repo.resendVerificationCode(email).fold(
        onSuccess = { msg ->
          pendingVerificationEmail.value = email.trim().lowercase()
          postSuccess(msg)
        },
        onFailure = { postError(it) },
      )
    }
  }

  fun verifyEmailOtp(email: String, code: String) {
    viewModelScope.launch {
      repo.verifyEmailCode(email, code).fold(
        onSuccess = { user ->
          pendingVerificationEmail.value = ""
          activeTab.value = tabForRole(UserRole.fromDb(user.role))
          postSuccess("Email verified! Signed in as ${user.fullName}.")
        },
        onFailure = { postError(it) },
      )
    }
  }

  fun login(email: String, password: String) {
    viewModelScope.launch {
      repo.login(email, password).fold(
        onSuccess = { user ->
          activeTab.value = tabForRole(UserRole.fromDb(user.role))
          postSuccess("Welcome back, ${user.fullName}.")
        },
        onFailure = { postError(it) },
      )
    }
  }

  fun quickSwitchUser(user: UserEntity) {
    viewModelScope.launch {
      repo.quickSwitchUser(user.id).fold(
        onSuccess = { switched ->
          activeTab.value = tabForRole(UserRole.fromDb(switched.role))
          postSuccess("Switched to ${switched.fullName} (${UserRole.fromDb(switched.role).label}).")
        },
        onFailure = { postError(it) },
      )
    }
  }

  fun logout() {
    repo.logout()
    activeTab.value = WorkspaceTab.AUTH
    postSuccess("Signed out.")
  }

  private fun tabForRole(role: UserRole): WorkspaceTab =
    when (role) {
      UserRole.RIDER -> WorkspaceTab.RIDER
      UserRole.DRIVER -> WorkspaceTab.DRIVER
      UserRole.ADMIN -> WorkspaceTab.ADMIN
    }

  // ==========================================
  // RIDER ACTIONS
  // ==========================================

  fun addSavedLocation(label: String, address: String) {
    viewModelScope.launch {
      repo.addSavedLocation(label, address).fold(
        onSuccess = { postSuccess("Saved location '$label'.") },
        onFailure = { postError(it) },
      )
    }
  }

  fun deleteSavedLocation(id: Long) {
    viewModelScope.launch { repo.deleteSavedLocation(id) }
  }

  fun proposeRide(pickup: String, dropoff: String, fareText: String) {
    val fare = fareText.toDoubleOrNull()
    if (fare == null) {
      postError(IllegalArgumentException("Enter a valid numeric fare amount."))
      return
    }
    viewModelScope.launch {
      repo.proposeRide(pickup, dropoff, fare).fold(
        onSuccess = { postSuccess("Ride proposal live! Waiting for driver offers.") },
        onFailure = { postError(it) },
      )
    }
  }

  fun cancelRide(rideId: Long) {
    viewModelScope.launch {
      repo.cancelSearchingRide(rideId).fold(
        onSuccess = { postSuccess("Ride request cancelled.") },
        onFailure = { postError(it) },
      )
    }
  }

  fun acceptBid(rideId: Long, bidId: Long) {
    viewModelScope.launch {
      repo.acceptBid(rideId, bidId).fold(
        onSuccess = { pin -> postSuccess("Driver assigned! Your boarding PIN is $pin.") },
        onFailure = { postError(it) },
      )
    }
  }

  fun submitRating(rideId: Long, score: Int, feedbackText: String) {
    viewModelScope.launch {
      repo.submitRating(rideId, score, feedbackText).fold(
        onSuccess = { postSuccess("Thank you for rating your trip!") },
        onFailure = { postError(it) },
      )
    }
  }

  // ==========================================
  // DRIVER ACTIONS
  // ==========================================

  fun submitDriverOnboarding(
    physicalAddress: String,
    emergencyContactName: String,
    emergencyContactPhone: String,
    idType: IdType,
    idNumber: String,
    licenseNumber: String,
    make: String,
    model: String,
    yearText: String,
    color: String,
    seatsText: String,
    licensePlate: String,
    documents: Map<DocumentType, String>,
  ) {
    val year = yearText.toIntOrNull()
    val seats = seatsText.toIntOrNull()
    if (year == null || seats == null) {
      postError(IllegalArgumentException("Enter numeric values for production year and seats."))
      return
    }
    viewModelScope.launch {
      repo
        .submitDriverOnboarding(
          physicalAddress = physicalAddress,
          emergencyContactName = emergencyContactName,
          emergencyContactPhone = emergencyContactPhone,
          idType = idType,
          idNumber = idNumber,
          licenseNumber = licenseNumber,
          make = make,
          model = model,
          productionYear = year,
          color = color,
          seatingCapacity = seats,
          licensePlate = licensePlate,
          documents = documents,
        )
        .fold(
          onSuccess = { postSuccess(it) },
          onFailure = { postError(it) },
        )
    }
  }

  fun submitBid(rideId: Long, amountText: String, notes: String?) {
    val amount = amountText.toDoubleOrNull()
    if (amount == null) {
      postError(IllegalArgumentException("Enter a valid numeric bid amount."))
      return
    }
    viewModelScope.launch {
      repo.submitDriverBid(rideId, amount, notes).fold(
        onSuccess = { postSuccess(it) },
        onFailure = { postError(it) },
      )
    }
  }

  fun verifyBoardingPin(rideId: Long, pin: String) {
    viewModelScope.launch {
      repo.verifyBoardingPinAndStart(rideId, pin).fold(
        onSuccess = { postSuccess("Boarding PIN verified. Trip is now In Transit!") },
        onFailure = { postError(it) },
      )
    }
  }

  fun completeTrip(rideId: Long) {
    viewModelScope.launch {
      repo.completeTrip(rideId).fold(
        onSuccess = { postSuccess("Trip marked completed. Ready for rider rating!") },
        onFailure = { postError(it) },
      )
    }
  }

  // ==========================================
  // ADMIN ACTIONS
  // ==========================================

  fun reviewApplication(profileId: Long, approve: Boolean, notes: String?) {
    viewModelScope.launch {
      repo.reviewDriverApplication(profileId, approve, notes).fold(
        onSuccess = { postSuccess(it) },
        onFailure = { postError(it) },
      )
    }
  }

  private data class BaseSnapshot(
    val isReady: Boolean,
    val currentUser: UserEntity?,
    val allUsers: List<UserEntity>,
    val activeTab: WorkspaceTab,
    val emailInbox: List<SimulatedEmail>,
  )

  private data class DomainSnapshot(
    val savedLocations: List<SavedLocationEntity>,
    val driverApps: List<DriverApplicationDetails>,
    val rides: List<RideDetails>,
    val pendingVerificationEmail: String,
    val feedback: UiFeedback?,
  )
}
