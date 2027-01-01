package com.dormcard.android

import android.nfc.NfcAdapter
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.dormcard.android.ui.CardSelectPinScreen
import com.dormcard.android.ui.DormCardTheme
import com.dormcard.android.ui.DormUiState
import com.dormcard.android.ui.DormViewModel
import com.dormcard.android.ui.IndigoPrimary
import com.dormcard.android.ui.LoginScreen
import com.dormcard.android.ui.RedDanger
import com.dormcard.android.ui.StudentHomeScreen

class MainActivity : ComponentActivity() {
    private val vm: DormViewModel by viewModels()
    private var nfcAdapter: NfcAdapter? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        nfcAdapter = NfcAdapter.getDefaultAdapter(this)
        enableEdgeToEdge()
        setContent {
            DormCardTheme {
                val state by vm.uiState.collectAsState()
                val navController = rememberNavController()

                val targetRoute = when {
                    !state.isLoggedIn -> "login"
                    state.mustChangePassword -> "change_password"
                    !state.pinVerified -> "card_select"
                    else -> "home"
                }

                LaunchedEffect(targetRoute) {
                    val current = navController.currentDestination?.route
                    if (current != targetRoute) {
                        navController.navigate(targetRoute) {
                            popUpTo(0) { inclusive = true }
                            launchSingleTop = true
                        }
                    }
                }

                val initialRoute = remember { targetRoute }
                NavHost(navController = navController, startDestination = initialRoute) {
                    composable("login") {
                        LoginScreen(
                            state = state,
                            onLogin = { u, p -> vm.login(u, p) }
                        )
                    }
                    composable("change_password") {
                        ForceChangePasswordScreen(
                            state = state,
                            onSubmit = { oldPw, newPw -> vm.changeAccountPassword(oldPw, newPw) }
                        )
                    }
                    composable("card_select") {
                        CardSelectPinScreen(
                            state = state,
                            onRefreshCards = { vm.loadCards() },
                            onSelectCard = { id -> vm.selectCard(id) },
                            onVerifyPin = { id, pin -> vm.verifyPinAndEnter(id, pin) },
                            onUnblockPuk = { id, puk, newPin -> vm.unblockWithPuk(id, puk, newPin) },
                            onViewReadOnly = { id -> vm.enterReadOnly(id) },
                            onLogout = { vm.logout() }
                        )
                    }
                    composable("home") {
                        StudentHomeScreen(
                            state = state,
                            onRefresh = { vm.loadAllStudentData() },
                            onSwitchCard = { vm.switchCard() },
                            onChangePin = { id, oldPin, newPin -> vm.changePin(id, oldPin, newPin) },
                            onUnblockPuk = { id, puk, newPin -> vm.unblockWithPuk(id, puk, newPin) },
                            onSyncProfileToNfc = { id, pin -> vm.syncProfileToNfcChip(id, pin) },
                            onChangeAccountPassword = { oldPw, newPw -> vm.changeAccountPassword(oldPw, newPw) },
                            onReportLost = { cardId -> vm.reportCardLost(cardId) },
                            onSubmitRequest = { type, note -> vm.submitSupportRequest(type, note) },
                            onCreateTopupOrder = { amount -> vm.createTopupOrder(amount) },
                            onCancelTopupOrder = { id -> vm.cancelTopupOrder(id) },
                            onLoadMoreTransactions = { vm.loadMoreTransactions() },
                            onLoadMoreAccessLogs = { vm.loadMoreAccessLogs() },
                            onShowInfo = { msg -> vm.showInfo(msg) },
                            onLogout = { vm.logout() }
                        )
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        val flags = NfcAdapter.FLAG_READER_NFC_A or
            NfcAdapter.FLAG_READER_NFC_B or
            NfcAdapter.FLAG_READER_SKIP_NDEF_CHECK
        runCatching {
            nfcAdapter?.enableReaderMode(this, { tag -> vm.onNfcTagDetected(tag) }, flags, null)
        }
    }

    override fun onPause() {
        super.onPause()
        runCatching { nfcAdapter?.disableReaderMode(this) }
    }
}

@Composable
private fun ForceChangePasswordScreen(
    state: DormUiState,
    onSubmit: (String, String) -> Unit
) {
    var oldPw by remember { mutableStateOf("") }
    var newPw by remember { mutableStateOf("") }
    Box(
        modifier = Modifier.fillMaxSize().padding(20.dp),
        contentAlignment = Alignment.Center
    ) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White)
        ) {
            Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Đổi mật khẩu lần đầu", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Text("Vui lòng đặt mật khẩu mới để tiếp tục sử dụng.", fontSize = 13.sp, color = Color(0xFF64748B))
                OutlinedTextField(
                    value = oldPw,
                    onValueChange = { oldPw = it },
                    label = { Text("Mật khẩu hiện tại") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = newPw,
                    onValueChange = { newPw = it },
                    label = { Text("Mật khẩu mới") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (!state.error.isNullOrBlank()) {
                    Text(state.error, color = RedDanger, fontSize = 12.sp)
                }
                Button(
                    onClick = { onSubmit(oldPw, newPw) },
                    enabled = !state.isActionLoading && oldPw.isNotBlank() && newPw.length >= 10,
                    modifier = Modifier.fillMaxWidth().height(46.dp),
                    shape = RoundedCornerShape(8.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = IndigoPrimary)
                ) {
                    Text("Lưu mật khẩu mới", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}
