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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.MarkEmailUnread
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.SwapHoriz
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.UserEntity
import com.example.data.model.UserRole
import com.example.ui.components.RideshareCard
import com.example.ui.components.SectionHeaderText
import com.example.ui.components.StatusChip
import com.example.ui.theme.BorderHairline
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.EmeraldSoft
import com.example.ui.theme.NavyPrimary
import com.example.ui.theme.SlateSurfaceAlt
import com.example.ui.theme.TabularNumericStyle
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary

@Composable
fun AuthOtpScreen(
  currentUser: UserEntity?,
  allUsers: List<UserEntity>,
  pendingVerificationEmail: String,
  unreadEmails: Int,
  prefillOtpCode: Pair<String, String>?,
  onConsumePrefillOtp: () -> Unit,
  onLogin: (email: String, password: String) -> Unit,
  onRegister: (fullName: String, email: String, phone: String, password: String, role: UserRole) -> Unit,
  onVerifyOtp: (email: String, code: String) -> Unit,
  onResendOtp: (email: String) -> Unit,
  onQuickSwitchUser: (UserEntity) -> Unit,
  onLogout: () -> Unit,
  onOpenInbox: () -> Unit,
) {
  var authModeIsRegister by rememberSaveable { mutableStateOf(false) }

  // Login fields
  var loginEmail by rememberSaveable { mutableStateOf("tadiwa.rider@rideshare.app") }
  var loginPassword by rememberSaveable { mutableStateOf("Rideshare2026!") }

  // Register fields
  var regFullName by rememberSaveable { mutableStateOf("") }
  var regEmail by rememberSaveable { mutableStateOf("") }
  var regPhone by rememberSaveable { mutableStateOf("") }
  var regPassword by rememberSaveable { mutableStateOf("") }
  var regRole by rememberSaveable { mutableStateOf(UserRole.RIDER) }

  // OTP fields
  var otpEmail by rememberSaveable { mutableStateOf("") }
  var otpCode by rememberSaveable { mutableStateOf("") }

  LaunchedEffect(pendingVerificationEmail) {
    if (pendingVerificationEmail.isNotBlank()) {
      otpEmail = pendingVerificationEmail
    }
  }

  LaunchedEffect(prefillOtpCode) {
    if (prefillOtpCode != null) {
      otpEmail = prefillOtpCode.first
      otpCode = prefillOtpCode.second
      onConsumePrefillOtp()
    }
  }

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    if (currentUser != null) {
      item {
        RideshareCard {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = "Active Session",
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted,
              )
              Spacer(Modifier.height(2.dp))
              Text(
                text = currentUser.fullName,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
              )
              Text(
                text = "${currentUser.email} · ${currentUser.phone}",
                style = MaterialTheme.typography.bodySmall,
                color = TextMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
            StatusChip(
              label = UserRole.fromDb(currentUser.role).label,
              background = EmeraldSoft,
              foreground = EmeraldPrimary,
              icon = Icons.Outlined.CheckCircle,
            )
          }
          Spacer(Modifier.height(12.dp))
          OutlinedButton(
            onClick = onLogout,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(1.dp, BorderHairline),
          ) {
            Icon(Icons.AutoMirrored.Outlined.Logout, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text("Sign Out", fontWeight = FontWeight.SemiBold)
          }
        }
      }
    }

    // Quick Role / Demo Account Switcher
    item {
      RideshareCard {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column {
            SectionHeaderText("Quick Role Switcher")
            Text(
              text = "Test Rider, Driver, and Admin journeys instantly",
              style = MaterialTheme.typography.bodySmall,
              color = TextMuted,
            )
          }
          Icon(Icons.Outlined.SwapHoriz, contentDescription = null, tint = EmeraldPrimary)
        }
        Spacer(Modifier.height(12.dp))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          allUsers.filter { it.isEmailVerified }.forEach { user ->
            val isCurrent = currentUser?.id == user.id
            val role = UserRole.fromDb(user.role)
            Surface(
              onClick = { onQuickSwitchUser(user) },
              shape = RoundedCornerShape(10.dp),
              color = if (isCurrent) EmeraldSoft else SlateSurfaceAlt,
              border = BorderStroke(1.dp, if (isCurrent) EmeraldPrimary else BorderHairline),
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
                  Icon(
                    imageVector = Icons.Outlined.Person,
                    contentDescription = null,
                    tint = if (isCurrent) EmeraldPrimary else TextMuted,
                    modifier = Modifier.size(18.dp),
                  )
                  Column {
                    Text(
                      text = user.fullName,
                      fontWeight = FontWeight.SemiBold,
                      fontSize = 13.sp,
                      color = TextPrimary,
                    )
                    Text(
                      text = user.email,
                      fontSize = 11.sp,
                      color = TextMuted,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                  }
                }
                Text(
                  text = if (isCurrent) "${role.label} (Active)" else role.label,
                  fontSize = 11.sp,
                  fontWeight = FontWeight.Bold,
                  color = if (isCurrent) EmeraldPrimary else NavyPrimary,
                )
              }
            }
          }
        }
      }
    }

    // Sign Up / Log In Card
    item {
      RideshareCard {
        Row(
          modifier =
            Modifier.fillMaxWidth()
              .clip(RoundedCornerShape(10.dp))
              .background(SlateSurfaceAlt)
              .padding(4.dp),
          horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          SegmentedTabButton(
            label = "Log In",
            selected = !authModeIsRegister,
            onClick = { authModeIsRegister = false },
            modifier = Modifier.weight(1f),
          )
          SegmentedTabButton(
            label = "Register",
            selected = authModeIsRegister,
            onClick = { authModeIsRegister = true },
            modifier = Modifier.weight(1f),
          )
        }

        Spacer(Modifier.height(14.dp))

        if (!authModeIsRegister) {
          SectionHeaderText("Sign In with Email")
          Spacer(Modifier.height(10.dp))
          OutlinedTextField(
            value = loginEmail,
            onValueChange = { loginEmail = it },
            label = { Text("Email Address") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
            modifier = Modifier.fillMaxWidth(),
          )
          Spacer(Modifier.height(10.dp))
          OutlinedTextField(
            value = loginPassword,
            onValueChange = { loginPassword = it },
            label = { Text("Password") },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            modifier = Modifier.fillMaxWidth(),
          )
          Spacer(Modifier.height(14.dp))
          Button(
            onClick = { onLogin(loginEmail, loginPassword) },
            modifier = Modifier.fillMaxWidth().height(48.dp),
            shape = RoundedCornerShape(10.dp),
            colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
          ) {
            Text("Log In", fontWeight = FontWeight.Bold)
          }
        } else {
          SectionHeaderText("Create Account & Send Email OTP")
          Spacer(Modifier.height(10.dp))

          // Role selector (Rider / Driver)
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            listOf(UserRole.RIDER, UserRole.DRIVER).forEach { roleOption ->
              val selected = regRole == roleOption
              Surface(
                onClick = { regRole = roleOption },
                shape = RoundedCornerShape(10.dp),
                color = if (selected) EmeraldSoft else SlateSurfaceAlt,
                border = BorderStroke(1.dp, if (selected) EmeraldPrimary else BorderHairline),
                modifier = Modifier.weight(1f),
              ) {
                Text(
                  text = "Register as ${roleOption.label}",
                  textAlign = TextAlign.Center,
                  fontSize = 12.sp,
                  fontWeight = FontWeight.SemiBold,
                  color = if (selected) EmeraldPrimary else TextPrimary,
                  modifier = Modifier.padding(vertical = 10.dp, horizontal = 8.dp),
                )
              }
            }
          }

          Spacer(Modifier.height(10.dp))
          OutlinedTextField(
            value = regFullName,
            onValueChange = { regFullName = it },
            label = { Text("Full Name") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )
          Spacer(Modifier.height(8.dp))
          OutlinedTextField(
            value = regEmail,
            onValueChange = { regEmail = it },
            label = { Text("Email Address") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
            modifier = Modifier.fillMaxWidth(),
          )
          Spacer(Modifier.height(8.dp))
          OutlinedTextField(
            value = regPhone,
            onValueChange = { regPhone = it },
            label = { Text("Phone Number") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
            modifier = Modifier.fillMaxWidth(),
          )
          Spacer(Modifier.height(8.dp))
          OutlinedTextField(
            value = regPassword,
            onValueChange = { regPassword = it },
            label = { Text("Password (min 6 chars)") },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            modifier = Modifier.fillMaxWidth(),
          )
          Spacer(Modifier.height(14.dp))
          Button(
            onClick = { onRegister(regFullName, regEmail, regPhone, regPassword, regRole) },
            modifier = Modifier.fillMaxWidth().height(48.dp),
            shape = RoundedCornerShape(10.dp),
            colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
          ) {
            Text("Send 6-Digit Email Code", fontWeight = FontWeight.Bold)
          }
        }
      }
    }

    // 6-Digit Email Verification Code Card
    item {
      RideshareCard {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            SectionHeaderText("Email Verification Code")
            Text(
              text = "Enter the 6-digit code from your Verification Inbox",
              style = MaterialTheme.typography.bodySmall,
              color = TextMuted,
            )
          }
          TextButton(onClick = onOpenInbox) {
            Icon(
              imageVector = if (unreadEmails > 0) Icons.Outlined.MarkEmailUnread else Icons.Outlined.Email,
              contentDescription = null,
              tint = EmeraldPrimary,
              modifier = Modifier.size(16.dp),
            )
            Spacer(Modifier.width(4.dp))
            Text(
              text = if (unreadEmails > 0) "Inbox ($unreadEmails)" else "Inbox",
              color = EmeraldPrimary,
              fontWeight = FontWeight.SemiBold,
            )
          }
        }

        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
          value = otpEmail,
          onValueChange = { otpEmail = it },
          label = { Text("Account Email") },
          singleLine = true,
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
          modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(10.dp))

        // 6-digit visual OTP display + clean numeric input
        OutlinedTextField(
          value = otpCode,
          onValueChange = { input ->
            val digits = input.filter { it.isDigit() }.take(6)
            otpCode = digits
          },
          label = { Text("6-Digit Verification Code") },
          placeholder = { Text("e.g. 482915") },
          singleLine = true,
          textStyle = TabularNumericStyle.copy(fontSize = 18.sp, fontWeight = FontWeight.Bold, letterSpacing = 4.sp),
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
          modifier = Modifier.fillMaxWidth(),
        )

        Spacer(Modifier.height(8.dp))
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          for (idx in 0 until 6) {
            val ch = otpCode.getOrNull(idx)?.toString() ?: ""
            Box(
              modifier =
                Modifier.weight(1f)
                  .height(44.dp)
                  .clip(RoundedCornerShape(8.dp))
                  .background(if (ch.isNotEmpty()) EmeraldSoft else SlateSurfaceAlt)
                  .clickable { /* Focus handled via field above */ },
              contentAlignment = Alignment.Center,
            ) {
              Text(
                text = ch.ifEmpty { "·" },
                style = TabularNumericStyle,
                fontSize = 18.sp,
                fontWeight = FontWeight.ExtraBold,
                color = if (ch.isNotEmpty()) EmeraldPrimary else TextMuted,
              )
            }
          }
        }

        Spacer(Modifier.height(12.dp))
        HorizontalDivider(color = BorderHairline)
        Spacer(Modifier.height(12.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
          OutlinedButton(
            onClick = { onResendOtp(otpEmail) },
            modifier = Modifier.weight(1f).height(46.dp),
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(1.dp, BorderHairline),
          ) {
            Text("Resend Code", fontWeight = FontWeight.SemiBold, maxLines = 1)
          }
          Button(
            onClick = { onVerifyOtp(otpEmail, otpCode) },
            modifier = Modifier.weight(1.3f).height(46.dp),
            shape = RoundedCornerShape(10.dp),
            colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary),
          ) {
            Text("Verify Email", fontWeight = FontWeight.Bold, maxLines = 1)
          }
        }
      }
    }
  }
}

@Composable
fun SegmentedTabButton(
  label: String,
  selected: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    onClick = onClick,
    shape = RoundedCornerShape(8.dp),
    color = if (selected) Color.White else Color.Transparent,
    shadowElevation = 0.dp,
    border = if (selected) BorderStroke(1.dp, BorderHairline) else null,
    modifier = modifier.height(38.dp),
  ) {
    Box(contentAlignment = Alignment.Center) {
      Text(
        text = label,
        fontSize = 13.sp,
        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
        color = if (selected) TextPrimary else TextMuted,
        maxLines = 1,
      )
    }
  }
}
