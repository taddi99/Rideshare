package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.DirectionsCar
import androidx.compose.material.icons.outlined.LocalTaxi
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.model.WorkspaceTab
import com.example.ui.components.EmailInboxDialog
import com.example.ui.components.RideshareBottomBar
import com.example.ui.components.RideshareTopBar
import com.example.ui.screens.AdminScreen
import com.example.ui.screens.AuthOtpScreen
import com.example.ui.screens.DriverScreen
import com.example.ui.screens.RiderScreen
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.RedDanger
import com.example.ui.theme.RideshareTheme
import com.example.ui.viewmodel.RideshareViewModel

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    setContent {
      RideshareTheme {
        RideshareAppRoot()
      }
    }
  }
}

@Composable
fun RideshareAppRoot(viewModel: RideshareViewModel = viewModel()) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val snackbarHostState = remember { SnackbarHostState() }
  var showInboxDialog by remember { mutableStateOf(false) }
  var prefillOtpPair by remember { mutableStateOf<Pair<String, String>?>(null) }
  var lastFeedbackIsError by remember { mutableStateOf(false) }

  LaunchedEffect(uiState.feedback?.timestamp) {
    val fb = uiState.feedback
    if (fb != null) {
      lastFeedbackIsError = fb.isError
      snackbarHostState.showSnackbar(fb.message)
      viewModel.clearFeedback()
    }
  }

  val tabIcons =
    remember {
      mapOf(
        WorkspaceTab.AUTH to Icons.Outlined.VerifiedUser,
        WorkspaceTab.RIDER to Icons.Outlined.LocalTaxi,
        WorkspaceTab.DRIVER to Icons.Outlined.DirectionsCar,
        WorkspaceTab.ADMIN to Icons.Outlined.AdminPanelSettings,
      )
    }

  Scaffold(
    modifier = Modifier.fillMaxSize(),
    topBar = {
      RideshareTopBar(
        currentUser = uiState.currentUser,
        unreadEmails = uiState.unreadEmailCount,
        onOpenInbox = {
          viewModel.markInboxRead()
          showInboxDialog = true
        },
        onOpenAccount = { viewModel.selectTab(WorkspaceTab.AUTH) },
      )
    },
    bottomBar = {
      RideshareBottomBar(
        activeTab = uiState.activeTab,
        onSelectTab = viewModel::selectTab,
        tabIcons = tabIcons,
      )
    },
    snackbarHost = {
      SnackbarHost(hostState = snackbarHostState) { data ->
        Snackbar(
          snackbarData = data,
          containerColor = if (lastFeedbackIsError) RedDanger else EmeraldPrimary,
          contentColor = Color.White,
        )
      }
    },
  ) { innerPadding ->
    Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
      if (!uiState.isReady) {
        CircularProgressIndicator(
          color = EmeraldPrimary,
          modifier = Modifier.align(Alignment.Center),
        )
      } else {
        when (uiState.activeTab) {
          WorkspaceTab.AUTH ->
            AuthOtpScreen(
              currentUser = uiState.currentUser,
              allUsers = uiState.allUsers,
              pendingVerificationEmail = uiState.pendingVerificationEmail,
              unreadEmails = uiState.unreadEmailCount,
              prefillOtpCode = prefillOtpPair,
              onConsumePrefillOtp = { prefillOtpPair = null },
              onLogin = viewModel::login,
              onRegister = viewModel::register,
              onVerifyOtp = viewModel::verifyEmailOtp,
              onResendOtp = viewModel::resendOtp,
              onQuickSwitchUser = viewModel::quickSwitchUser,
              onLogout = viewModel::logout,
              onOpenInbox = {
                viewModel.markInboxRead()
                showInboxDialog = true
              },
            )

          WorkspaceTab.RIDER ->
            RiderScreen(
              currentUser = uiState.currentUser,
              savedLocations = uiState.savedLocations,
              riderRides = uiState.riderRides,
              onAddSavedLocation = viewModel::addSavedLocation,
              onDeleteSavedLocation = viewModel::deleteSavedLocation,
              onProposeRide = viewModel::proposeRide,
              onCancelRide = viewModel::cancelRide,
              onAcceptBid = viewModel::acceptBid,
              onSubmitRating = viewModel::submitRating,
              onGoToAuth = { viewModel.selectTab(WorkspaceTab.AUTH) },
            )

          WorkspaceTab.DRIVER ->
            DriverScreen(
              currentUser = uiState.currentUser,
              driverApplication = uiState.driverApplication,
              searchingRides = uiState.searchingRides,
              assignedRides = uiState.driverAssignedRides,
              onSubmitOnboarding = viewModel::submitDriverOnboarding,
              onSubmitBid = viewModel::submitBid,
              onVerifyBoardingPin = viewModel::verifyBoardingPin,
              onCompleteTrip = viewModel::completeTrip,
              onGoToAuth = { viewModel.selectTab(WorkspaceTab.AUTH) },
            )

          WorkspaceTab.ADMIN ->
            AdminScreen(
              currentUser = uiState.currentUser,
              allApplications = uiState.allDriverApplications,
              allPlatformRides = uiState.allPlatformRides,
              onReviewApplication = viewModel::reviewApplication,
              onGoToAuth = { viewModel.selectTab(WorkspaceTab.AUTH) },
            )
        }
      }
    }
  }

  if (showInboxDialog) {
    EmailInboxDialog(
      emails = uiState.emailInbox,
      onUseCode = { email, code ->
        prefillOtpPair = email to code
        viewModel.selectTab(WorkspaceTab.AUTH)
      },
      onDismiss = { showInboxDialog = false },
    )
  }
}
