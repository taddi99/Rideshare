package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.DirectionsCar
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.local.UserEntity
import com.example.data.model.ApplicationStatus
import com.example.data.model.BidStatus
import com.example.data.model.DocumentType
import com.example.data.model.IdType
import com.example.data.model.RideStatus
import com.example.data.model.UserRole
import com.example.data.repository.DriverApplicationDetails
import com.example.data.repository.RideDetails
import com.example.ui.components.ApplicationStatusTag
import com.example.ui.components.NoticeBanner
import com.example.ui.components.RideStatusTag
import com.example.ui.components.RideshareCard
import com.example.ui.components.RouteTimeline
import com.example.ui.components.SectionHeaderText
import com.example.ui.components.formatFare
import com.example.ui.components.formatRelativeTime
import com.example.ui.theme.AmberBorder
import com.example.ui.theme.AmberSoft
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.BlueSoft
import com.example.ui.theme.BlueTransit
import com.example.ui.theme.BorderHairline
import com.example.ui.theme.EmeraldLight
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.EmeraldSoft
import com.example.ui.theme.NavyElevated
import com.example.ui.theme.NavyPrimary
import com.example.ui.theme.RedDanger
import com.example.ui.theme.RedSoft
import com.example.ui.theme.SlateSurfaceAlt
import com.example.ui.theme.TabularNumericStyle
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import java.util.Locale

@Composable
fun DriverScreen(
  currentUser: UserEntity?,
  driverApplication: DriverApplicationDetails?,
  searchingRides: List<RideDetails>,
  assignedRides: List<RideDetails>,
  onSubmitOnboarding:
    (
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
    ) -> Unit,
  onSubmitBid: (rideId: Long, amountText: String, notes: String?) -> Unit,
  onVerifyBoardingPin: (rideId: Long, pin: String) -> Unit,
  onCompleteTrip: (rideId: Long) -> Unit,
  onGoToAuth: () -> Unit,
) {
  val isDriver = currentUser != null && UserRole.fromDb(currentUser.role) == UserRole.DRIVER
  var editingRejectedForm by rememberSaveable { mutableStateOf(false) }
  var counterOfferTargetRide by remember { mutableStateOf<RideDetails?>(null) }

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    if (!isDriver) {
      item {
        NoticeBanner(
          title = "Driver Account Required",
          message =
            if (currentUser == null) "Sign in or register as a Driver to submit verification documents and bid on rides."
            else "You are signed in as ${UserRole.fromDb(currentUser.role).label}. Switch to a Driver account in Auth & OTP.",
          background = AmberSoft,
          borderColor = AmberBorder,
          foreground = AmberWarning,
          icon = Icons.Outlined.Info,
        )
        Spacer(Modifier.height(10.dp))
        Button(
          onClick = onGoToAuth,
          modifier = Modifier.fillMaxWidth().height(46.dp),
          shape = RoundedCornerShape(10.dp),
          colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary),
        ) {
          Text("Open Auth & Role Switcher", fontWeight = FontWeight.Bold)
        }
      }
    } else if (driverApplication == null || editingRejectedForm) {
      item {
        DriverOnboardingForm(
          existing = driverApplication,
          onCancelEdit = if (driverApplication != null) ({ editingRejectedForm = false }) else null,
          onSubmit = { addr, ecName, ecPhone, idType, idNum, licNum, make, model, year, color, seats, plate, docs ->
            onSubmitOnboarding(
              addr,
              ecName,
              ecPhone,
              idType,
              idNum,
              licNum,
              make,
              model,
              year,
              color,
              seats,
              plate,
              docs,
            )
            editingRejectedForm = false
          },
        )
      }
    } else {
      val appStatus = ApplicationStatus.fromDb(driverApplication.profile.applicationStatus)

      // Status Header Banner
      item {
        when (appStatus) {
          ApplicationStatus.PENDING -> {
            NoticeBanner(
              title = "Application Pending Review",
              message =
                "Your identity and vehicle documents have been submitted. An Admin will verify and activate your account shortly.",
              background = AmberSoft,
              borderColor = AmberBorder,
              foreground = AmberWarning,
              icon = Icons.Outlined.Schedule,
            )
          }

          ApplicationStatus.REJECTED -> {
            NoticeBanner(
              title = "Application Rejected",
              message =
                driverApplication.profile.reviewNotes
                  ?: "Your application requires updates. Review your documents and resubmit.",
              background = RedSoft,
              borderColor = RedDanger.copy(alpha = 0.3f),
              foreground = RedDanger,
              icon = Icons.Outlined.ErrorOutline,
            )
            Spacer(Modifier.height(10.dp))
            Button(
              onClick = { editingRejectedForm = true },
              modifier = Modifier.fillMaxWidth().height(46.dp),
              shape = RoundedCornerShape(10.dp),
              colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary),
            ) {
              Text("Edit & Resubmit Application", fontWeight = FontWeight.Bold)
            }
          }

          ApplicationStatus.APPROVED -> {
            RideshareCard {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = driverApplication.user.fullName,
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary,
                  )
                  val v = driverApplication.vehicle
                  Text(
                    text =
                      if (v != null) "${v.color} ${v.make} ${v.model} (${v.productionYear}) · ${v.licensePlate}"
                      else "Vehicle verified",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextMuted,
                  )
                  Spacer(Modifier.height(4.dp))
                  Text(
                    text =
                      "Rating ${String.format(Locale.US, "%.1f", driverApplication.averageRating)} · ${driverApplication.completedTrips} completed trips",
                    style = TabularNumericStyle.copy(fontSize = 12.sp, color = TextMuted),
                  )
                }
                ApplicationStatusTag(appStatus)
              }
            }
          }
        }
      }

      // If Pending or Rejected, show submitted application summary
      if (appStatus != ApplicationStatus.APPROVED) {
        item {
          DriverApplicationSummaryCard(driverApplication)
        }
      } else {
        // Active Assigned Trips (Accepted -> PIN verification, or In Transit -> Complete)
        val activeAssigned =
          assignedRides.filter {
            val s = RideStatus.fromDb(it.ride.status)
            s == RideStatus.ACCEPTED || s == RideStatus.IN_TRANSIT
          }

        if (activeAssigned.isNotEmpty()) {
          item {
            SectionHeaderText("Active Assigned Trip")
          }
          items(activeAssigned, key = { it.ride.id }) { rideDetails ->
            DriverActiveTripCard(
              rideDetails = rideDetails,
              onVerifyPin = onVerifyBoardingPin,
              onCompleteTrip = onCompleteTrip,
            )
          }
        }

        // Open Ride Requests Marketplace
        item {
          SectionHeaderText("Nearby Ride Requests (${searchingRides.size})")
        }

        if (searchingRides.isEmpty()) {
          item {
            RideshareCard {
              Text(
                text = "No open ride proposals right now. Riders can propose fares from the Rider tab.",
                style = MaterialTheme.typography.bodySmall,
                color = TextMuted,
              )
            }
          }
        } else {
          items(searchingRides, key = { it.ride.id }) { rideDetails ->
            val myBid =
              rideDetails.bids.firstOrNull {
                it.driverProfile.id == driverApplication.profile.id &&
                  it.bid.status == BidStatus.PENDING.dbValue
              }

            RideshareCard {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Column {
                  Text(
                    text = rideDetails.rider.fullName,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    color = TextPrimary,
                  )
                  Text(
                    text = formatRelativeTime(rideDetails.ride.createdAt),
                    fontSize = 11.sp,
                    color = TextMuted,
                  )
                }
                Column(horizontalAlignment = Alignment.End) {
                  Text(
                    text = formatFare(rideDetails.ride.proposedFare),
                    style = TabularNumericStyle,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = EmeraldPrimary,
                  )
                  Text(text = "Proposed fare", fontSize = 11.sp, color = TextMuted)
                }
              }

              Spacer(Modifier.height(12.dp))
              RouteTimeline(
                pickup = rideDetails.ride.pickupAddress,
                dropoff = rideDetails.ride.dropoffAddress,
              )

              Spacer(Modifier.height(14.dp))
              if (myBid != null) {
                Surface(
                  shape = RoundedCornerShape(10.dp),
                  color = EmeraldSoft,
                  modifier = Modifier.fillMaxWidth(),
                ) {
                  Row(
                    modifier = Modifier.padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    Row(
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                      Icon(
                        Icons.Outlined.CheckCircle,
                        contentDescription = null,
                        tint = EmeraldPrimary,
                        modifier = Modifier.size(16.dp),
                      )
                      Text(
                        text = "Your offer: ${formatFare(myBid.bid.bidAmount)}",
                        style = TabularNumericStyle,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        color = EmeraldPrimary,
                      )
                    }
                    Text(
                      text = "Awaiting rider",
                      fontSize = 12.sp,
                      color = EmeraldPrimary,
                      fontWeight = FontWeight.Medium,
                    )
                  }
                }
              } else {
                Row(
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                  modifier = Modifier.fillMaxWidth(),
                ) {
                  OutlinedButton(
                    onClick = { counterOfferTargetRide = rideDetails },
                    modifier = Modifier.weight(1f).height(44.dp),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, BorderHairline),
                  ) {
                    Text("Counter-Offer", fontWeight = FontWeight.SemiBold, maxLines = 1)
                  }
                  Button(
                    onClick = {
                      onSubmitBid(
                        rideDetails.ride.id,
                        String.format(Locale.US, "%.2f", rideDetails.ride.proposedFare),
                        "Accepting your fare, heading to pickup.",
                      )
                    },
                    modifier = Modifier.weight(1f).height(44.dp),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                  ) {
                    Text(
                      "Accept ${formatFare(rideDetails.ride.proposedFare)}",
                      style = TabularNumericStyle,
                      fontWeight = FontWeight.Bold,
                      maxLines = 1,
                    )
                  }
                }
              }
            }
          }
        }
      }
    }
  }

  counterOfferTargetRide?.let { targetRide ->
    CounterOfferDialog(
      rideDetails = targetRide,
      onSubmit = { amount, notes ->
        onSubmitBid(targetRide.ride.id, amount, notes)
        counterOfferTargetRide = null
      },
      onDismiss = { counterOfferTargetRide = null },
    )
  }
}

@Composable
private fun DriverActiveTripCard(
  rideDetails: RideDetails,
  onVerifyPin: (rideId: Long, pin: String) -> Unit,
  onCompleteTrip: (rideId: Long) -> Unit,
) {
  val ride = rideDetails.ride
  val status = RideStatus.fromDb(ride.status)
  var pinInput by rememberSaveable(ride.id) { mutableStateOf("") }

  RideshareCard(borderColor = if (status == RideStatus.IN_TRANSIT) BlueTransit else EmeraldPrimary) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      RideStatusTag(status)
      Text(
        text = formatFare(ride.finalAgreedFare ?: ride.proposedFare),
        style = TabularNumericStyle,
        fontSize = 18.sp,
        fontWeight = FontWeight.ExtraBold,
        color = EmeraldPrimary,
      )
    }
    Spacer(Modifier.height(10.dp))
    Text(
      text = "Rider: ${rideDetails.rider.fullName} · ${rideDetails.rider.phone}",
      fontSize = 13.sp,
      fontWeight = FontWeight.SemiBold,
      color = TextPrimary,
    )
    Spacer(Modifier.height(10.dp))
    RouteTimeline(pickup = ride.pickupAddress, dropoff = ride.dropoffAddress)
    Spacer(Modifier.height(14.dp))

    if (status == RideStatus.ACCEPTED) {
      Surface(
        shape = RoundedCornerShape(12.dp),
        color = NavyPrimary,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(modifier = Modifier.padding(14.dp)) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Icon(Icons.Outlined.Lock, contentDescription = null, tint = EmeraldLight, modifier = Modifier.size(16.dp))
            Text(
              text = "Verify Rider's 4-Digit Boarding PIN",
              color = Color.White,
              fontWeight = FontWeight.Bold,
              fontSize = 13.sp,
            )
          }
          Spacer(Modifier.height(8.dp))
          OutlinedTextField(
            value = pinInput,
            onValueChange = { input -> pinInput = input.filter { it.isDigit() }.take(4) },
            placeholder = { Text("Enter 4-digit PIN", color = Color(0xFF94A3B8)) },
            singleLine = true,
            textStyle =
              TabularNumericStyle.copy(
                color = Color.White,
                fontSize = 20.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 6.sp,
              ),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth().background(NavyElevated, RoundedCornerShape(8.dp)),
          )
          Spacer(Modifier.height(10.dp))
          Button(
            onClick = { onVerifyPin(ride.id, pinInput) },
            modifier = Modifier.fillMaxWidth().height(46.dp),
            shape = RoundedCornerShape(10.dp),
            colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
          ) {
            Text("Verify PIN & Start Trip", fontWeight = FontWeight.Bold)
          }
        }
      }
    } else if (status == RideStatus.IN_TRANSIT) {
      Surface(
        shape = RoundedCornerShape(12.dp),
        color = BlueSoft,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Row(
          modifier = Modifier.padding(12.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Icon(Icons.Outlined.DirectionsCar, contentDescription = null, tint = BlueTransit)
          Text(
            text = "Trip is in transit. Mark completed upon arrival at drop-off.",
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            color = BlueTransit,
          )
        }
      }
      Spacer(Modifier.height(10.dp))
      Button(
        onClick = { onCompleteTrip(ride.id) },
        modifier = Modifier.fillMaxWidth().height(48.dp),
        shape = RoundedCornerShape(10.dp),
        colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
      ) {
        Text("Complete Trip & Collect Fare", fontWeight = FontWeight.Bold)
      }
    }
  }
}

@Composable
private fun DriverApplicationSummaryCard(app: DriverApplicationDetails) {
  RideshareCard {
    SectionHeaderText("Submitted Application Details")
    Spacer(Modifier.height(10.dp))
    DetailRow("Applicant", app.user.fullName)
    DetailRow("Address", app.profile.physicalAddress)
    DetailRow("ID (${IdType.fromDb(app.profile.idType).label})", app.profile.idNumber)
    DetailRow("Driver's License", app.profile.licenseNumber)
    DetailRow("Emergency Contact", "${app.profile.emergencyContactName} · ${app.profile.emergencyContactPhone}")
    app.vehicle?.let { v ->
      Spacer(Modifier.height(6.dp))
      HorizontalDivider(color = BorderHairline)
      Spacer(Modifier.height(8.dp))
      DetailRow("Vehicle", "${v.color} ${v.make} ${v.model} (${v.productionYear})")
      DetailRow("License Plate", v.licensePlate)
      DetailRow("Seating Capacity", "${v.seatingCapacity} seats")
    }
    Spacer(Modifier.height(6.dp))
    HorizontalDivider(color = BorderHairline)
    Spacer(Modifier.height(8.dp))
    Text(
      text = "Documents Attached (${app.documents.size})",
      fontSize = 12.sp,
      fontWeight = FontWeight.SemiBold,
      color = TextPrimary,
    )
    Spacer(Modifier.height(4.dp))
    app.documents.forEach { doc ->
      Text(
        text = "· ${DocumentType.fromDb(doc.documentType).label}",
        fontSize = 12.sp,
        color = EmeraldPrimary,
      )
    }
  }
}

@Composable
private fun DriverOnboardingForm(
  existing: DriverApplicationDetails?,
  onCancelEdit: (() -> Unit)?,
  onSubmit:
    (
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
    ) -> Unit,
) {
  var physicalAddress by rememberSaveable { mutableStateOf(existing?.profile?.physicalAddress ?: "") }
  var emergencyName by rememberSaveable { mutableStateOf(existing?.profile?.emergencyContactName ?: "") }
  var emergencyPhone by rememberSaveable { mutableStateOf(existing?.profile?.emergencyContactPhone ?: "") }
  var idType by rememberSaveable {
    mutableStateOf(existing?.profile?.idType?.let { IdType.fromDb(it) } ?: IdType.NATIONAL_ID)
  }
  var idNumber by rememberSaveable { mutableStateOf(existing?.profile?.idNumber ?: "") }
  var licenseNumber by rememberSaveable { mutableStateOf(existing?.profile?.licenseNumber ?: "") }

  var make by rememberSaveable { mutableStateOf(existing?.vehicle?.make ?: "") }
  var model by rememberSaveable { mutableStateOf(existing?.vehicle?.model ?: "") }
  var yearText by rememberSaveable { mutableStateOf(existing?.vehicle?.productionYear?.toString() ?: "2020") }
  var color by rememberSaveable { mutableStateOf(existing?.vehicle?.color ?: "") }
  var seatsText by rememberSaveable { mutableStateOf(existing?.vehicle?.seatingCapacity?.toString() ?: "4") }
  var licensePlate by rememberSaveable { mutableStateOf(existing?.vehicle?.licensePlate ?: "") }

  val attachedDocs = remember {
    mutableStateMapOf<DocumentType, String>().apply {
      existing?.documents?.forEach { put(DocumentType.fromDb(it.documentType), it.fileUrl) }
    }
  }
  var activePickerDocType by remember { mutableStateOf<DocumentType?>(null) }

  val imagePicker =
    rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
      val docType = activePickerDocType
      if (uri != null && docType != null) {
        attachedDocs[docType] = uri.toString()
      }
      activePickerDocType = null
    }

  RideshareCard {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column {
        SectionHeaderText("Driver & Vehicle Onboarding")
        Text(
          text = "Complete your profile and upload verification documents",
          style = MaterialTheme.typography.bodySmall,
          color = TextMuted,
        )
      }
      if (onCancelEdit != null) {
        TextButton(onClick = onCancelEdit) { Text("Cancel") }
      }
    }

    Spacer(Modifier.height(12.dp))
    Text("1. Identity & Emergency Contact", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = NavyPrimary)
    Spacer(Modifier.height(8.dp))

    OutlinedTextField(
      value = physicalAddress,
      onValueChange = { physicalAddress = it },
      label = { Text("Physical Address") },
      singleLine = true,
      modifier = Modifier.fillMaxWidth(),
    )
    Spacer(Modifier.height(8.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
      IdType.entries.forEach { option ->
        val selected = idType == option
        Surface(
          onClick = { idType = option },
          shape = RoundedCornerShape(8.dp),
          color = if (selected) EmeraldSoft else SlateSurfaceAlt,
          border = BorderStroke(1.dp, if (selected) EmeraldPrimary else BorderHairline),
          modifier = Modifier.weight(1f),
        ) {
          Text(
            text = option.label,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (selected) EmeraldPrimary else TextPrimary,
            modifier = Modifier.padding(vertical = 10.dp, horizontal = 12.dp),
          )
        }
      }
    }
    Spacer(Modifier.height(8.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      OutlinedTextField(
        value = idNumber,
        onValueChange = { idNumber = it },
        label = { Text("ID Number") },
        singleLine = true,
        modifier = Modifier.weight(1f),
      )
      OutlinedTextField(
        value = licenseNumber,
        onValueChange = { licenseNumber = it },
        label = { Text("License No.") },
        singleLine = true,
        modifier = Modifier.weight(1f),
      )
    }
    Spacer(Modifier.height(8.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      OutlinedTextField(
        value = emergencyName,
        onValueChange = { emergencyName = it },
        label = { Text("Emergency Contact") },
        singleLine = true,
        modifier = Modifier.weight(1f),
      )
      OutlinedTextField(
        value = emergencyPhone,
        onValueChange = { emergencyPhone = it },
        label = { Text("Emergency Phone") },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
        modifier = Modifier.weight(1f),
      )
    }

    Spacer(Modifier.height(16.dp))
    Text("2. Vehicle Details", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = NavyPrimary)
    Spacer(Modifier.height(8.dp))

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      OutlinedTextField(
        value = make,
        onValueChange = { make = it },
        label = { Text("Make (e.g. Toyota)") },
        singleLine = true,
        modifier = Modifier.weight(1f),
      )
      OutlinedTextField(
        value = model,
        onValueChange = { model = it },
        label = { Text("Model (e.g. Vitz)") },
        singleLine = true,
        modifier = Modifier.weight(1f),
      )
    }
    Spacer(Modifier.height(8.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      OutlinedTextField(
        value = yearText,
        onValueChange = { yearText = it.filter { c -> c.isDigit() }.take(4) },
        label = { Text("Year") },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = Modifier.weight(1f),
      )
      OutlinedTextField(
        value = color,
        onValueChange = { color = it },
        label = { Text("Color") },
        singleLine = true,
        modifier = Modifier.weight(1f),
      )
      OutlinedTextField(
        value = seatsText,
        onValueChange = { seatsText = it.filter { c -> c.isDigit() }.take(2) },
        label = { Text("Seats") },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = Modifier.weight(0.8f),
      )
    }
    Spacer(Modifier.height(8.dp))
    OutlinedTextField(
      value = licensePlate,
      onValueChange = { licensePlate = it.uppercase() },
      label = { Text("License Plate") },
      singleLine = true,
      modifier = Modifier.fillMaxWidth(),
    )

    Spacer(Modifier.height(16.dp))
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text("3. Verification Documents", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = NavyPrimary)
      TextButton(
        onClick = {
          attachedDocs[DocumentType.IDENTITY_PHOTO] = "sample://identity_scan.jpg"
          attachedDocs[DocumentType.DRIVERS_LICENSE_FRONT] = "sample://license_front.jpg"
          attachedDocs[DocumentType.VEHICLE_LOGBOOK] = "sample://vehicle_logbook.pdf"
          attachedDocs[DocumentType.VEHICLE_INSURANCE] = "sample://vehicle_insurance.pdf"
        }
      ) {
        Text("Attach Sample Docs", fontSize = 11.sp, color = EmeraldPrimary, fontWeight = FontWeight.SemiBold)
      }
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
      DocumentType.entries.forEach { docType ->
        val attachedUri = attachedDocs[docType]
        Surface(
          shape = RoundedCornerShape(10.dp),
          color = if (attachedUri != null) EmeraldSoft else SlateSurfaceAlt,
          border = BorderStroke(1.dp, if (attachedUri != null) EmeraldPrimary else BorderHairline),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(10.dp),
              modifier = Modifier.weight(1f),
            ) {
              if (attachedUri != null && attachedUri.startsWith("content://")) {
                AsyncImage(
                  model = attachedUri,
                  contentDescription = docType.label,
                  contentScale = ContentScale.Crop,
                  modifier = Modifier.size(34.dp).clip(RoundedCornerShape(6.dp)),
                )
              } else {
                Icon(
                  imageVector =
                    if (attachedUri != null) Icons.Outlined.CheckCircle else Icons.Outlined.UploadFile,
                  contentDescription = null,
                  tint = if (attachedUri != null) EmeraldPrimary else TextMuted,
                  modifier = Modifier.size(20.dp),
                )
              }
              Column {
                Text(
                  text = docType.label,
                  fontSize = 13.sp,
                  fontWeight = FontWeight.SemiBold,
                  color = TextPrimary,
                )
                Text(
                  text =
                    if (attachedUri != null) "Attached · ${attachedUri.substringAfterLast('/')}"
                    else "Tap Upload to attach file",
                  fontSize = 11.sp,
                  color = if (attachedUri != null) EmeraldPrimary else TextMuted,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
            }
            TextButton(
              onClick = {
                activePickerDocType = docType
                imagePicker.launch("image/*")
              }
            ) {
              Text(
                text = if (attachedUri != null) "Replace" else "Upload",
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = EmeraldPrimary,
              )
            }
          }
        }
      }
    }

    Spacer(Modifier.height(16.dp))
    Button(
      onClick = {
        onSubmit(
          physicalAddress,
          emergencyName,
          emergencyPhone,
          idType,
          idNumber,
          licenseNumber,
          make,
          model,
          yearText,
          color,
          seatsText,
          licensePlate,
          attachedDocs.toMap(),
        )
      },
      modifier = Modifier.fillMaxWidth().height(48.dp),
      shape = RoundedCornerShape(10.dp),
      colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
    ) {
      Text("Submit Driver Application", fontWeight = FontWeight.Bold)
    }
  }
}

@Composable
fun DetailRow(label: String, value: String) {
  Row(
    modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    Text(text = label, fontSize = 12.sp, color = TextMuted, modifier = Modifier.weight(0.42f))
    Text(
      text = value,
      fontSize = 12.sp,
      fontWeight = FontWeight.SemiBold,
      color = TextPrimary,
      modifier = Modifier.weight(0.58f),
    )
  }
}

@Composable
private fun CounterOfferDialog(
  rideDetails: RideDetails,
  onSubmit: (amount: String, notes: String?) -> Unit,
  onDismiss: () -> Unit,
) {
  var bidAmount by rememberSaveable {
    mutableStateOf(String.format(Locale.US, "%.2f", rideDetails.ride.proposedFare + 1.0))
  }
  var notes by rememberSaveable { mutableStateOf("") }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Send Counter-Offer", fontWeight = FontWeight.Bold) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
          text = "Rider proposed ${formatFare(rideDetails.ride.proposedFare)} for ${rideDetails.ride.pickupAddress} → ${rideDetails.ride.dropoffAddress}",
          style = MaterialTheme.typography.bodySmall,
          color = TextMuted,
        )
        OutlinedTextField(
          value = bidAmount,
          onValueChange = { bidAmount = it },
          label = { Text("Your Fare Offer ($)") },
          prefix = { Text("$") },
          singleLine = true,
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
          modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
          value = notes,
          onValueChange = { notes = it },
          label = { Text("Note to rider (optional)") },
          placeholder = { Text("e.g. 3 mins away, AC on") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
      }
    },
    confirmButton = {
      Button(
        onClick = { onSubmit(bidAmount, notes) },
        colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
      ) {
        Text("Send Offer")
      }
    },
    dismissButton = {
      OutlinedButton(onClick = onDismiss) { Text("Cancel") }
    },
  )
}
