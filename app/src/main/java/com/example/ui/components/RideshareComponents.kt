package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DirectionsCar
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.data.local.UserEntity
import com.example.data.model.ApplicationStatus
import com.example.data.model.RideStatus
import com.example.data.model.UserRole
import com.example.data.model.WorkspaceTab
import com.example.data.repository.SimulatedEmail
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
import com.example.ui.theme.TabularNumericStyle
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

fun formatFare(amount: Double): String {
  val format = NumberFormat.getCurrencyInstance(Locale.US)
  return format.format(amount)
}

fun formatRelativeTime(timestamp: Long): String {
  val diffMs = (System.currentTimeMillis() - timestamp).coerceAtLeast(0L)
  val mins = diffMs / 60_000L
  return when {
    mins < 1L -> "Just now"
    mins < 60L -> "${mins}m ago"
    mins < 1440L -> "${mins / 60L}h ago"
    else -> SimpleDateFormat("MMM d", Locale.US).format(Date(timestamp))
  }
}

@Composable
fun RideshareTopBar(
  currentUser: UserEntity?,
  unreadEmails: Int,
  onOpenInbox: () -> Unit,
  onOpenAccount: () -> Unit,
) {
  Surface(color = NavyPrimary, modifier = Modifier.fillMaxWidth()) {
    Row(
      modifier =
        Modifier.fillMaxWidth()
          .statusBarsPadding()
          .padding(horizontal = 16.dp, vertical = 12.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Text(
        text =
          buildAnnotatedString {
            withStyle(SpanStyle(color = Color.White, fontWeight = FontWeight.ExtraBold)) {
              append("Ride")
            }
            withStyle(SpanStyle(color = EmeraldLight, fontWeight = FontWeight.ExtraBold)) {
              append("share")
            }
          },
        fontSize = 21.sp,
        maxLines = 1,
      )

      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Box {
          IconButton(onClick = onOpenInbox) {
            Icon(
              imageVector = Icons.Outlined.Email,
              contentDescription = "Verification Inbox",
              tint = Color.White,
            )
          }
          if (unreadEmails > 0) {
            Box(
              modifier =
                Modifier.align(Alignment.TopEnd)
                  .padding(top = 6.dp, end = 6.dp)
                  .size(16.dp)
                  .clip(CircleShape)
                  .background(EmeraldLight),
              contentAlignment = Alignment.Center,
            ) {
              Text(
                text = unreadEmails.coerceAtMost(9).toString(),
                color = NavyPrimary,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                style = TabularNumericStyle,
              )
            }
          }
        }

        Surface(
          onClick = onOpenAccount,
          color = NavyElevated,
          shape = RoundedCornerShape(8.dp),
          border = BorderStroke(1.dp, Color(0xFF334155)),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Icon(
              imageVector = Icons.Outlined.AccountCircle,
              contentDescription = null,
              tint = EmeraldLight,
              modifier = Modifier.size(16.dp),
            )
            Text(
              text =
                if (currentUser != null) {
                  "${currentUser.fullName.substringBefore(" ")} · ${UserRole.fromDb(currentUser.role).label}"
                } else {
                  "Sign In"
                },
              color = Color.White,
              fontSize = 12.sp,
              fontWeight = FontWeight.SemiBold,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
      }
    }
  }
}

@Composable
fun RideshareBottomBar(
  activeTab: WorkspaceTab,
  onSelectTab: (WorkspaceTab) -> Unit,
  tabIcons: Map<WorkspaceTab, ImageVector>,
) {
  NavigationBar(
    containerColor = MaterialTheme.colorScheme.surface,
    tonalElevation = 0.dp,
    modifier = Modifier.border(width = 1.dp, color = MaterialTheme.colorScheme.outline),
  ) {
    WorkspaceTab.entries.forEach { tab ->
      val selected = activeTab == tab
      NavigationBarItem(
        selected = selected,
        onClick = { onSelectTab(tab) },
        icon = {
          Icon(
            imageVector = tabIcons[tab] ?: Icons.Outlined.AccountCircle,
            contentDescription = tab.label,
          )
        },
        label = {
          Text(
            text = tab.label,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
          )
        },
        colors =
          NavigationBarItemDefaults.colors(
            selectedIconColor = EmeraldPrimary,
            selectedTextColor = EmeraldPrimary,
            indicatorColor = EmeraldSoft,
            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
          ),
      )
    }
  }
}

@Composable
fun RideshareCard(
  modifier: Modifier = Modifier,
  containerColor: Color = MaterialTheme.colorScheme.surface,
  borderColor: Color = MaterialTheme.colorScheme.outline,
  content: @Composable ColumnScope.() -> Unit,
) {
  Surface(
    modifier = modifier.fillMaxWidth(),
    shape = RoundedCornerShape(14.dp),
    color = containerColor,
    border = BorderStroke(1.dp, borderColor),
    shadowElevation = 0.dp,
  ) {
    Column(modifier = Modifier.padding(16.dp), content = content)
  }
}

@Composable
fun SectionHeaderText(text: String, modifier: Modifier = Modifier) {
  Text(
    text = text,
    style = MaterialTheme.typography.titleSmall,
    color = MaterialTheme.colorScheme.onSurface,
    modifier = modifier,
  )
}

@Composable
fun RouteTimeline(pickup: String, dropoff: String, modifier: Modifier = Modifier) {
  Row(modifier = modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      modifier = Modifier.padding(top = 4.dp),
    ) {
      Box(
        modifier =
          Modifier.size(10.dp).clip(CircleShape).background(EmeraldPrimary)
      )
      Box(
        modifier =
          Modifier.width(1.5.dp).height(24.dp).background(BorderHairline)
      )
      Box(
        modifier =
          Modifier.size(10.dp).clip(RoundedCornerShape(2.dp)).background(NavyPrimary)
      )
    }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.weight(1f)) {
      Column {
        Text(
          text = "Pickup",
          style = MaterialTheme.typography.labelSmall,
          color = TextMuted,
        )
        Text(
          text = pickup,
          style = MaterialTheme.typography.bodyMedium,
          fontWeight = FontWeight.Medium,
          color = MaterialTheme.colorScheme.onSurface,
        )
      }
      Column {
        Text(
          text = "Destination",
          style = MaterialTheme.typography.labelSmall,
          color = TextMuted,
        )
        Text(
          text = dropoff,
          style = MaterialTheme.typography.bodyMedium,
          fontWeight = FontWeight.Medium,
          color = MaterialTheme.colorScheme.onSurface,
        )
      }
    }
  }
}

@Composable
fun RideStatusTag(status: RideStatus) {
  val (bg, fg, icon) =
    when (status) {
      RideStatus.SEARCHING -> Triple(AmberSoft, AmberWarning, Icons.Outlined.Search)
      RideStatus.ACCEPTED -> Triple(EmeraldSoft, EmeraldPrimary, Icons.Outlined.CheckCircle)
      RideStatus.IN_TRANSIT -> Triple(BlueSoft, BlueTransit, Icons.Outlined.DirectionsCar)
      RideStatus.COMPLETED -> Triple(EmeraldSoft, EmeraldPrimary, Icons.Outlined.CheckCircle)
      RideStatus.CANCELLED -> Triple(RedSoft, RedDanger, Icons.Outlined.Close)
    }
  StatusChip(label = status.label, background = bg, foreground = fg, icon = icon)
}

@Composable
fun ApplicationStatusTag(status: ApplicationStatus) {
  val (bg, fg, icon) =
    when (status) {
      ApplicationStatus.PENDING -> Triple(AmberSoft, AmberWarning, Icons.Outlined.Schedule)
      ApplicationStatus.APPROVED -> Triple(EmeraldSoft, EmeraldPrimary, Icons.Outlined.CheckCircle)
      ApplicationStatus.REJECTED -> Triple(RedSoft, RedDanger, Icons.Outlined.ErrorOutline)
    }
  StatusChip(label = status.label, background = bg, foreground = fg, icon = icon)
}

@Composable
fun StatusChip(label: String, background: Color, foreground: Color, icon: ImageVector) {
  Row(
    modifier =
      Modifier.clip(RoundedCornerShape(6.dp))
        .background(background)
        .padding(horizontal = 8.dp, vertical = 4.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    Icon(imageVector = icon, contentDescription = null, tint = foreground, modifier = Modifier.size(14.dp))
    Text(
      text = label,
      color = foreground,
      fontSize = 11.sp,
      fontWeight = FontWeight.SemiBold,
      maxLines = 1,
    )
  }
}

@Composable
fun NoticeBanner(
  title: String,
  message: String,
  background: Color = AmberSoft,
  borderColor: Color = AmberBorder,
  foreground: Color = AmberWarning,
  icon: ImageVector = Icons.Outlined.Schedule,
) {
  Surface(
    modifier = Modifier.fillMaxWidth(),
    shape = RoundedCornerShape(12.dp),
    color = background,
    border = BorderStroke(1.dp, borderColor),
  ) {
    Row(
      modifier = Modifier.padding(14.dp),
      horizontalArrangement = Arrangement.spacedBy(10.dp),
      verticalAlignment = Alignment.Top,
    ) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        tint = foreground,
        modifier = Modifier.size(20.dp).padding(top = 1.dp),
      )
      Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(text = title, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = foreground)
        Text(text = message, fontSize = 12.sp, color = foreground.copy(alpha = 0.9f))
      }
    }
  }
}

@Composable
fun EmailInboxDialog(
  emails: List<SimulatedEmail>,
  onUseCode: (email: String, code: String) -> Unit,
  onDismiss: () -> Unit,
) {
  Dialog(onDismissRequest = onDismiss) {
    Surface(
      shape = RoundedCornerShape(16.dp),
      color = MaterialTheme.colorScheme.surface,
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Column(modifier = Modifier.padding(16.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column {
            Text(
              text = "Verification Inbox",
              style = MaterialTheme.typography.titleMedium,
              color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
              text = "6-digit OTP emails sent by Rideshare",
              style = MaterialTheme.typography.bodySmall,
              color = TextMuted,
            )
          }
          IconButton(onClick = onDismiss) {
            Icon(Icons.Outlined.Close, contentDescription = "Close")
          }
        }

        Spacer(Modifier.height(12.dp))

        if (emails.isEmpty()) {
          Box(
            modifier =
              Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .padding(20.dp),
            contentAlignment = Alignment.Center,
          ) {
            Text(
              text = "No verification emails yet. Register a new account to receive a 6-digit code.",
              style = MaterialTheme.typography.bodySmall,
              color = TextMuted,
            )
          }
        } else {
          LazyColumn(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth().height(320.dp),
          ) {
            items(emails, key = { it.id }) { email ->
              Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth(),
              ) {
                Column(modifier = Modifier.padding(12.dp)) {
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                  ) {
                    Text(
                      text = email.recipient,
                      fontSize = 12.sp,
                      fontWeight = FontWeight.SemiBold,
                      color = TextPrimary,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                      modifier = Modifier.weight(1f),
                    )
                    Text(
                      text = formatRelativeTime(email.sentAt),
                      fontSize = 11.sp,
                      color = TextMuted,
                    )
                  }
                  Spacer(Modifier.height(4.dp))
                  Text(
                    text = email.bodyPreview,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextMuted,
                  )
                  Spacer(Modifier.height(10.dp))
                  HorizontalDivider(color = BorderHairline)
                  Spacer(Modifier.height(10.dp))
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    Text(
                      text = email.code.chunked(3).joinToString(" "),
                      style = TabularNumericStyle,
                      fontSize = 20.sp,
                      fontWeight = FontWeight.ExtraBold,
                      letterSpacing = 3.sp,
                      color = EmeraldPrimary,
                    )
                    Button(
                      onClick = {
                        onUseCode(email.recipient, email.code)
                        onDismiss()
                      },
                      colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                      shape = RoundedCornerShape(8.dp),
                    ) {
                      Text("Apply Code", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                  }
                }
              }
            }
          }
        }

        Spacer(Modifier.height(8.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
          TextButton(onClick = onDismiss) { Text("Close") }
        }
      }
    }
  }
}
