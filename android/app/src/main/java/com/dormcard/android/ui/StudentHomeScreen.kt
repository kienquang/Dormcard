package com.dormcard.android.ui

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.AddCard
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.DoorFront
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Nfc
import androidx.compose.material.icons.filled.Receipt
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.ReportProblem
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dormcard.android.data.AccessEventDto
import com.dormcard.android.data.CardViewDto
import com.dormcard.android.data.InvoiceDto
import com.dormcard.android.data.NfcCardClient
import com.dormcard.android.data.StudentDto
import com.dormcard.android.data.SupportRequestDto
import com.dormcard.android.data.TopupOrderDto
import com.dormcard.android.data.TransactionDto
import com.dormcard.android.data.VirtualCardApplet

private fun formatVnd(amount: Long): String = DisplayFormatters.formatVnd(amount)
private fun formatEpoch(epochSec: Long): String = DisplayFormatters.formatEpoch(epochSec)
private fun formatDateStr(iso: String?): String = DisplayFormatters.formatDateStr(iso)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StudentHomeScreen(
    state: DormUiState,
    onRefresh: () -> Unit,
    onSwitchCard: () -> Unit,
    onChangePin: (cardId: String, oldPin: String, newPin: String) -> Unit,
    onUnblockPuk: (cardId: String, puk: String, newPin: String) -> Unit,
    onSyncProfileToNfc: (cardId: String, pin: String) -> Unit,
    onChangeAccountPassword: (oldPw: String, newPw: String) -> Unit,
    onReportLost: (cardId: String) -> Unit,
    onSubmitRequest: (type: String, note: String) -> Unit,
    onCreateTopupOrder: (amount: Long) -> Unit,
    onCancelTopupOrder: (id: Long) -> Unit,
    onLoadMoreTransactions: () -> Unit,
    onLoadMoreAccessLogs: () -> Unit,
    onShowInfo: (String) -> Unit,
    onLogout: () -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) }

    var showChangePinDialog by remember { mutableStateOf(false) }
    var showUnblockPukDialog by remember { mutableStateOf(false) }
    var showNfcSyncDialog by remember { mutableStateOf(false) }
    var showChangeAccountPwDialog by remember { mutableStateOf(false) }
    var showLostDialog by remember { mutableStateOf(false) }
    var showRequestDialog by remember { mutableStateOf(false) }
    var showTopupDialog by remember { mutableStateOf(false) }

    var oldPinInput by remember { mutableStateOf("") }
    var newPinInput by remember { mutableStateOf("") }
    var confirmPinInput by remember { mutableStateOf("") }
    var pinDialogError by remember { mutableStateOf<String?>(null) }

    var nfcSyncPinInput by remember { mutableStateOf("") }

    var oldAccountPwInput by remember { mutableStateOf("") }
    var newAccountPwInput by remember { mutableStateOf("") }
    var confirmAccountPwInput by remember { mutableStateOf("") }
    var accountPwError by remember { mutableStateOf<String?>(null) }

    var pukInput by remember { mutableStateOf("") }
    var pukNewPinInput by remember { mutableStateOf("") }

    var requestType by remember { mutableStateOf("UPDATE_PROFILE") }
    var requestNote by remember { mutableStateOf("") }
    var topupAmountStr by remember { mutableStateOf("200000") }

    val selectedCard = state.cards.find { it.cardId == state.selectedCardId } ?: state.cards.firstOrNull()
    val chipStatus = selectedCard?.let { state.chipStatuses[it.cardId] }
    val nfcBalance = selectedCard?.let { state.nfcBalances[it.cardId] }
    val nfcProfile = selectedCard?.let { state.nfcProfiles[it.cardId] }

    Scaffold(
        containerColor = SlateBg,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("DormCard KTX", fontSize = 17.sp, fontWeight = FontWeight.Bold)
                        Text(
                            text = selectedCard?.cardId ?: state.profile?.studentCode ?: "",
                            fontSize = 12.sp,
                            fontFamily = FontFamily.Monospace,
                            color = Color(0xFF64748B)
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.White),
                actions = {
                    IconButton(onClick = onSwitchCard) {
                        Icon(Icons.Default.SwapHoriz, contentDescription = "Đổi thẻ")
                    }
                    IconButton(onClick = onRefresh, enabled = !state.isLoading) {
                        Icon(Icons.Default.Refresh, contentDescription = "Tải lại")
                    }
                    IconButton(onClick = onLogout) {
                        Icon(Icons.AutoMirrored.Filled.ExitToApp, contentDescription = "Đăng xuất")
                    }
                }
            )
        },
        bottomBar = {
            NavigationBar(containerColor = Color.White) {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    icon = { Icon(Icons.Default.CreditCard, contentDescription = null) },
                    label = { Text("Thẻ") }
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    icon = { Icon(Icons.AutoMirrored.Filled.ReceiptLong, contentDescription = null) },
                    label = { Text("Giao dịch") }
                )
                NavigationBarItem(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    icon = { Icon(Icons.Default.DoorFront, contentDescription = null) },
                    label = { Text("Ra/Vào") }
                )
                NavigationBarItem(
                    selected = selectedTab == 3,
                    onClick = { selectedTab = 3 },
                    icon = { Icon(Icons.Default.Receipt, contentDescription = null) },
                    label = { Text("Khoản thu") }
                )
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp)
        ) {
            if (!state.error.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(10.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFFFEF2F2), RoundedCornerShape(8.dp))
                        .padding(12.dp)
                ) {
                    Text(state.error, color = RedDanger, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                }
            }

            if (!state.infoMessage.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(10.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFFF0FDF4), RoundedCornerShape(8.dp))
                        .padding(12.dp)
                ) {
                    Text(state.infoMessage, color = EmeraldOk, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                }
            }

            if (state.isLoading && state.profile == null) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = IndigoPrimary)
                }
            } else {
                PullToRefreshBox(
                    isRefreshing = state.isLoading,
                    onRefresh = onRefresh,
                    modifier = Modifier.fillMaxSize()
                ) {
                    when (selectedTab) {
                        0 -> CardAndProfileTab(
                            profile = state.profile,
                            photoBitmap = state.photoBitmap ?: state.nfcPhotoBitmap,
                            card = selectedCard,
                            chip = chipStatus,
                            nfcBalance = nfcBalance,
                            nfcProfile = nfcProfile,
                            chipSyncMode = state.chipSyncMode,
                            isActionLoading = state.isActionLoading,
                            onOpenChangePin = {
                                oldPinInput = ""
                                newPinInput = ""
                                confirmPinInput = ""
                                pinDialogError = null
                                showChangePinDialog = true
                            },
                            onOpenUnblockPuk = {
                                pukInput = ""
                                pukNewPinInput = ""
                                showUnblockPukDialog = true
                            },
                            onOpenSyncToNfc = {
                                nfcSyncPinInput = ""
                                showNfcSyncDialog = true
                            },
                            onOpenLostDialog = { showLostDialog = true },
                            onOpenRequestProfileUpdate = {
                                requestType = "UPDATE_PROFILE"
                                requestNote = ""
                                showRequestDialog = true
                            },
                            onOpenChangeAccountPw = {
                                oldAccountPwInput = ""
                                newAccountPwInput = ""
                                confirmAccountPwInput = ""
                                accountPwError = null
                                showChangeAccountPwDialog = true
                            }
                        )

                        1 -> TransactionsTab(
                            transactions = state.transactions,
                            total = state.transactionsTotal,
                            isLoadingMore = state.isLoadingMoreTx,
                            onLoadMore = onLoadMoreTransactions
                        )
                        2 -> AccessLogsTab(
                            logs = state.accessLogs,
                            total = state.accessLogsTotal,
                            isLoadingMore = state.isLoadingMoreAccess,
                            onLoadMore = onLoadMoreAccessLogs
                        )
                        3 -> BillingAndSupportTab(
                            invoices = state.invoices,
                            card = selectedCard,
                            studentCode = state.profile?.studentCode,
                            topupOrders = state.topupOrders,
                            requests = state.supportRequests,
                            onOpenTopup = {
                                topupAmountStr = "200000"
                                showTopupDialog = true
                            },
                            onCancelTopup = onCancelTopupOrder,
                            onCopyReference = { ref -> onShowInfo("Đã sao chép mã nộp tiền: $ref") },
                            onOpenSupportRequest = {
                                requestType = "OTHER"
                                requestNote = ""
                                showRequestDialog = true
                            }
                        )
                    }
                }
            }
        }
    }

    if (showChangePinDialog && selectedCard != null) {
        var showOldPin by remember { mutableStateOf(false) }
        var showNewPin by remember { mutableStateOf(false) }
        var showConfirmPin by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { showChangePinDialog = false },
            containerColor = Color.White,
            shape = RoundedCornerShape(16.dp),
            title = { Text("Đổi mã PIN thẻ", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = oldPinInput,
                        onValueChange = { oldPinInput = it.filter { c -> c.isDigit() }.take(6) },
                        label = { Text("PIN hiện tại") },
                        trailingIcon = {
                            IconButton(onClick = { showOldPin = !showOldPin }) {
                                Icon(
                                    imageVector = if (showOldPin) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                    contentDescription = if (showOldPin) "Ẩn PIN" else "Hiện PIN"
                                )
                            }
                        },
                        visualTransformation = if (showOldPin) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        singleLine = true,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = newPinInput,
                        onValueChange = { newPinInput = it.filter { c -> c.isDigit() }.take(6) },
                        label = { Text("PIN mới") },
                        trailingIcon = {
                            IconButton(onClick = { showNewPin = !showNewPin }) {
                                Icon(
                                    imageVector = if (showNewPin) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                    contentDescription = if (showNewPin) "Ẩn PIN" else "Hiện PIN"
                                )
                            }
                        },
                        visualTransformation = if (showNewPin) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        singleLine = true,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = confirmPinInput,
                        onValueChange = { confirmPinInput = it.filter { c -> c.isDigit() }.take(6) },
                        label = { Text("Nhập lại PIN mới") },
                        trailingIcon = {
                            IconButton(onClick = { showConfirmPin = !showConfirmPin }) {
                                Icon(
                                    imageVector = if (showConfirmPin) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                    contentDescription = if (showConfirmPin) "Ẩn PIN" else "Hiện PIN"
                                )
                            }
                        },
                        visualTransformation = if (showConfirmPin) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        singleLine = true,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (!pinDialogError.isNullOrBlank()) {
                        Text(pinDialogError!!, color = RedDanger, fontSize = 12.sp)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (newPinInput != confirmPinInput) {
                            pinDialogError = "PIN mới nhập lại không khớp."
                            return@Button
                        }
                        val op = oldPinInput
                        val np = newPinInput
                        oldPinInput = ""
                        newPinInput = ""
                        confirmPinInput = ""
                        showChangePinDialog = false
                        onChangePin(selectedCard.cardId, op, np)
                    },
                    enabled = oldPinInput.length == 6 && newPinInput.length == 6 && confirmPinInput.length == 6,
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = IndigoPrimary)
                ) { Text("Đổi PIN") }
            },
            dismissButton = {
                TextButton(onClick = { showChangePinDialog = false }) { Text("Hủy") }
            }
        )
    }

    if (showUnblockPukDialog && selectedCard != null) {
        var showPuk by remember { mutableStateOf(false) }
        var showPukNewPin by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { showUnblockPukDialog = false },
            containerColor = Color.White,
            shape = RoundedCornerShape(16.dp),
            title = { Text("Mở khóa PIN bằng PUK", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        "Còn ${chipStatus?.pukTriesRemaining ?: 10}/10 lần thử PUK.",
                        fontSize = 12.sp,
                        color = Color(0xFF475569)
                    )
                    OutlinedTextField(
                        value = pukInput,
                        onValueChange = { pukInput = it.filter { c -> c.isDigit() }.take(8) },
                        label = { Text("Mã PUK") },
                        trailingIcon = {
                            IconButton(onClick = { showPuk = !showPuk }) {
                                Icon(
                                    imageVector = if (showPuk) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                    contentDescription = if (showPuk) "Ẩn PUK" else "Hiện PUK"
                                )
                            }
                        },
                        visualTransformation = if (showPuk) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        singleLine = true,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = pukNewPinInput,
                        onValueChange = { pukNewPinInput = it.filter { c -> c.isDigit() }.take(6) },
                        label = { Text("Mã PIN mới") },
                        trailingIcon = {
                            IconButton(onClick = { showPukNewPin = !showPukNewPin }) {
                                Icon(
                                    imageVector = if (showPukNewPin) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                    contentDescription = if (showPukNewPin) "Ẩn PIN" else "Hiện PIN"
                                )
                            }
                        },
                        visualTransformation = if (showPukNewPin) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        singleLine = true,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val p = pukInput
                        val np = pukNewPinInput
                        pukInput = ""
                        pukNewPinInput = ""
                        showUnblockPukDialog = false
                        onUnblockPuk(selectedCard.cardId, p, np)
                    },
                    enabled = pukInput.length == 8 && pukNewPinInput.length == 6,
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = IndigoPrimary)
                ) { Text("Mở khóa thẻ") }
            },
            dismissButton = {
                TextButton(onClick = { showUnblockPukDialog = false }) { Text("Hủy") }
            }
        )
    }

    if (showNfcSyncDialog && selectedCard != null) {
        var showSyncPin by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { showNfcSyncDialog = false },
            containerColor = Color.White,
            shape = RoundedCornerShape(16.dp),
            title = { Text("Đồng bộ hồ sơ xuống thẻ NFC", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Giữ thẻ NFC sát mặt lưng điện thoại và nhập mã PIN để cập nhật họ tên, lớp và ảnh thẻ từ máy chủ xuống thẻ.",
                        fontSize = 12.sp,
                        color = Color(0xFF475569)
                    )
                    OutlinedTextField(
                        value = nfcSyncPinInput,
                        onValueChange = { nfcSyncPinInput = it.filter { c -> c.isDigit() }.take(6) },
                        label = { Text("Mã PIN") },
                        trailingIcon = {
                            IconButton(onClick = { showSyncPin = !showSyncPin }) {
                                Icon(
                                    imageVector = if (showSyncPin) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                    contentDescription = if (showSyncPin) "Ẩn PIN" else "Hiện PIN"
                                )
                            }
                        },
                        visualTransformation = if (showSyncPin) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        singleLine = true,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val pin = nfcSyncPinInput
                        nfcSyncPinInput = ""
                        showNfcSyncDialog = false
                        onSyncProfileToNfc(selectedCard.cardId, pin)
                    },
                    enabled = nfcSyncPinInput.length == 6,
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = IndigoPrimary)
                ) { Text("Đồng bộ ngay") }
            },
            dismissButton = {
                TextButton(onClick = { showNfcSyncDialog = false }) { Text("Hủy") }
            }
        )
    }

    if (showLostDialog && selectedCard != null) {
        AlertDialog(
            onDismissRequest = { showLostDialog = false },
            containerColor = Color.White,
            shape = RoundedCornerShape(16.dp),
            title = { Text("Báo mất thẻ", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "Thẻ ${selectedCard.cardId} sẽ bị khóa ngay lập tức để ngăn sử dụng trái phép.",
                    fontSize = 13.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showLostDialog = false
                        onReportLost(selectedCard.cardId)
                    },
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = RedDanger)
                ) { Text("Xác nhận báo mất") }
            },
            dismissButton = {
                TextButton(onClick = { showLostDialog = false }) { Text("Hủy") }
            }
        )
    }

    if (showRequestDialog) {
        AlertDialog(
            onDismissRequest = { showRequestDialog = false },
            containerColor = Color.White,
            shape = RoundedCornerShape(16.dp),
            title = { Text("Gửi yêu cầu hỗ trợ", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = translateRequestType(requestType),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = IndigoPrimary
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("UPDATE_PROFILE" to "Sửa hồ sơ", "REISSUE_CARD" to "Cấp lại thẻ", "UNLOCK_PIN" to "Mở PIN").forEach { (code, label) ->
                            OutlinedButton(
                                onClick = { requestType = code },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                border = BorderStroke(1.dp, if (requestType == code) IndigoPrimary else Color(0xFFCBD5E1))
                            ) {
                                Text(label, fontSize = 11.sp)
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("CHANGE_ROOM" to "Đổi phòng", "EXTEND_CONTRACT" to "Gia hạn HĐ", "OTHER" to "Khác").forEach { (code, label) ->
                            OutlinedButton(
                                onClick = { requestType = code },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                border = BorderStroke(1.dp, if (requestType == code) IndigoPrimary else Color(0xFFCBD5E1))
                            ) {
                                Text(label, fontSize = 11.sp)
                            }
                        }
                    }
                    OutlinedTextField(
                        value = requestNote,
                        onValueChange = { requestNote = it.take(500) },
                        label = { Text("Nội dung yêu cầu") },
                        minLines = 3,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showRequestDialog = false
                        onSubmitRequest(requestType, requestNote)
                    },
                    enabled = requestNote.isNotBlank(),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = IndigoPrimary)
                ) { Text("Gửi yêu cầu") }
            },
            dismissButton = {
                TextButton(onClick = { showRequestDialog = false }) { Text("Hủy") }
            }
        )
    }

    if (showTopupDialog) {
        AlertDialog(
            onDismissRequest = { showTopupDialog = false },
            containerColor = Color.White,
            shape = RoundedCornerShape(16.dp),
            title = { Text("Tạo lệnh nạp tiền", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = topupAmountStr,
                        onValueChange = { topupAmountStr = it.filter { c -> c.isDigit() } },
                        label = { Text("Số tiền nạp (₫)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val amt = topupAmountStr.toLongOrNull() ?: 0L
                        showTopupDialog = false
                        onCreateTopupOrder(amt)
                    },
                    enabled = (topupAmountStr.toLongOrNull() ?: 0L) >= 10_000L,
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = IndigoPrimary)
                ) { Text("Tạo lệnh nạp") }
            },
            dismissButton = {
                TextButton(onClick = { showTopupDialog = false }) { Text("Hủy") }
            }
        )
    }

    if (showChangeAccountPwDialog) {
        var showOldPw by remember { mutableStateOf(false) }
        var showNewPw by remember { mutableStateOf(false) }
        var showConfirmPw by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { showChangeAccountPwDialog = false },
            containerColor = Color.White,
            shape = RoundedCornerShape(16.dp),
            title = { Text("Đổi mật khẩu tài khoản", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = oldAccountPwInput,
                        onValueChange = { oldAccountPwInput = it },
                        label = { Text("Mật khẩu hiện tại") },
                        trailingIcon = {
                            IconButton(onClick = { showOldPw = !showOldPw }) {
                                Icon(
                                    imageVector = if (showOldPw) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                    contentDescription = if (showOldPw) "Ẩn mật khẩu" else "Hiện mật khẩu"
                                )
                            }
                        },
                        visualTransformation = if (showOldPw) VisualTransformation.None else PasswordVisualTransformation(),
                        singleLine = true,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = newAccountPwInput,
                        onValueChange = { newAccountPwInput = it },
                        label = { Text("Mật khẩu mới") },
                        trailingIcon = {
                            IconButton(onClick = { showNewPw = !showNewPw }) {
                                Icon(
                                    imageVector = if (showNewPw) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                    contentDescription = if (showNewPw) "Ẩn mật khẩu" else "Hiện mật khẩu"
                                )
                            }
                        },
                        visualTransformation = if (showNewPw) VisualTransformation.None else PasswordVisualTransformation(),
                        singleLine = true,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = confirmAccountPwInput,
                        onValueChange = { confirmAccountPwInput = it },
                        label = { Text("Nhập lại mật khẩu mới") },
                        trailingIcon = {
                            IconButton(onClick = { showConfirmPw = !showConfirmPw }) {
                                Icon(
                                    imageVector = if (showConfirmPw) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                    contentDescription = if (showConfirmPw) "Ẩn mật khẩu" else "Hiện mật khẩu"
                                )
                            }
                        },
                        visualTransformation = if (showConfirmPw) VisualTransformation.None else PasswordVisualTransformation(),
                        singleLine = true,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (!accountPwError.isNullOrBlank()) {
                        Text(accountPwError!!, color = RedDanger, fontSize = 12.sp)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (newAccountPwInput.length < 10 || newAccountPwInput.length > 72) {
                            accountPwError = "Mật khẩu mới phải từ 10 đến 72 ký tự."
                            return@Button
                        }
                        if (newAccountPwInput != confirmAccountPwInput) {
                            accountPwError = "Mật khẩu mới nhập lại không khớp."
                            return@Button
                        }
                        val op = oldAccountPwInput
                        val np = newAccountPwInput
                        oldAccountPwInput = ""
                        newAccountPwInput = ""
                        confirmAccountPwInput = ""
                        showChangeAccountPwDialog = false
                        onChangeAccountPassword(op, np)
                    },
                    enabled = oldAccountPwInput.isNotBlank() && newAccountPwInput.length >= 10 && confirmAccountPwInput.isNotBlank(),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = IndigoPrimary)
                ) { Text("Lưu mật khẩu") }
            },
            dismissButton = {
                TextButton(onClick = { showChangeAccountPwDialog = false }) { Text("Hủy") }
            }
        )
    }
}

@Composable
private fun CardAndProfileTab(
    profile: StudentDto?,
    photoBitmap: Bitmap?,
    card: CardViewDto?,
    chip: VirtualCardApplet.ChipStatus?,
    nfcBalance: NfcCardClient.NfcBalance?,
    nfcProfile: NfcCardClient.NfcProfile?,
    chipSyncMode: String,
    isActionLoading: Boolean,
    onOpenChangePin: () -> Unit,
    onOpenUnblockPuk: () -> Unit,
    onOpenSyncToNfc: () -> Unit,
    onOpenLostDialog: () -> Unit,
    onOpenRequestProfileUpdate: () -> Unit,
    onOpenChangeAccountPw: () -> Unit
) {
    LazyColumn(
        contentPadding = PaddingValues(vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(10.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF0F172A))
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF1E293B)),
                                contentAlignment = Alignment.Center
                            ) {
                                if (photoBitmap != null) {
                                    Image(
                                        bitmap = photoBitmap.asImageBitmap(),
                                        contentDescription = profile?.fullName,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else {
                                    Text(
                                        text = (profile?.fullName ?: "S").take(1).uppercase(),
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 18.sp
                                    )
                                }
                            }
                            Column {
                                Text(
                                    text = profile?.fullName ?: "Sinh viên",
                                    fontSize = 16.sp,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = buildString {
                                        append(profile?.studentCode ?: "")
                                        if (!profile?.roomCode.isNullOrBlank()) append(" • ${profile?.roomCode}")
                                    },
                                    fontSize = 12.sp,
                                    fontFamily = FontFamily.Monospace,
                                    color = Color(0xFFCBD5E1)
                                )
                            }
                        }
                        if (card != null) {
                            CardStatePill(card)
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Bottom
                    ) {
                        Column {
                            Text(
                                text = "SỐ DƯ VÍ THẺ",
                                fontSize = 10.sp,
                                color = Color(0xFF94A3B8)
                            )
                            Text(
                                text = formatVnd(card?.balance ?: 0L),
                                fontSize = 24.sp,
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            )
                            if (nfcBalance != null) {
                                Text(
                                    text = "Trên thẻ NFC: ${formatVnd(nfcBalance.balance)}",
                                    fontSize = 11.sp,
                                    color = if (card != null && nfcBalance.balance != card.balance) Color(0xFFFDE68A) else Color(0xFF86EFAC)
                                )
                            }
                        }
                        Text(
                            text = card?.cardId ?: "Chưa cấp thẻ",
                            fontSize = 12.sp,
                            fontFamily = FontFamily.Monospace,
                            color = Color(0xFFE2E8F0),
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }

        if (card != null) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.dp, Color(0xFFE2E8F0))
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("Bảo mật thẻ", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        InfoRow(
                            "Chế độ thẻ",
                            if (chipSyncMode == "NFC") "Thẻ NFC" else "Thẻ trên ứng dụng"
                        )
                        InfoRow("Số lần giao dịch", "#${card.lastCounter}")
                        if (nfcBalance != null) {
                            InfoRow(
                                "Số dư trên thẻ NFC",
                                formatVnd(nfcBalance.balance)
                            )
                        }
                        InfoRow("Giờ giới nghiêm", DisplayFormatters.formatCurfew(card.curfewStart, card.curfewEnd))
                        InfoRow("Hạn ra/vào cổng", DisplayFormatters.formatEpochDate(card.accessExpiresAt))
                        InfoRow("Lượt thử PIN còn lại", "${chip?.pinTriesRemaining ?: 3} / 3")
                        InfoRow("Lượt thử PUK còn lại", "${chip?.pukTriesRemaining ?: 10} / 10")
                        InfoRow("Trạng thái báo mất", if (card.blacklisted) "Đã báo mất" else "Bình thường")
                        InfoRow("Đối soát sổ cái", if (card.needsReconciliation) "Cần kiểm tra" else "Khớp")

                        Spacer(modifier = Modifier.height(4.dp))

                        if (card.state != VirtualCardApplet.STATE_TERMINATED && !card.blacklisted) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = onOpenChangePin,
                                    enabled = !isActionLoading && card.state == VirtualCardApplet.STATE_ACTIVE,
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Icon(Icons.Default.Key, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.size(4.dp))
                                    Text("Đổi PIN", fontSize = 12.sp)
                                }
                                OutlinedButton(
                                    onClick = onOpenUnblockPuk,
                                    enabled = !isActionLoading,
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Icon(Icons.Default.LockOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.size(4.dp))
                                    Text("Mở bằng PUK", fontSize = 12.sp)
                                }
                            }

                            Button(
                                onClick = onOpenLostDialog,
                                enabled = !isActionLoading,
                                modifier = Modifier.fillMaxWidth().height(44.dp),
                                shape = RoundedCornerShape(8.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = RedDanger)
                            ) {
                                Icon(Icons.Default.ReportProblem, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.size(6.dp))
                                Text("Báo mất thẻ khẩn cấp", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                            }
                        }
                    }
                }
            }
        }

        if (profile != null) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.dp, Color(0xFFE2E8F0))
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Hồ sơ sinh viên", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            TextButton(onClick = onOpenRequestProfileUpdate) {
                                Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.size(4.dp))
                                Text("Yêu cầu sửa", fontSize = 12.sp)
                            }
                        }
                        InfoRow("Mã sinh viên", profile.studentCode)
                        InfoRow("Ngày sinh", formatDateStr(profile.dateOfBirth))
                        InfoRow("Lớp", profile.className ?: "—")
                        InfoRow("Tòa / Phòng", "${profile.buildingCode ?: "—"} / ${profile.roomCode ?: "Chưa xếp"}")
                        InfoRow("Hạn hợp đồng", formatDateStr(profile.contractEnd))
                        Spacer(modifier = Modifier.height(4.dp))
                        OutlinedButton(
                            onClick = onOpenChangeAccountPw,
                            enabled = !isActionLoading,
                            modifier = Modifier.fillMaxWidth().height(42.dp),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Icon(Icons.Default.Key, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.size(6.dp))
                            Text("Đổi mật khẩu tài khoản", fontSize = 12.sp)
                        }
                    }
                }
            }
        }

        val comparisonRows = DisplayFormatters.compareChipWithServer(card, profile, nfcBalance, nfcProfile)
        if (comparisonRows.isNotEmpty()) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.dp, Color(0xFFC7D2FE))
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Default.Nfc, contentDescription = null, tint = IndigoPrimary, modifier = Modifier.size(18.dp))
                            Text("Đối chiếu thẻ NFC và máy chủ", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = IndigoPrimary)
                        }
                        comparisonRows.forEach { row ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(row.label, fontSize = 12.sp, color = Color(0xFF64748B))
                                    Text(
                                        text = if (row.matches) row.chipValue else "Thẻ: ${row.chipValue} · Máy chủ: ${row.serverValue}",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = SlateText
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .background(
                                            if (row.matches) Color(0xFFF0FDF4) else Color(0xFFFFFBEB),
                                            RoundedCornerShape(4.dp)
                                        )
                                        .padding(horizontal = 7.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = if (row.matches) "Khớp" else "Lệch",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (row.matches) EmeraldOk else AmberWarn
                                    )
                                }
                            }
                        }
                        if (chipSyncMode == "NFC" && card != null && card.state == VirtualCardApplet.STATE_ACTIVE && !card.blacklisted) {
                            Spacer(modifier = Modifier.height(2.dp))
                            OutlinedButton(
                                onClick = onOpenSyncToNfc,
                                enabled = !isActionLoading,
                                modifier = Modifier.fillMaxWidth().height(42.dp),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Icon(Icons.Default.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.size(6.dp))
                                Text("Đồng bộ hồ sơ & ảnh xuống thẻ NFC", fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
        } else if (card != null) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.dp, Color(0xFFE2E8F0))
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Default.Nfc, contentDescription = null, tint = IndigoPrimary, modifier = Modifier.size(20.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Kiểm tra & đối chiếu thẻ NFC", fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = SlateText)
                            Text(
                                "Chạm thẻ vật lý vào mặt lưng điện thoại để đọc số dư, đối chiếu hoặc đồng bộ hồ sơ trực tiếp.",
                                fontSize = 11.sp,
                                color = Color(0xFF64748B)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TransactionsTab(
    transactions: List<TransactionDto>,
    total: Long,
    isLoadingMore: Boolean,
    onLoadMore: () -> Unit
) {
    var filter by remember { mutableIntStateOf(0) } // 0 = Tất cả, 1 = Nạp tiền, 2 = Thanh toán
    val summary = remember(transactions) { DisplayFormatters.summarizeTransactions(transactions) }
    val filtered = remember(transactions, filter) {
        when (filter) {
            1 -> transactions.filter { it.type == 1 }
            2 -> transactions.filter { it.type != 1 }
            else -> transactions
        }
    }

    LazyColumn(
        contentPadding = PaddingValues(vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (transactions.isNotEmpty()) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.dp, Color(0xFFE2E8F0))
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text("Tổng nạp", fontSize = 11.sp, color = Color(0xFF64748B))
                            Text("+${formatVnd(summary.totalTopup)}", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = EmeraldOk)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("Tổng chi", fontSize = 11.sp, color = Color(0xFF64748B))
                            Text("-${formatVnd(summary.totalSpend)}", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = SlateText)
                        }
                    }
                }
            }
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = filter == 0, onClick = { filter = 0 }, label = { Text("Tất cả", fontSize = 12.sp) })
                FilterChip(selected = filter == 1, onClick = { filter = 1 }, label = { Text("Nạp tiền", fontSize = 12.sp) })
                FilterChip(selected = filter == 2, onClick = { filter = 2 }, label = { Text("Thanh toán", fontSize = 12.sp) })
            }
        }

        if (filtered.isEmpty()) {
            item {
                Box(modifier = Modifier.fillMaxWidth().padding(vertical = 36.dp), contentAlignment = Alignment.Center) {
                    Text("Chưa có giao dịch phù hợp.", color = Color(0xFF64748B), fontSize = 14.sp)
                }
            }
        } else {
            items(filtered, key = { it.id }) { tx ->
                val isTopup = tx.type == 1
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(8.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.dp, Color(0xFFE2E8F0))
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(translateServiceCode(tx.serviceCode, tx.type), fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                            Text(
                                "Quầy #${tx.terminalId} · ${formatEpoch(tx.timestamp)}",
                                fontSize = 11.sp,
                                color = Color(0xFF64748B)
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                "${if (isTopup) "+" else "-"}${formatVnd(tx.amount)}",
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                color = if (isTopup) EmeraldOk else SlateText
                            )
                            Text("Còn: ${formatVnd(tx.balanceAfter)}", fontSize = 11.sp, color = Color(0xFF64748B))
                        }
                    }
                }
            }
        }
        if (transactions.size < total) {
            item {
                OutlinedButton(
                    onClick = onLoadMore,
                    enabled = !isLoadingMore,
                    modifier = Modifier.fillMaxWidth().height(42.dp),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        if (isLoadingMore) "Đang tải..." else "Tải thêm (${transactions.size}/$total)",
                        fontSize = 12.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun AccessLogsTab(
    logs: List<AccessEventDto>,
    total: Long,
    isLoadingMore: Boolean,
    onLoadMore: () -> Unit
) {
    var filter by remember { mutableIntStateOf(0) } // 0 = Tất cả, 1 = Hợp lệ, 2 = Vi phạm giới nghiêm
    val violationCount = remember(logs) { logs.count { it.result == 1 } }
    val filtered = remember(logs, filter) {
        when (filter) {
            1 -> logs.filter { it.result != 1 }
            2 -> logs.filter { it.result == 1 }
            else -> logs
        }
    }

    LazyColumn(
        contentPadding = PaddingValues(vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = filter == 0, onClick = { filter = 0 }, label = { Text("Tất cả", fontSize = 12.sp) })
                FilterChip(selected = filter == 1, onClick = { filter = 1 }, label = { Text("Hợp lệ", fontSize = 12.sp) })
                FilterChip(
                    selected = filter == 2,
                    onClick = { filter = 2 },
                    label = { Text(if (violationCount > 0) "Vi phạm ($violationCount)" else "Vi phạm", fontSize = 12.sp) }
                )
            }
        }

        if (filtered.isEmpty()) {
            item {
                Box(modifier = Modifier.fillMaxWidth().padding(vertical = 36.dp), contentAlignment = Alignment.Center) {
                    Text("Chưa có lượt ra/vào phù hợp.", color = Color(0xFF64748B), fontSize = 14.sp)
                }
            }
        } else {
            items(filtered, key = { "${it.cardId}-${it.sequence}-${it.timestamp}" }) { log ->
                val violation = log.result == 1
                val badgeBg = if (violation) Color(0xFFFFFBEB) else Color(0xFFF0FDF4)
                val badgeFg = if (violation) AmberWarn else EmeraldOk
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(8.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.dp, if (violation) AmberWarn.copy(alpha = 0.5f) else Color(0xFFE2E8F0))
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                "${if (log.direction == 1) "Vào KTX" else "Ra KTX"} — Cổng #${log.gateId}",
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 14.sp
                            )
                            Text(formatEpoch(log.timestamp), fontSize = 11.sp, color = Color(0xFF64748B))
                        }
                        Box(
                            modifier = Modifier
                                .background(badgeBg, RoundedCornerShape(4.dp))
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = if (violation) "Quá giờ giới nghiêm" else "Hợp lệ",
                                color = badgeFg,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }
        if (logs.size < total) {
            item {
                OutlinedButton(
                    onClick = onLoadMore,
                    enabled = !isLoadingMore,
                    modifier = Modifier.fillMaxWidth().height(42.dp),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        if (isLoadingMore) "Đang tải..." else "Tải thêm (${logs.size}/$total)",
                        fontSize = 12.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun BillingAndSupportTab(
    invoices: List<InvoiceDto>,
    card: CardViewDto?,
    studentCode: String?,
    topupOrders: List<TopupOrderDto>,
    requests: List<SupportRequestDto>,
    onOpenTopup: () -> Unit,
    onCancelTopup: (Long) -> Unit,
    onCopyReference: (String) -> Unit,
    onOpenSupportRequest: () -> Unit
) {
    val clipboard = LocalClipboardManager.current
    var invoiceFilter by remember { mutableIntStateOf(0) } // 0 = Tất cả, 1 = Chưa đóng, 2 = Đã đóng
    val unpaidSummary = DisplayFormatters.summarizeUnpaidInvoices(invoices, card)
    val sortedInvoices = remember(invoices, invoiceFilter) {
        val base = invoices.sortedWith(compareBy<InvoiceDto> { it.paid }.thenBy { it.period })
        when (invoiceFilter) {
            1 -> base.filterNot { it.paid }
            2 -> base.filter { it.paid }
            else -> base
        }
    }

    LazyColumn(
        contentPadding = PaddingValues(vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onOpenTopup,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(8.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = IndigoPrimary)
                ) {
                    Icon(Icons.Default.AddCard, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.size(6.dp))
                    Text("Tạo lệnh nạp", fontSize = 12.sp)
                }
                OutlinedButton(
                    onClick = onOpenSupportRequest,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Icon(Icons.Default.SupportAgent, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.size(6.dp))
                    Text("Gửi hỗ trợ", fontSize = 12.sp)
                }
            }
        }

        if (unpaidSummary.count > 0) {
            item {
                val bg = if (unpaidSummary.isEnough) Color(0xFFF0FDF4) else Color(0xFFFFFBEB)
                val border = if (unpaidSummary.isEnough) EmeraldOk.copy(alpha = 0.4f) else AmberWarn.copy(alpha = 0.5f)
                val titleColor = if (unpaidSummary.isEnough) EmeraldOk else AmberWarn
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(8.dp),
                    colors = CardDefaults.cardColors(containerColor = bg),
                    border = BorderStroke(1.dp, border)
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "Chưa đóng ${unpaidSummary.count} khoản · Tổng ${formatVnd(unpaidSummary.totalAmount)}",
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            color = titleColor
                        )
                        Text(
                            text = unpaidSummary.hint,
                            fontSize = 12.sp,
                            color = SlateText
                        )
                    }
                }
            }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Khoản thu KTX (${invoices.size})", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = invoiceFilter == 0, onClick = { invoiceFilter = 0 }, label = { Text("Tất cả", fontSize = 12.sp) })
                    FilterChip(selected = invoiceFilter == 1, onClick = { invoiceFilter = 1 }, label = { Text("Chưa đóng", fontSize = 12.sp) })
                    FilterChip(selected = invoiceFilter == 2, onClick = { invoiceFilter = 2 }, label = { Text("Đã đóng", fontSize = 12.sp) })
                }
            }
        }
        if (sortedInvoices.isEmpty()) {
            item { Text("Không có khoản thu phù hợp.", fontSize = 13.sp, color = Color(0xFF64748B)) }
        } else {
            items(sortedInvoices, key = { "inv-${it.id}" }) { inv ->
                val meterLine = DisplayFormatters.formatMeterSummary(inv.detail)
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(8.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.dp, Color(0xFFE2E8F0))
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("${translateInvoiceKind(inv.kind)} · Kỳ ${inv.period}", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                            if (meterLine != null) {
                                Text(
                                    text = meterLine,
                                    fontSize = 11.sp,
                                    color = Color(0xFF64748B)
                                )
                            }
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(formatVnd(inv.amount), fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            Text(
                                text = if (inv.paid) "Đã đóng" else "Chưa đóng",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (inv.paid) EmeraldOk else AmberWarn
                            )
                        }
                    }
                }
            }
        }

        if (topupOrders.isNotEmpty()) {
            item { Text("Lệnh nạp tiền (${topupOrders.size})", fontWeight = FontWeight.Bold, fontSize = 14.sp) }
            items(topupOrders, key = { "ord-${it.id}" }) { ord ->
                val refText = DisplayFormatters.topupOrderReference(ord, studentCode)
                val statusLabel = DisplayFormatters.translateOrderStatus(ord.status)
                val statusColor = when (ord.status) {
                    "APPLIED" -> EmeraldOk
                    "CANCELLED" -> RedDanger
                    "PAID", "APPLYING" -> IndigoPrimary
                    else -> AmberWarn
                }
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(8.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.dp, Color(0xFFE2E8F0))
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "$refText · ${formatVnd(ord.amount)}",
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.sp
                            )
                            Text(
                                text = statusLabel,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = statusColor
                            )
                            val meta = buildString {
                                if (!ord.createdAt.isNullOrBlank()) {
                                    append(DisplayFormatters.formatIsoTimestamp(ord.createdAt))
                                }
                                if (!ord.appliedCard.isNullOrBlank()) {
                                    if (isNotEmpty()) append(" · ")
                                    append("Thẻ ${ord.appliedCard}")
                                }
                            }
                            if (meta.isNotEmpty()) {
                                Text(meta, fontSize = 11.sp, color = Color(0xFF64748B))
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = {
                                    clipboard.setText(AnnotatedString(refText))
                                    onCopyReference(refText)
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ContentCopy,
                                    contentDescription = "Sao chép mã nạp tiền",
                                    tint = IndigoPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            if (ord.status == "WAITING_PAYMENT") {
                                TextButton(onClick = { onCancelTopup(ord.id) }) {
                                    Text("Hủy lệnh", color = RedDanger, fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }
            }
        }

        if (requests.isNotEmpty()) {
            item { Text("Yêu cầu hỗ trợ (${requests.size})", fontWeight = FontWeight.Bold, fontSize = 14.sp) }
            items(requests, key = { "req-${it.id}" }) { r ->
                val reqStatusColor = when (r.status) {
                    "DONE" -> EmeraldOk
                    "REJECTED" -> RedDanger
                    "APPROVED" -> IndigoPrimary
                    else -> AmberWarn
                }
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(8.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.dp, Color(0xFFE2E8F0))
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(translateRequestType(r.type), fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                            Text(
                                text = DisplayFormatters.translateRequestStatus(r.status),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = reqStatusColor
                            )
                        }
                        Text(r.note, fontSize = 12.sp, color = Color(0xFF475569))
                        if (!r.response.isNullOrBlank()) {
                            Text("Phản hồi: ${r.response}", fontSize = 11.sp, color = EmeraldOk)
                        }
                        if (!r.createdAt.isNullOrBlank()) {
                            Text(
                                text = DisplayFormatters.formatIsoTimestamp(r.createdAt),
                                fontSize = 10.sp,
                                color = Color(0xFF94A3B8)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CardStatePill(card: CardViewDto) {
    val label = when {
        card.blacklisted -> "Đã báo mất"
        card.state == VirtualCardApplet.STATE_ACTIVE -> "Hoạt động"
        card.state == VirtualCardApplet.STATE_LOCKED -> "Đang khóa"
        card.state == VirtualCardApplet.STATE_TERMINATED -> "Đã hủy"
        else -> "Chưa kích hoạt"
    }
    val bg = if (!card.blacklisted && card.state == VirtualCardApplet.STATE_ACTIVE) EmeraldOk else RedDanger
    Box(
        modifier = Modifier
            .background(bg, RoundedCornerShape(4.dp))
            .padding(horizontal = 8.dp, vertical = 3.dp)
    ) {
        Text(text = label, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(text = label, fontSize = 12.sp, color = Color(0xFF64748B))
        Text(text = value, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = SlateText)
    }
}

private fun translateServiceCode(code: Int, type: Int): String = DisplayFormatters.translateServiceCode(code, type)

private fun translateInvoiceKind(kind: String): String = DisplayFormatters.translateInvoiceKind(kind)

private fun translateRequestType(type: String): String = DisplayFormatters.translateRequestType(type)
