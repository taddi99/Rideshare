package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.ApplicationStatus
import com.example.data.model.DocumentType
import com.example.data.model.IdType
import com.example.data.model.RideStatus
import com.example.data.model.UserRole
import com.example.data.repository.RideshareRepository
import com.example.data.security.SecurityUtils
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RideshareWorkflowTest {

  @Test
  fun `password and otp hashing verifies securely`() {
    val hash = SecurityUtils.hashSecret("482915")
    assertTrue(SecurityUtils.verifySecret("482915", hash))
    assertFalse(SecurityUtils.verifySecret("000000", hash))
  }

  @Test
  fun `end to end rideshare workflow succeeds across rider driver and admin`() = runTest {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val repo = RideshareRepository(context)
    repo.initialize()

    // 1. Register new Rider & verify 6-digit OTP
    val regRider = repo.registerUser("Alex Rider", "alex@rideshare.app", "+26377111222", "secret123", UserRole.RIDER)
    assertTrue(regRider.isSuccess)
    val riderOtp = repo.emailInbox.value.first { it.recipient == "alex@rideshare.app" }.code
    assertTrue(repo.verifyEmailCode("alex@rideshare.app", riderOtp).isSuccess)

    // 2. Register new Driver, verify OTP, submit onboarding
    val regDriver = repo.registerUser("Sam Driver", "sam@rideshare.app", "+26377333444", "secret123", UserRole.DRIVER)
    assertTrue(regDriver.isSuccess)
    val driverOtp = repo.emailInbox.value.first { it.recipient == "sam@rideshare.app" }.code
    val driverUser = repo.verifyEmailCode("sam@rideshare.app", driverOtp).getOrThrow()

    val onboardResult =
      repo.submitDriverOnboarding(
        physicalAddress = "42 Second St, Harare",
        emergencyContactName = "Lee Driver",
        emergencyContactPhone = "+26377333445",
        idType = IdType.NATIONAL_ID,
        idNumber = "63-998877-A11",
        licenseNumber = "DL-ZW-55511",
        make = "Nissan",
        model = "Note",
        productionYear = 2021,
        color = "Grey",
        seatingCapacity = 4,
        licensePlate = "AFX-9910",
        documents = mapOf(DocumentType.IDENTITY_PHOTO to "sample://id.jpg"),
      )
    assertTrue(onboardResult.isSuccess)

    // Pending driver cannot bid yet
    val users = repo.allUsers.first()
    val riderUser = users.first { it.email == "alex@rideshare.app" }
    val adminUser = users.first { it.email == "admin@rideshare.app" }

    repo.quickSwitchUser(riderUser.id)
    val rideId = repo.proposeRide("CBD", "Airport", 12.00).getOrThrow()

    repo.quickSwitchUser(driverUser.id)
    assertTrue(repo.submitDriverBid(rideId, 12.00, "Ready").isFailure)

    // 3. Admin approves driver
    val pendingApp = repo.allDriverApplications.first().first { it.user.id == driverUser.id }
    assertEquals(ApplicationStatus.PENDING.dbValue, pendingApp.profile.applicationStatus)

    repo.quickSwitchUser(adminUser.id)
    assertTrue(repo.reviewDriverApplication(pendingApp.profile.id, true, "Looks good").isSuccess)

    // 4. Approved driver submits counter-offer
    repo.quickSwitchUser(driverUser.id)
    assertTrue(repo.submitDriverBid(rideId, 14.00, "Highway route").isSuccess)

    // 5. Rider accepts bid & gets 4-digit boarding PIN
    repo.quickSwitchUser(riderUser.id)
    val rideDetails = repo.allRideDetails.first().first { it.ride.id == rideId }
    val bidId = rideDetails.bids.first().bid.id
    val pin = repo.acceptBid(rideId, bidId).getOrThrow()
    assertEquals(4, pin.length)

    // 6. Driver verifies wrong PIN -> fails, right PIN -> in_transit -> completed
    repo.quickSwitchUser(driverUser.id)
    assertTrue(repo.verifyBoardingPinAndStart(rideId, "0000").isFailure)
    assertTrue(repo.verifyBoardingPinAndStart(rideId, pin).isSuccess)
    assertEquals(
      RideStatus.IN_TRANSIT.dbValue,
      repo.allRideDetails.first().first { it.ride.id == rideId }.ride.status,
    )
    assertTrue(repo.completeTrip(rideId).isSuccess)

    // 7. Rider rates driver
    repo.quickSwitchUser(riderUser.id)
    assertTrue(repo.submitRating(rideId, 5, "Smooth airport run").isSuccess)
    val finished = repo.allRideDetails.first().first { it.ride.id == rideId }
    assertEquals(RideStatus.COMPLETED.dbValue, finished.ride.status)
    assertEquals(5, finished.rating?.ratingScore)
  }
}
