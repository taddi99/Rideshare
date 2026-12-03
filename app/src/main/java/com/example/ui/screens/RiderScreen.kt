package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DirectionsCar
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.SavedLocationEntity
import com.example.data.local.UserEntity
import com.example.data.model.BidStatus
import com.example.data.model.RideStatus
import com.example.data.model.UserRole
import com.example.data.repository.RideBidDetails
import com.example.data.repository.RideDetails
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
import com.example.ui.theme.SlateSurfaceAlt
import com.example.ui.theme.TabularNumericStyle
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import java.util.Locale

@Composable
fun RiderScreen(
  currentUser: UserEntity?,
  savedLocations: List<SavedLocationEntity>,
  riderRides: List<RideDetails>,
  onAddSavedLocation: (label: String, address: String) -> Unit,
  onDeleteSavedLocation: (Long) -> Unit,
  onProposeRide: (pickup: String, dropoff: String, fare: String) -> Unit,
  onCancelRide: (Long) -> Unit,
  onAcceptBid: (rideId: Long, bidId: Long) -> Unit,
  onSubmitRating: (rideId: Long, score: Int, feedback: String) -> Unit,
  onGoToAuth: () -> Unit,
) {
  val isRider = currentUser != null && UserRole.fromDb(currentUser.role) == UserRole.RIDER

  var pickupAddress by rememberSaveable { mutableStateOf("Samora Machel Ave, Harare") }
  var dropoffAddress by rememberSaveable { mutableStateOf("Avondale Shopping Centre") }
  var proposedFare by rememberSaveable { mutableStateOf("5.00") }
  var showAddPlaceDialog by rememberSaveable { mutableStateOf(false) }
  var targetPlaceForDestination by rememberSaveable { mutableStateOf(true) }

  val activeRide =
    riderRides.firstOrNull {
      val s = RideStatus.fromDb(it.ride.status)
      s == RideStatus.SEARCHING ||
        s == RideStatus.ACCEPTED ||
        s == RideStatus.IN_TRANSIT ||
        (s == RideStatus.COMPLETED && it.rating == null)
    }

  val historyRides =
    riderRides.filter { it.ride.id != activeRide?.ride?.id }

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    if (!isRider) {
      item {
        NoticeBanner(
          title = "Rider Account Required",
          message =
            if (currentUser == null) "Sign in or register as a Rider to propose fares and track trips."
            else "You are signed in as ${UserRole.fromDb(currentUser.role).label}. Switch to a Rider account to book rides.",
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
    } else {
      // Saved Locations Strip
      item {
        RideshareCard {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column {
              SectionHeaderText("Saved Places")
              Text(
                text =
                  if (targetPlaceForDestination) "Tap a place to set Destination"
                  else "Tap a place to set Pickup",
                style = MaterialTheme.typography.bodySmall,
                color = TextMuted,
              )
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
              TextButton(onClick = { targetPlaceForDestination = !targetPlaceForDestination }) {
                Text(
                  text = if (targetPlaceForDestination) "Target: Drop-off" else "Target: Pickup",
                  fontSize = 12.sp,
                  fontWeight = FontWeight.SemiBold,
                  color = EmeraldPrimary,
                )
              }
              IconButton(onClick = { showAddPlaceDialog = true }) {
                Icon(Icons.Outlined.Add, contentDescription = "Add Saved Place", tint = NavyPrimary)
              }
            }
          }
          Spacer(Modifier.height(8.dp))
          if (savedLocations.isEmpty()) {
            Text(
              text = "No saved locations yet. Tap + to add Home or Work.",
              style = MaterialTheme.typography.bodySmall,
              color = TextMuted,
            )
          } else {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              items(savedLocations, key = { it.id }) { loc ->
                Surface(
                  onClick = {
                    if (targetPlaceForDestination) dropoffAddress = loc.address
                    else pickupAddress = loc.address
                  },
                  shape = RoundedCornerShape(10.dp),
                  color = SlateSurfaceAlt,
                  border = BorderStroke(1.dp, BorderHairline),
                ) {
                  Row(
                    modifier = Modifier.padding(start = 10.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                  ) {
                    Icon(
                      imageVector = Icons.Outlined.BookmarkBorder,
                      contentDescription = null,
                      tint = EmeraldPrimary,
                      modifier = Modifier.size(15.dp),
                    )
                    Column {
                      Text(
                        text = loc.label,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary,
                      )
                      Text(
                        text = loc.address,
                        fontSize = 11.sp,
                        color = TextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.width(120.dp),
                      )
                    }
                    IconButton(
                      onClick = { onDeleteSavedLocation(loc.id) },
                      modifier = Modifier.size(28.dp),
                    ) {
                      Icon(
                        Icons.Outlined.Close,
                        contentDescription = "Remove",
                        tint = TextMuted,
                        modifier = Modifier.size(14.dp),
                      )
                    }
                  }
                }
              }
            }
          }
        }
      }

      // Active Ride Workflow Card OR New Proposal Card
      if (activeRide != null) {
        item {
          ActiveRiderTripCard(
            rideDetails = activeRide,
            onCancelRide = onCancelRide,
            onAcceptBid = onAcceptBid,
            onSubmitRating = onSubmitRating,
          )
        }
      } else {
        item {
          RideshareCard {
            SectionHeaderText("Propose Ride & Fare")
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
              value = pickupAddress,
              onValueChange = { pickupAddress = it },
              label = { Text("Pickup Location") },
              leadingIcon = { Icon(Icons.Outlined.LocationOn, contentDescription = null, tint = EmeraldPrimary) },
              singleLine = true,
              modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
              value = dropoffAddress,
              onValueChange = { dropoffAddress = it },
              label = { Text("Destination") },
              leadingIcon = { Icon(Icons.Outlined.LocationOn, contentDescription = null, tint = NavyPrimary) },
              singleLine = true,
              modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
              value = proposedFare,
              onValueChange = { proposedFare = it },
              label = { Text("Offered Fare (USD)") },
              prefix = { Text("$", fontWeight = FontWeight.Bold, color = EmeraldPrimary) },
              singleLine = true,
              textStyle = TabularNumericStyle.copy(fontSize = 17.sp, fontWeight = FontWeight.Bold, color = EmeraldPrimary),
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
              modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(14.dp))
            Button(
              onClick = { onProposeRide(pickupAddress, dropoffAddress, proposedFare) },
              modifier = Modifier.fillMaxWidth().height(48.dp),
              shape = RoundedCornerShape(10.dp),
              colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
            ) {
              Text("Find Driver Offers", fontWeight = FontWeight.Bold)
            }
          }
        }
      }

      // Recent Trips History
      if (historyRides.isNotEmpty()) {
        item {
          Text(
            text = "Recent Trips",
            style = MaterialTheme.typography.titleSmall,
            color = TextMuted,
            modifier = Modifier.padding(top = 4.dp),
          )
        }
        items(historyRides, key = { it.ride.id }) { details ->
          RideshareCard {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              RideStatusTag(RideStatus.fromDb(details.ride.status))
              Text(
                text = formatFare(details.ride.finalAgreedFare ?: details.ride.proposedFare),
                style = TabularNumericStyle,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                color = EmeraldPrimary,
              )
            }
            Spacer(Modifier.height(10.dp))
            RouteTimeline(
              pickup = details.ride.pickupAddress,
              dropoff = details.ride.dropoffAddress,
            )
            if (details.driverUser != null || details.rating != null) {
              Spacer(Modifier.height(10.dp))
              HorizontalDivider(color = BorderHairline)
              Spacer(Modifier.height(8.dp))
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(
                  text =
                    details.driverUser?.let { driver ->
                      val plate = details.vehicle?.licensePlate.orEmpty()
                      if (plate.isNotBlank()) "${driver.fullName} · $plate" else driver.fullName
                    }.orEmpty(),
                  style = MaterialTheme.typography.bodySmall,
                  color = TextMuted,
                )
                if (details.rating != null) {
                  Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    Icon(
                      Icons.Rounded.Star,
                      contentDescription = null,
                      tint = AmberWarning,
                      modifier = Modifier.size(15.dp),
                    )
                    Text(
                      text = "${details.rating.ratingScore}/5",
                      style = TabularNumericStyle,
                      fontSize = 12.sp,
                      fontWeight = FontWeight.Bold,
                      color = TextPrimary,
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

  if (showAddPlaceDialog) {
    AddSavedPlaceDialog(
      onAdd = { label, address ->
        onAddSavedLocation(label, address)
        showAddPlaceDialog = false
      },
      onDismiss = { showAddPlaceDialog = false },
    )
  }
}

@Composable
private fun ActiveRiderTripCard(
  rideDetails: RideDetails,
  onCancelRide: (Long) -> Unit,
  onAcceptBid: (rideId: Long, bidId: Long) -> Unit,
  onSubmitRating: (rideId: Long, score: Int, feedback: String) -> Unit,
) {
  val ride = rideDetails.ride
  val status = RideStatus.fromDb(ride.status)

  Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    RideshareCard {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        RideStatusTag(status)
        Text(
          text =
            "${formatFare(ride.finalAgreedFare ?: ride.proposedFare)} · ${formatRelativeTime(ride.createdAt)}",
          style = TabularNumericStyle,
          fontWeight = FontWeight.Bold,
          fontSize = 14.sp,
          color = EmeraldPrimary,
        )
      }
      Spacer(Modifier.height(12.dp))
      RouteTimeline(pickup = ride.pickupAddress, dropoff = ride.dropoffAddress)

      when (status) {
        RideStatus.SEARCHING -> {
          Spacer(Modifier.height(12.dp))
          LinearProgressIndicator(
            modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)),
            color = EmeraldPrimary,
            trackColor = EmeraldSoft,
          )
          Spacer(Modifier.height(10.dp))
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = "Awaiting driver bids (${rideDetails.bids.size})",
              style = MaterialTheme.typography.bodySmall,
              color = TextMuted,
            )
            TextButton(onClick = { onCancelRide(ride.id) }) {
              Text("Cancel Request", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.SemiBold)
            }
          }
        }

        RideStatus.ACCEPTED -> {
          Spacer(Modifier.height(14.dp))
          // Deep Navy Boarding PIN card matching the blueprint
          Surface(
            shape = RoundedCornerShape(14.dp),
            color = NavyPrimary,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(
              modifier = Modifier.padding(18.dp).fillMaxWidth(),
              horizontalAlignment = Alignment.CenterHorizontally,
            ) {
              Text(
                text = "Boarding PIN",
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color(0xFF94A3B8),
              )
              Spacer(Modifier.height(6.dp))
              Text(
                text = (ride.boardingPin ?: "0000").toCharArray().joinToString(" "),
                style = TabularNumericStyle,
                fontSize = 32.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = 6.sp,
                color = EmeraldLight,
              )
              Spacer(Modifier.height(6.dp))
              Text(
                text = "Share this 4-digit code with your driver upon entering the vehicle.",
                fontSize = 12.sp,
                color = Color(0xFFCBD5E1),
                textAlign = TextAlign.Center,
              )
            }
          }
          rideDetails.driverUser?.let { driver ->
            Spacer(Modifier.height(12.dp))
            AssignedDriverSummary(driver, rideDetails.vehicle?.let { "${it.color} ${it.make} ${it.model} · ${it.licensePlate}" })
          }
        }

        RideStatus.IN_TRANSIT -> {
          Spacer(Modifier.height(14.dp))
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = BlueSoft,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Row(
              modifier = Modifier.padding(14.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Icon(Icons.Outlined.DirectionsCar, contentDescription = null, tint = BlueTransit)
              Column {
                Text(
                  text = "Trip In Transit",
                  fontWeight = FontWeight.Bold,
                  fontSize = 14.sp,
                  color = BlueTransit,
                )
                Text(
                  text = "PIN verified. Heading to ${ride.dropoffAddress}.",
                  fontSize = 12.sp,
                  color = BlueTransit.copy(alpha = 0.9f),
                )
              }
            }
          }
          rideDetails.driverUser?.let { driver ->
            Spacer(Modifier.height(12.dp))
            AssignedDriverSummary(driver, rideDetails.vehicle?.let { "${it.color} ${it.make} ${it.model} · ${it.licensePlate}" })
          }
        }

        RideStatus.COMPLETED -> {
          Spacer(Modifier.height(14.dp))
          RateDriverForm(
            driverName = rideDetails.driverUser?.fullName ?: "Driver",
            agreedFare = ride.finalAgreedFare ?: ride.proposedFare,
            onSubmit = { score, feedback -> onSubmitRating(ride.id, score, feedback) },
          )
        }

        RideStatus.CANCELLED -> Unit
      }
    }

    // Incoming Driver Bids when searching
    if (status == RideStatus.SEARCHING) {
      Text(
        text = "Incoming Driver Offers (${rideDetails.bids.size})",
        style = MaterialTheme.typography.titleSmall,
        color = TextMuted,
      )
      if (rideDetails.bids.isEmpty()) {
        RideshareCard {
          Text(
            text = "No driver bids yet. Approved drivers can accept or counter-offer from the Driver tab.",
            style = MaterialTheme.typography.bodySmall,
            color = TextMuted,
          )
        }
      } else {
        rideDetails.bids.filter { it.bid.status == BidStatus.PENDING.dbValue }.forEach { bidItem ->
          DriverBidCard(
            bidDetails = bidItem,
            proposedFare = ride.proposedFare,
            onAccept = { onAcceptBid(ride.id, bidItem.bid.id) },
          )
        }
      }
    }
  }
}

@Composable
private fun AssignedDriverSummary(driver: UserEntity, vehicleSummary: String?) {
  Surface(
    shape = RoundedCornerShape(10.dp),
    color = SlateSurfaceAlt,
    border = BorderStroke(1.dp, BorderHairline),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(
      modifier = Modifier.padding(12.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column {
        Text(text = driver.fullName, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = TextPrimary)
        if (!vehicleSummary.isNullOrBlank()) {
          Text(text = vehicleSummary, fontSize = 12.sp, color = TextMuted)
        }
      }
      Text(text = driver.phone, style = TabularNumericStyle, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = NavyElevated)
    }
  }
}

@Composable
private fun DriverBidCard(
  bidDetails: RideBidDetails,
  proposedFare: Double,
  onAccept: () -> Unit,
) {
  val vehicleDesc =
    bidDetails.vehicle?.let { "${it.color} ${it.make} ${it.model} · ${it.licensePlate}" } ?: "Verified Vehicle"
  val isCounterOffer = bidDetails.bid.bidAmount != proposedFare

  RideshareCard {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.Top,
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          Text(
            text = bidDetails.driverUser.fullName,
            fontWeight = FontWeight.Bold,
            fontSize = 15.sp,
            color = TextPrimary,
          )
          Icon(Icons.Rounded.Star, contentDescription = null, tint = AmberWarning, modifier = Modifier.size(15.dp))
          Text(
            text = String.format(Locale.US, "%.1f", bidDetails.averageRating),
            style = TabularNumericStyle,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = TextPrimary,
          )
          Text(
            text = "· ${bidDetails.completedTrips} trips",
            style = TabularNumericStyle,
            fontSize = 12.sp,
            color = TextMuted,
          )
        }
        Spacer(Modifier.height(2.dp))
        Text(text = vehicleDesc, fontSize = 12.sp, color = TextMuted)
        if (!bidDetails.bid.notes.isNullOrBlank()) {
          Spacer(Modifier.height(6.dp))
          Text(
            text = "“${bidDetails.bid.notes}”",
            fontSize = 12.sp,
            color = NavyElevated,
          )
        }
      }
      Column(horizontalAlignment = Alignment.End) {
        Text(
          text = formatFare(bidDetails.bid.bidAmount),
          style = TabularNumericStyle,
          fontSize = 18.sp,
          fontWeight = FontWeight.ExtraBold,
          color = EmeraldPrimary,
        )
        Text(
          text = if (isCounterOffer) "Counter-offer" else "Exact offer",
          fontSize = 11.sp,
          color = if (isCounterOffer) AmberWarning else EmeraldPrimary,
          fontWeight = FontWeight.Medium,
        )
      }
    }
    Spacer(Modifier.height(12.dp))
    Button(
      onClick = onAccept,
      modifier = Modifier.fillMaxWidth().height(44.dp),
      shape = RoundedCornerShape(10.dp),
      colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
    ) {
      Text("Accept Offer & Get PIN", fontWeight = FontWeight.Bold, fontSize = 13.sp)
    }
  }
}

@Composable
private fun RateDriverForm(
  driverName: String,
  agreedFare: Double,
  onSubmit: (score: Int, feedback: String) -> Unit,
) {
  var selectedScore by rememberSaveable { mutableIntStateOf(5) }
  var feedbackText by rememberSaveable { mutableStateOf("") }

  Surface(
    shape = RoundedCornerShape(12.dp),
    color = EmeraldSoft,
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(modifier = Modifier.padding(14.dp)) {
      Text(
        text = "Trip Completed · ${formatFare(agreedFare)} Paid",
        fontWeight = FontWeight.Bold,
        fontSize = 14.sp,
        color = EmeraldPrimary,
      )
      Spacer(Modifier.height(4.dp))
      Text(
        text = "Rate your trip with $driverName",
        fontSize = 12.sp,
        color = TextPrimary,
      )
      Spacer(Modifier.height(10.dp))
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (star in 1..5) {
          Icon(
            imageVector = if (star <= selectedScore) Icons.Rounded.Star else Icons.Outlined.Star,
            contentDescription = "$star stars",
            tint = if (star <= selectedScore) AmberWarning else TextMuted,
            modifier = Modifier.size(34.dp).clickable { selectedScore = star },
          )
        }
      }
      Spacer(Modifier.height(10.dp))
      OutlinedTextField(
        value = feedbackText,
        onValueChange = { feedbackText = it },
        label = { Text("Feedback (optional)") },
        singleLine = false,
        maxLines = 3,
        modifier = Modifier.fillMaxWidth(),
      )
      Spacer(Modifier.height(10.dp))
      Button(
        onClick = { onSubmit(selectedScore, feedbackText) },
        modifier = Modifier.fillMaxWidth().height(44.dp),
        shape = RoundedCornerShape(10.dp),
        colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
      ) {
        Text("Submit Rating", fontWeight = FontWeight.Bold)
      }
    }
  }
}

@Composable
private fun AddSavedPlaceDialog(
  onAdd: (label: String, address: String) -> Unit,
  onDismiss: () -> Unit,
) {
  var label by rememberSaveable { mutableStateOf("") }
  var address by rememberSaveable { mutableStateOf("") }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Save Location", fontWeight = FontWeight.Bold) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(
          value = label,
          onValueChange = { label = it },
          label = { Text("Label (e.g. Home, Gym)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
          value = address,
          onValueChange = { address = it },
          label = { Text("Street Address") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
      }
    },
    confirmButton = {
      Button(
        onClick = { onAdd(label, address) },
        colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
      ) {
        Text("Save Place")
      }
    },
    dismissButton = {
      OutlinedButton(onClick = onDismiss) { Text("Cancel") }
    },
  )
}
