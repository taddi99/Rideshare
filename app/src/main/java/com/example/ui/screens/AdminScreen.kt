package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Info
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import coil.compose.AsyncImage
import com.example.data.local.UserEntity
import com.example.data.model.ApplicationStatus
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
import com.example.ui.components.formatFare
import com.example.ui.components.formatRelativeTime
import com.example.ui.theme.AmberBorder
import com.example.ui.theme.AmberSoft
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.BorderHairline
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.NavyPrimary
import com.example.ui.theme.RedDanger
import com.example.ui.theme.SlateSurfaceAlt
import com.example.ui.theme.TabularNumericStyle
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary

@Composable
fun AdminScreen(
  currentUser: UserEntity?,
  allApplications: List<DriverApplicationDetails>,
  allPlatformRides: List<RideDetails>,
  onReviewApplication: (profileId: Long, approve: Boolean, notes: String?) -> Unit,
  onGoToAuth: () -> Unit,
) {
  val isAdmin = currentUser != null && UserRole.fromDb(currentUser.role) == UserRole.ADMIN
  var adminSectionTrips by rememberSaveable { mutableStateOf(false) }
  var statusFilter by rememberSaveable { mutableStateOf(ApplicationStatus.PENDING) }
  var inspectingApp by remember { mutableStateOf<DriverApplicationDetails?>(null) }

  val pendingCount =
    allApplications.count { it.profile.applicationStatus == ApplicationStatus.PENDING.dbValue }
  val approvedCount =
    allApplications.count { it.profile.applicationStatus == ApplicationStatus.APPROVED.dbValue }
  val activeTripsCount =
    allPlatformRides.count {
      val s = RideStatus.fromDb(it.ride.status)
      s == RideStatus.SEARCHING || s == RideStatus.ACCEPTED || s == RideStatus.IN_TRANSIT
    }
  val completedVolume =
    allPlatformRides
      .filter { it.ride.status == RideStatus.COMPLETED.dbValue }
      .sumOf { it.ride.finalAgreedFare ?: it.ride.proposedFare }

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    if (!isAdmin) {
      item {
        NoticeBanner(
          title = "Admin Portal Restricted",
          message =
            if (currentUser == null) "Sign in as Platform Admin to inspect driver documents and approve applications."
            else "You are signed in as ${UserRole.fromDb(currentUser.role).label}. Switch to the Admin account in Auth & OTP.",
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
      // KPI Strip
      item {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            AdminKpiCell(
              label = "Pending Drivers",
              value = pendingCount.toString(),
              accent = if (pendingCount > 0) AmberWarning else TextPrimary,
              modifier = Modifier.weight(1f),
            )
            AdminKpiCell(
              label = "Approved Drivers",
              value = approvedCount.toString(),
              accent = EmeraldPrimary,
              modifier = Modifier.weight(1f),
            )
          }
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            AdminKpiCell(
              label = "Active Trips",
              value = activeTripsCount.toString(),
              accent = NavyPrimary,
              modifier = Modifier.weight(1f),
            )
            AdminKpiCell(
              label = "Completed Volume",
              value = formatFare(completedVolume),
              accent = EmeraldPrimary,
              modifier = Modifier.weight(1f),
            )
          }
        }
      }

      // Section Switcher: Applications vs Trip Monitor
      item {
        Row(
          modifier =
            Modifier.fillMaxWidth()
              .clip(RoundedCornerShape(10.dp))
              .background(SlateSurfaceAlt)
              .padding(4.dp),
          horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          SegmentedTabButton(
            label = "Driver Applications ($pendingCount)",
            selected = !adminSectionTrips,
            onClick = { adminSectionTrips = false },
            modifier = Modifier.weight(1f),
          )
          SegmentedTabButton(
            label = "Trip Monitor (${allPlatformRides.size})",
            selected = adminSectionTrips,
            onClick = { adminSectionTrips = true },
            modifier = Modifier.weight(1f),
          )
        }
      }

      if (!adminSectionTrips) {
        // Application Status Filter
        item {
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            ApplicationStatus.entries.forEach { statusOption ->
              val selected = statusFilter == statusOption
              val count = allApplications.count { it.profile.applicationStatus == statusOption.dbValue }
              Surface(
                onClick = { statusFilter = statusOption },
                shape = RoundedCornerShape(8.dp),
                color = if (selected) NavyPrimary else Color.White,
                border = BorderStroke(1.dp, if (selected) NavyPrimary else BorderHairline),
                modifier = Modifier.weight(1f),
              ) {
                Text(
                  text = "${statusOption.label.substringBefore(" ")} ($count)",
                  style = TabularNumericStyle,
                  fontSize = 12.sp,
                  fontWeight = FontWeight.SemiBold,
                  color = if (selected) Color.White else TextPrimary,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                  modifier = Modifier.padding(vertical = 9.dp, horizontal = 8.dp),
                )
              }
            }
          }
        }

        val filteredApps =
          allApplications.filter { it.profile.applicationStatus == statusFilter.dbValue }

        if (filteredApps.isEmpty()) {
          item {
            RideshareCard {
              Text(
                text = "No ${statusFilter.label.lowercase()} driver applications.",
                style = MaterialTheme.typography.bodySmall,
                color = TextMuted,
              )
            }
          }
        } else {
          items(filteredApps, key = { it.profile.id }) { app ->
            RideshareCard {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
              ) {
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = app.user.fullName,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    color = TextPrimary,
                  )
                  val v = app.vehicle
                  Text(
                    text =
                      if (v != null) "${v.color} ${v.make} ${v.model} (${v.licensePlate})"
                      else "No vehicle data",
                    fontSize = 12.sp,
                    color = TextMuted,
                  )
                  Spacer(Modifier.height(4.dp))
                  Text(
                    text =
                      "Submitted ${formatRelativeTime(app.profile.submittedAt)} · ${app.documents.size} docs attached",
                    style = TabularNumericStyle.copy(fontSize = 11.sp, color = TextMuted),
                  )
                }
                ApplicationStatusTag(ApplicationStatus.fromDb(app.profile.applicationStatus))
              }

              if (!app.profile.reviewNotes.isNullOrBlank()) {
                Spacer(Modifier.height(8.dp))
                Text(
                  text = "Notes: ${app.profile.reviewNotes}",
                  fontSize = 12.sp,
                  color = TextMuted,
                )
              }

              Spacer(Modifier.height(12.dp))
              Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
              ) {
                OutlinedButton(
                  onClick = { inspectingApp = app },
                  modifier = Modifier.weight(1f).height(42.dp),
                  shape = RoundedCornerShape(10.dp),
                  border = BorderStroke(1.dp, BorderHairline),
                ) {
                  Text("Inspect Docs", fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                }
                if (statusFilter == ApplicationStatus.PENDING) {
                  Button(
                    onClick = { onReviewApplication(app.profile.id, true, "Verified by Admin.") },
                    modifier = Modifier.weight(1f).height(42.dp),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                  ) {
                    Text("Approve", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                  }
                  Button(
                    onClick = { inspectingApp = app },
                    modifier = Modifier.weight(0.9f).height(42.dp),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = RedDanger),
                  ) {
                    Text("Reject", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                  }
                }
              }
            }
          }
        }
      } else {
        // Platform Trip Monitor
        if (allPlatformRides.isEmpty()) {
          item {
            RideshareCard {
              Text(
                text = "No platform trips recorded yet.",
                style = MaterialTheme.typography.bodySmall,
                color = TextMuted,
              )
            }
          }
        } else {
          items(allPlatformRides, key = { it.ride.id }) { details ->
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
                  fontSize = 16.sp,
                  fontWeight = FontWeight.ExtraBold,
                  color = EmeraldPrimary,
                )
              }
              Spacer(Modifier.height(10.dp))
              RouteTimeline(
                pickup = details.ride.pickupAddress,
                dropoff = details.ride.dropoffAddress,
              )
              Spacer(Modifier.height(10.dp))
              HorizontalDivider(color = BorderHairline)
              Spacer(Modifier.height(8.dp))
              DetailRow("Rider", details.rider.fullName)
              DetailRow(
                "Driver",
                details.driverUser?.let { d ->
                  val plate = details.vehicle?.licensePlate
                  if (plate != null) "${d.fullName} ($plate)" else d.fullName
                } ?: "Awaiting bids (${details.bids.size})",
              )
              if (!details.ride.boardingPin.isNullOrBlank()) {
                DetailRow("Boarding PIN", details.ride.boardingPin)
              }
            }
          }
        }
      }
    }
  }

  inspectingApp?.let { app ->
    InspectApplicationDialog(
      app = app,
      onApprove = { notes ->
        onReviewApplication(app.profile.id, true, notes)
        inspectingApp = null
      },
      onReject = { notes ->
        onReviewApplication(app.profile.id, false, notes)
        inspectingApp = null
      },
      onDismiss = { inspectingApp = null },
    )
  }
}

@Composable
private fun AdminKpiCell(
  label: String,
  value: String,
  accent: Color,
  modifier: Modifier = Modifier,
) {
  RideshareCard(modifier = modifier) {
    Text(text = label, fontSize = 11.sp, color = TextMuted, fontWeight = FontWeight.Medium)
    Spacer(Modifier.height(4.dp))
    Text(
      text = value,
      style = TabularNumericStyle,
      fontSize = 22.sp,
      fontWeight = FontWeight.ExtraBold,
      color = accent,
      maxLines = 1,
    )
  }
}

@Composable
private fun InspectApplicationDialog(
  app: DriverApplicationDetails,
  onApprove: (notes: String?) -> Unit,
  onReject: (notes: String?) -> Unit,
  onDismiss: () -> Unit,
) {
  var reviewNotes by rememberSaveable(app.profile.id) {
    mutableStateOf(app.profile.reviewNotes ?: "")
  }

  Dialog(onDismissRequest = onDismiss) {
    Surface(
      shape = RoundedCornerShape(16.dp),
      color = MaterialTheme.colorScheme.surface,
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Column(modifier = Modifier.padding(16.dp).verticalScroll(rememberScrollState())) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(text = app.user.fullName, style = MaterialTheme.typography.titleMedium)
            Text(
              text = "${app.user.email} · ${app.user.phone}",
              style = MaterialTheme.typography.bodySmall,
              color = TextMuted,
            )
          }
          ApplicationStatusTag(ApplicationStatus.fromDb(app.profile.applicationStatus))
        }

        Spacer(Modifier.height(12.dp))
        HorizontalDivider(color = BorderHairline)
        Spacer(Modifier.height(10.dp))

        DetailRow("Address", app.profile.physicalAddress)
        DetailRow("ID (${IdType.fromDb(app.profile.idType).label})", app.profile.idNumber)
        DetailRow("License No.", app.profile.licenseNumber)
        DetailRow("Emergency", "${app.profile.emergencyContactName} (${app.profile.emergencyContactPhone})")
        app.vehicle?.let { v ->
          DetailRow("Vehicle", "${v.color} ${v.make} ${v.model} (${v.productionYear})")
          DetailRow("Plate / Seats", "${v.licensePlate} · ${v.seatingCapacity} seats")
        }

        Spacer(Modifier.height(12.dp))
        Text(
          text = "Verification Documents (${app.documents.size})",
          fontSize = 13.sp,
          fontWeight = FontWeight.Bold,
          color = TextPrimary,
        )
        Spacer(Modifier.height(6.dp))

        if (app.documents.isEmpty()) {
          Text(
            text = "No documents uploaded.",
            style = MaterialTheme.typography.bodySmall,
            color = TextMuted,
          )
        } else {
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            app.documents.forEach { doc ->
              Surface(
                shape = RoundedCornerShape(8.dp),
                color = SlateSurfaceAlt,
                border = BorderStroke(1.dp, BorderHairline),
                modifier = Modifier.fillMaxWidth(),
              ) {
                Row(
                  modifier = Modifier.padding(10.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                  if (doc.fileUrl.startsWith("content://")) {
                    AsyncImage(
                      model = doc.fileUrl,
                      contentDescription = doc.documentType,
                      contentScale = ContentScale.Crop,
                      modifier = Modifier.size(44.dp).clip(RoundedCornerShape(6.dp)),
                    )
                  } else {
                    Icon(
                      Icons.Outlined.Description,
                      contentDescription = null,
                      tint = EmeraldPrimary,
                      modifier = Modifier.size(22.dp),
                    )
                  }
                  Column(modifier = Modifier.weight(1f)) {
                    Text(
                      text = DocumentType.fromDb(doc.documentType).label,
                      fontSize = 12.sp,
                      fontWeight = FontWeight.SemiBold,
                      color = TextPrimary,
                    )
                    Text(
                      text = doc.fileUrl.substringAfterLast('/'),
                      fontSize = 11.sp,
                      color = TextMuted,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                  }
                }
              }
            }
          }
        }

        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
          value = reviewNotes,
          onValueChange = { reviewNotes = it },
          label = { Text("Admin Review Notes (optional)") },
          placeholder = { Text("e.g. Documents verified / Blurry ID photo") },
          maxLines = 3,
          modifier = Modifier.fillMaxWidth(),
        )

        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
          Button(
            onClick = { onReject(reviewNotes) },
            modifier = Modifier.weight(1f).height(44.dp),
            shape = RoundedCornerShape(10.dp),
            colors = ButtonDefaults.buttonColors(containerColor = RedDanger),
          ) {
            Text("Reject", fontWeight = FontWeight.Bold)
          }
          Button(
            onClick = { onApprove(reviewNotes) },
            modifier = Modifier.weight(1f).height(44.dp),
            shape = RoundedCornerShape(10.dp),
            colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
          ) {
            Text("Approve", fontWeight = FontWeight.Bold)
          }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
          TextButton(onClick = onDismiss) { Text("Close") }
        }
      }
    }
  }
}
