package com.dormcard.android.ui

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dormcard.android.data.CardViewDto
import com.dormcard.android.data.VirtualCardApplet

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CardSelectPinScreen(
    state: DormUiState,
    onRefreshCards: () -> Unit,
    onSelectCard: (String) -> Unit,
    onVerifyPin: (cardId: String, pin: String) -> Unit,
    onUnblockPuk: (cardId: String, puk: String, newPin: String) -> Unit,
    onViewReadOnly: (cardId: String?) -> Unit,
    onLogout: () -> Unit
) {
    var pinInput by remember { mutableStateOf("") }
    var showPin by remember { mutableStateOf(false) }
    var showPukDialog by remember { mutableStateOf(false) }
    var pukInput by remember { mutableStateOf("") }
    var newPinInput by remember { mutableStateOf("") }
    var showPuk by remember { mutableStateOf(false) }
    var showPukNewPin by remember { mutableStateOf(false) }

    val selectedCard = state.cards.find { it.cardId == state.selectedCardId } ?: state.cards.firstOrNull()
    val chipStatus = selectedCard?.let { state.chipStatuses[it.cardId] }

    Scaffold(
        containerColor = SlateBg,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Chọn thẻ", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        Text(state.user?.username ?: "", fontSize = 12.sp, color = Color(0xFF64748B))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.White),
                actions = {
                    IconButton(onClick = onRefreshCards, enabled = !state.isLoading) {
                        Icon(Icons.Default.Refresh, contentDescription = "Tải lại danh sách thẻ")
                    }
                    IconButton(onClick = onLogout) {
                        Icon(Icons.AutoMirrored.Filled.ExitToApp, contentDescription = "Đăng xuất")
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp),
            contentPadding = PaddingValues(vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (!state.error.isNullOrBlank()) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0xFFFEF2F2), RoundedCornerShape(8.dp))
                            .padding(12.dp)
                    ) {
                        Text(state.error, color = RedDanger, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }

            if (!state.infoMessage.isNullOrBlank()) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0xFFF0FDF4), RoundedCornerShape(8.dp))
                            .padding(12.dp)
                    ) {
                        Text(state.infoMessage, color = EmeraldOk, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }

            item {
                Text(
                    text = "Danh sách thẻ (${state.cards.size})",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFF475569)
                )
            }

            if (state.isLoading && state.cards.isEmpty()) {
                item {
                    Box(modifier = Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = IndigoPrimary)
                    }
                }
            } else if (state.cards.isEmpty()) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(8.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White)
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text("Chưa có thẻ nào được phát hành", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                            Text(
                                "Bạn vẫn có thể xem hồ sơ, khoản thu hoặc gửi yêu cầu cấp thẻ tới Ban quản lý KTX.",
                                fontSize = 13.sp,
                                color = Color(0xFF64748B)
                            )
                            Button(
                                onClick = { onViewReadOnly(null) },
                                modifier = Modifier.fillMaxWidth().height(44.dp),
                                shape = RoundedCornerShape(8.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = IndigoPrimary)
                            ) {
                                Text("Vào xem hồ sơ & gửi yêu cầu", fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            } else {
                items(state.cards, key = { it.cardId }) { card ->
                    VirtualCardSelectItem(
                        card = card,
                        chip = state.chipStatuses[card.cardId],
                        selected = card.cardId == selectedCard?.cardId,
                        onClick = {
                            onSelectCard(card.cardId)
                            pinInput = ""
                        }
                    )
                }
            }

            if (selectedCard != null) {
                val pinTries = chipStatus?.pinTriesRemaining ?: 3
                val pukTries = chipStatus?.pukTriesRemaining ?: 10
                val isServerLocked = selectedCard.state != VirtualCardApplet.STATE_ACTIVE || selectedCard.blacklisted
                val isPinBlocked = pinTries <= 0

                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        border = BorderStroke(1.dp, Color(0xFFE2E8F0))
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = "Xác thực thẻ ${selectedCard.cardId}",
                                fontSize = 14.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                color = SlateText
                            )

                            when {
                                selectedCard.state == VirtualCardApplet.STATE_TERMINATED -> {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(Color(0xFFFEF2F2), RoundedCornerShape(8.dp))
                                            .padding(12.dp)
                                    ) {
                                        Text(
                                            text = "Thẻ đã bị hủy vĩnh viễn.",
                                            color = RedDanger,
                                            fontSize = 13.sp
                                        )
                                    }
                                    OutlinedButton(
                                        onClick = { onViewReadOnly(selectedCard.cardId) },
                                        modifier = Modifier.fillMaxWidth().height(44.dp),
                                        shape = RoundedCornerShape(8.dp)
                                    ) {
                                        Text("Xem hồ sơ & lịch sử")
                                    }
                                }

                                isServerLocked -> {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(Color(0xFFFEF2F2), RoundedCornerShape(8.dp))
                                            .padding(12.dp)
                                    ) {
                                        Text(
                                            text = if (selectedCard.blacklisted)
                                                "Thẻ đã báo mất và đang bị khóa."
                                            else
                                                "Thẻ hiện đang bị khóa.",
                                            color = RedDanger,
                                            fontSize = 13.sp
                                        )
                                    }
                                    OutlinedButton(
                                        onClick = { onViewReadOnly(selectedCard.cardId) },
                                        modifier = Modifier.fillMaxWidth().height(44.dp),
                                        shape = RoundedCornerShape(8.dp)
                                    ) {
                                        Text("Xem hồ sơ & lịch sử")
                                    }
                                }

                                isPinBlocked -> {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(Color(0xFFFFFBEB), RoundedCornerShape(8.dp))
                                            .padding(12.dp)
                                    ) {
                                        Text(
                                            text = "Thẻ đã bị khóa PIN. Còn $pukTries/10 lượt thử PUK.",
                                            color = AmberWarn,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Medium
                                        )
                                    }
                                    Button(
                                        onClick = { showPukDialog = true },
                                        modifier = Modifier.fillMaxWidth().height(46.dp),
                                        shape = RoundedCornerShape(8.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = IndigoPrimary)
                                    ) {
                                        Icon(Icons.Default.LockOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.size(8.dp))
                                        Text("Mở khóa PIN bằng PUK", fontWeight = FontWeight.SemiBold)
                                    }
                                }

                                else -> {
                                    Text(
                                        text = "Lượt thử PIN còn lại: $pinTries / 3",
                                        fontSize = 12.sp,
                                        color = if (pinTries <= 1) RedDanger else Color(0xFF475569),
                                        fontWeight = FontWeight.Medium
                                    )

                                    OutlinedTextField(
                                        value = pinInput,
                                        onValueChange = { pinInput = it.filter { c -> c.isDigit() }.take(6) },
                                        label = { Text("Mã PIN") },
                                        leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null) },
                                        trailingIcon = {
                                            IconButton(onClick = { showPin = !showPin }) {
                                                Icon(
                                                    imageVector = if (showPin) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                                    contentDescription = if (showPin) "Ẩn PIN" else "Hiện PIN"
                                                )
                                            }
                                        },
                                        visualTransformation = if (showPin) VisualTransformation.None else PasswordVisualTransformation(),
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(10.dp)
                                    )

                                    Button(
                                        onClick = {
                                            val entered = pinInput
                                            pinInput = ""
                                            onVerifyPin(selectedCard.cardId, entered)
                                        },
                                        enabled = !state.isActionLoading && pinInput.length == 6,
                                        modifier = Modifier.fillMaxWidth().height(48.dp),
                                        shape = RoundedCornerShape(10.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = IndigoPrimary)
                                    ) {
                                        Text(
                                            if (state.isActionLoading) "Đang xác thực..." else "Mở thẻ",
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 15.sp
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

    if (showPukDialog && selectedCard != null) {
        val pukTries = chipStatus?.pukTriesRemaining ?: 10
        AlertDialog(
            onDismissRequest = { showPukDialog = false },
            containerColor = Color.White,
            shape = RoundedCornerShape(16.dp),
            title = { Text("Mở khóa PIN bằng PUK", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Còn $pukTries/10 lượt thử PUK.", fontSize = 13.sp, color = Color(0xFF475569))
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
                        value = newPinInput,
                        onValueChange = { newPinInput = it.filter { c -> c.isDigit() }.take(6) },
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
                        val np = newPinInput
                        pukInput = ""
                        newPinInput = ""
                        showPukDialog = false
                        onUnblockPuk(selectedCard.cardId, p, np)
                    },
                    enabled = pukInput.length == 8 && newPinInput.length == 6,
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = IndigoPrimary)
                ) {
                    Text("Mở khóa PIN")
                }
            },
            dismissButton = {
                TextButton(onClick = { showPukDialog = false }) { Text("Hủy") }
            }
        )
    }
}

@Composable
private fun VirtualCardSelectItem(
    card: CardViewDto,
    chip: VirtualCardApplet.ChipStatus?,
    selected: Boolean,
    onClick: () -> Unit
) {
    val borderColor = if (selected) IndigoPrimary else Color(0xFFE2E8F0)
    val bgColor = if (selected) Color(0xFFEFF6FF) else Color.White
    val pinTries = chip?.pinTriesRemaining ?: 3
    val statusLabel = when {
        card.blacklisted -> "Đã báo mất"
        card.state == VirtualCardApplet.STATE_ACTIVE && pinTries == 0 -> "Khóa PIN"
        card.state == VirtualCardApplet.STATE_ACTIVE -> "Hoạt động"
        card.state == VirtualCardApplet.STATE_LOCKED -> "Đang khóa"
        card.state == VirtualCardApplet.STATE_TERMINATED -> "Đã hủy"
        else -> "Chưa kích hoạt"
    }
    val statusColor = when {
        card.blacklisted || card.state == VirtualCardApplet.STATE_TERMINATED || card.state == VirtualCardApplet.STATE_LOCKED -> RedDanger
        pinTries == 0 -> AmberWarn
        else -> EmeraldOk
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(10.dp),
        colors = CardDefaults.cardColors(containerColor = bgColor),
        border = BorderStroke(if (selected) 2.dp else 1.dp, borderColor)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.CreditCard,
                    contentDescription = null,
                    tint = if (selected) IndigoPrimary else Color(0xFF64748B)
                )
                Column {
                    Text(
                        text = card.cardId,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        color = SlateText
                    )
                    Text(
                        text = "Lượt thử PIN: $pinTries/3 · Giao dịch #${card.lastCounter}",
                        fontSize = 12.sp,
                        color = Color(0xFF64748B)
                    )
                }
            }

            Text(
                text = statusLabel,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = statusColor
            )
        }
    }
}
