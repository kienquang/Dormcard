package com.dormcard.android.ui

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.nfc.Tag
import java.io.ByteArrayOutputStream
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.dormcard.android.data.AccessEventDto
import com.dormcard.android.data.ApiClient
import com.dormcard.android.data.CardViewDto
import com.dormcard.android.data.ChangePasswordRequest
import com.dormcard.android.data.CreateSupportRequestBody
import com.dormcard.android.data.CreateTopupOrderBody
import com.dormcard.android.data.InvoiceDto
import com.dormcard.android.data.LoginRequest
import com.dormcard.android.data.NfcCardClient
import com.dormcard.android.data.RefreshRequest
import com.dormcard.android.data.StudentDto
import com.dormcard.android.data.SupportRequestDto
import com.dormcard.android.data.TokenStore
import com.dormcard.android.data.TopupOrderDto
import com.dormcard.android.data.TransactionDto
import com.dormcard.android.data.UserDto
import com.dormcard.android.data.VirtualCardApplet
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import retrofit2.HttpException

data class DormUiState(
    val isLoggedIn: Boolean = false,
    val user: UserDto? = null,
    val mustChangePassword: Boolean = false,
    val baseUrl: String = TokenStore.DEFAULT_BASE_URL,
    val isLoading: Boolean = false,
    val isActionLoading: Boolean = false,
    val profile: StudentDto? = null,
    val photoBitmap: Bitmap? = null,
    val cards: List<CardViewDto> = emptyList(),
    val chipStatuses: Map<String, VirtualCardApplet.ChipStatus> = emptyMap(),
    val nfcBalances: Map<String, NfcCardClient.NfcBalance> = emptyMap(),
    val nfcProfiles: Map<String, NfcCardClient.NfcProfile> = emptyMap(),
    val nfcPhotoBitmap: Bitmap? = null,
    val chipSyncMode: String = "LOCAL", // "NFC" | "LOCAL"
    val nfcDetectedCardId: String? = null,
    val selectedCardId: String? = null,
    val pinVerified: Boolean = false,
    val transactions: List<TransactionDto> = emptyList(),
    val transactionsTotal: Long = 0,
    val transactionsPage: Int = 0,
    val isLoadingMoreTx: Boolean = false,
    val accessLogs: List<AccessEventDto> = emptyList(),
    val accessLogsTotal: Long = 0,
    val accessLogsPage: Int = 0,
    val isLoadingMoreAccess: Boolean = false,
    val invoices: List<InvoiceDto> = emptyList(),
    val supportRequests: List<SupportRequestDto> = emptyList(),
    val topupOrders: List<TopupOrderDto> = emptyList(),
    val error: String? = null,
    val infoMessage: String? = null
)

class DormViewModel(application: Application) : AndroidViewModel(application) {
    private val tokenStore = TokenStore(application)
    private val applet = VirtualCardApplet()

    @Volatile
    private var lastNfcTag: Tag? = null

    @Volatile
    private var lastNfcCardId: String? = null

    private val _uiState = MutableStateFlow(
        DormUiState(
            isLoggedIn = tokenStore.hasSession(),
            user = tokenStore.user,
            mustChangePassword = tokenStore.user?.mustChangePassword == true,
            baseUrl = tokenStore.baseUrl
        )
    )
    val uiState: StateFlow<DormUiState> = _uiState.asStateFlow()

    private val apiClient = ApiClient(tokenStore) {
        applet.resetSession()
        _uiState.update {
            DormUiState(
                isLoggedIn = false,
                user = null,
                baseUrl = tokenStore.baseUrl,
                error = "Phiên đăng nhập đã hết hạn. Vui lòng đăng nhập lại."
            )
        }
    }

    init {
        if (tokenStore.hasSession() && tokenStore.user?.mustChangePassword != true) {
            loadCards()
        }
    }

    fun updateBaseUrl(newUrl: String) {
        if (newUrl.isBlank()) return
        tokenStore.baseUrl = newUrl
        _uiState.update { it.copy(baseUrl = tokenStore.baseUrl, error = null) }
    }

    fun selectCard(cardId: String) {
        _uiState.update { it.copy(selectedCardId = cardId, error = null, infoMessage = null) }
    }

    fun showInfo(message: String) {
        _uiState.update { it.copy(infoMessage = message, error = null) }
    }

    fun syncProfileToNfcChip(cardId: String, pin: String) {
        val tag = lastNfcTag
        if (tag == null || !cardId.equals(lastNfcCardId, ignoreCase = true)) {
            _uiState.update {
                it.copy(error = "Hãy chạm thẻ NFC vào mặt lưng điện thoại trước khi đồng bộ.", infoMessage = null)
            }
            return
        }
        val profile = _uiState.value.profile
        val bitmap = _uiState.value.photoBitmap
        viewModelScope.launch {
            _uiState.update { it.copy(isActionLoading = true, error = null, infoMessage = null) }
            val nfcRes = withContext(Dispatchers.IO) {
                val photoBytes = bitmap?.let { compressForChip(it) }
                NfcCardClient.syncEditableProfileToChip(
                    tag = tag,
                    pin = pin,
                    fullName = profile?.fullName,
                    className = profile?.className,
                    photoBytes = photoBytes
                )
            }
            val snap = nfcRes.snapshot
            val nfcBmp = nfcRes.profile?.photoBytes?.let { bytes ->
                runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size) }.getOrNull()
            }
            _uiState.update { cur ->
                val nextMap = if (snap != null) {
                    val status = applet.applyExternalStatus(cardId, snap.state, snap.pinTries, snap.pukTries)
                    cur.chipStatuses.toMutableMap().apply { put(cardId, status) }
                } else cur.chipStatuses
                val nextBalances = if (nfcRes.balance != null) {
                    cur.nfcBalances.toMutableMap().apply { put(cardId, nfcRes.balance) }
                } else cur.nfcBalances
                val nextProfiles = if (nfcRes.profile != null) {
                    cur.nfcProfiles.toMutableMap().apply { put(cardId, nfcRes.profile) }
                } else cur.nfcProfiles
                cur.copy(
                    isActionLoading = false,
                    chipStatuses = nextMap,
                    nfcBalances = nextBalances,
                    nfcProfiles = nextProfiles,
                    nfcPhotoBitmap = nfcBmp ?: cur.nfcPhotoBitmap,
                    infoMessage = if (nfcRes.ok) nfcRes.message else null,
                    error = if (nfcRes.ok) null else nfcRes.message
                )
            }
        }
    }

    private fun compressForChip(source: Bitmap): ByteArray? {
        val scaled = Bitmap.createScaledBitmap(source, 96, 96, true)
        var quality = 75
        while (quality >= 20) {
            val out = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, quality, out)
            val bytes = out.toByteArray()
            if (bytes.size <= NfcCardClient.PHOTO_MAX) return bytes
            quality -= 15
        }
        return null
    }

    fun switchCard() {
        applet.resetSession()
        _uiState.update { it.copy(pinVerified = false, error = null, infoMessage = null) }
        loadCards()
    }

    /**
     * Được gọi từ MainActivity khi người dùng chạm thẻ Java Card vật lý qua NFC (IsoDep).
     */
    fun onNfcTagDetected(tag: Tag) {
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) { NfcCardClient.readStatus(tag) }
            val snap = res.snapshot
            if (res.ok && snap != null) {
                lastNfcTag = tag
                lastNfcCardId = snap.cardId
                val updated = applet.applyExternalStatus(snap.cardId, snap.state, snap.pinTries, snap.pukTries)
                _uiState.update { cur ->
                    val nextMap = cur.chipStatuses.toMutableMap().apply { put(snap.cardId, updated) }
                    val matchesOwn = cur.cards.any { it.cardId.equals(snap.cardId, ignoreCase = true) }
                    cur.copy(
                        chipStatuses = nextMap,
                        chipSyncMode = "NFC",
                        nfcDetectedCardId = snap.cardId,
                        selectedCardId = if (matchesOwn) snap.cardId else cur.selectedCardId,
                        infoMessage = "Đã nhận thẻ NFC ${snap.cardId} (PIN còn ${snap.pinTries}/3, PUK còn ${snap.pukTries}/10).",
                        error = null
                    )
                }
            } else {
                _uiState.update { it.copy(error = res.message) }
            }
        }
    }

    private fun syncChipStatuses(cards: List<CardViewDto>): Pair<Map<String, VirtualCardApplet.ChipStatus>, String> {
        applet.syncFromServer(cards)
        val mode = if (lastNfcTag != null) "NFC" else "LOCAL"
        val map = cards.associate { c -> c.cardId to applet.getStatus(c.cardId) }
        return map to mode
    }

    fun login(username: String, password: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null, infoMessage = null) }
            runCatching {
                apiClient.service().login(LoginRequest(username.trim(), password))
            }.onSuccess { auth ->
                if (!auth.user.role.equals("STUDENT", ignoreCase = true)) {
                    runCatching { apiClient.service().logout(RefreshRequest(auth.refreshToken)) }
                    tokenStore.clearSession()
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            isLoggedIn = false,
                            user = null,
                            error = "Ứng dụng Android chỉ dành cho Sinh viên. Tài khoản quản trị/nhân viên vui lòng dùng Web."
                        )
                    }
                    return@onSuccess
                }
                tokenStore.saveSession(auth)
                _uiState.update {
                    it.copy(
                        isLoggedIn = true,
                        user = auth.user,
                        mustChangePassword = auth.user.mustChangePassword,
                        pinVerified = false,
                        isLoading = false,
                        error = null
                    )
                }
                if (!auth.user.mustChangePassword) {
                    loadCards()
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(isLoading = false, error = apiClient.extractErrorMessage(err))
                }
            }
        }
    }

    fun changeAccountPassword(oldPassword: String, newPassword: String) {
        if (newPassword.length < 10 || newPassword.length > 72) {
            _uiState.update { it.copy(error = "Mật khẩu mới phải từ 10 đến 72 ký tự.") }
            return
        }
        val wasForced = _uiState.value.mustChangePassword
        viewModelScope.launch {
            _uiState.update { it.copy(isActionLoading = true, error = null, infoMessage = null) }
            runCatching {
                val pwResp = apiClient.service().changePassword(ChangePasswordRequest(oldPassword, newPassword))
                if (!pwResp.isSuccessful) {
                    throw HttpException(pwResp)
                }
                val username = tokenStore.user?.username
                    ?: throw IllegalStateException("Không tìm thấy tên đăng nhập")
                apiClient.service().login(LoginRequest(username, newPassword))
            }.onSuccess { auth ->
                tokenStore.saveSession(auth)
                _uiState.update {
                    it.copy(
                        isActionLoading = false,
                        user = auth.user,
                        mustChangePassword = false,
                        infoMessage = "Đổi mật khẩu tài khoản thành công."
                    )
                }
                if (wasForced) {
                    loadCards()
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(isActionLoading = false, error = apiClient.extractErrorMessage(err))
                }
            }
        }
    }

    fun loadCards() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null) }
            runCatching {
                val list = apiClient.service().getMyCards()
                val (statuses, mode) = syncChipStatuses(list)
                Triple(list, statuses, mode)
            }.onSuccess { (list, statuses, mode) ->
                _uiState.update { cur ->
                    val chosen = cur.selectedCardId?.takeIf { id -> list.any { it.cardId == id } }
                        ?: list.firstOrNull()?.cardId
                    cur.copy(
                        isLoading = false,
                        cards = list,
                        chipStatuses = statuses,
                        chipSyncMode = mode,
                        selectedCardId = chosen,
                        error = null
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(isLoading = false, error = apiClient.extractErrorMessage(err))
                }
            }
        }
    }

    /**
     * Xác thực PIN ưu tiên: (1) Thẻ NFC thật đang chạm -> (2) Thẻ ảo cục bộ.
     * Tuyệt đối KHÔNG lưu PIN.
     */
    fun verifyPinAndEnter(cardId: String, pin: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isActionLoading = true, error = null, infoMessage = null) }

            // 1. Ưu tiên chip NFC thật nếu thẻ vừa chạm trùng mã
            val tag = lastNfcTag
            if (tag != null && cardId.equals(lastNfcCardId, ignoreCase = true)) {
                val nfcRes = withContext(Dispatchers.IO) { NfcCardClient.verifyPinAndReadBalance(tag, pin) }
                val snap = nfcRes.snapshot
                if (snap != null) {
                    val status = applet.applyExternalStatus(cardId, snap.state, snap.pinTries, snap.pukTries, nfcRes.ok)
                    val nfcBmp = nfcRes.profile?.photoBytes?.let { bytes ->
                        runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size) }.getOrNull()
                    }
                    applyPinResult(cardId, nfcRes.ok, nfcRes.message, status, "NFC", nfcRes.balance, nfcRes.profile, nfcBmp)
                    return@launch
                }
            }

            // 2. Thẻ ảo cục bộ (khớp máy trạng thái DormApplet.java)
            val local = applet.verifyPin(cardId, pin)
            applyPinResult(cardId, local.ok, local.message, local.status, "LOCAL")
        }
    }

    private fun applyPinResult(
        cardId: String,
        ok: Boolean,
        message: String,
        status: VirtualCardApplet.ChipStatus,
        mode: String,
        nfcBalance: NfcCardClient.NfcBalance? = null,
        nfcProfile: NfcCardClient.NfcProfile? = null,
        nfcPhotoBitmap: Bitmap? = null
    ) {
        _uiState.update { cur ->
            val nextMap = cur.chipStatuses.toMutableMap().apply { put(cardId, status) }
            val nextBalances = if (nfcBalance != null) {
                cur.nfcBalances.toMutableMap().apply { put(cardId, nfcBalance) }
            } else {
                cur.nfcBalances
            }
            val nextProfiles = if (nfcProfile != null) {
                cur.nfcProfiles.toMutableMap().apply { put(cardId, nfcProfile) }
            } else {
                cur.nfcProfiles
            }
            if (ok) {
                cur.copy(
                    isActionLoading = false,
                    chipStatuses = nextMap,
                    nfcBalances = nextBalances,
                    nfcProfiles = nextProfiles,
                    nfcPhotoBitmap = nfcPhotoBitmap ?: cur.nfcPhotoBitmap,
                    chipSyncMode = mode,
                    selectedCardId = cardId,
                    pinVerified = true,
                    error = null,
                    infoMessage = null
                )
            } else {
                cur.copy(
                    isActionLoading = false,
                    chipStatuses = nextMap,
                    chipSyncMode = mode,
                    error = message
                )
            }
        }
        if (ok) {
            loadAllStudentData()
        }
    }

    fun enterReadOnly(cardId: String?) {
        _uiState.update { it.copy(selectedCardId = cardId, pinVerified = true, error = null) }
        loadAllStudentData()
    }

    fun loadAllStudentData() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null) }
            runCatching {
                coroutineScope {
                    val svc = apiClient.service()
                    val profileDef = async { svc.getMyProfile() }
                    val photoDef = async {
                        runCatching {
                            val resp = svc.getMyPhoto()
                            if (resp.isSuccessful) {
                                resp.body()?.bytes()?.let { bytes ->
                                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                                }
                            } else null
                        }.getOrNull()
                    }
                    val cardsDef = async { svc.getMyCards() }
                    val txDef = async { svc.getMyTransactions(0, PAGE_SIZE) }
                    val accDef = async { svc.getMyAccessLogs(0, PAGE_SIZE) }
                    val invDef = async { runCatching { svc.getMyInvoices() }.getOrDefault(emptyList()) }
                    val reqDef = async { runCatching { svc.getMyRequests() }.getOrDefault(emptyList()) }
                    val ordDef = async { runCatching { svc.getMyTopupOrders() }.getOrDefault(emptyList()) }

                    val cards = cardsDef.await()
                    val (statuses, mode) = syncChipStatuses(cards)
                    val txPage = txDef.await()
                    val accPage = accDef.await()

                    _uiState.update { cur ->
                        cur.copy(
                            isLoading = false,
                            profile = profileDef.await(),
                            photoBitmap = photoDef.await(),
                            cards = cards,
                            chipStatuses = statuses,
                            chipSyncMode = mode,
                            selectedCardId = cur.selectedCardId?.takeIf { id -> cards.any { it.cardId == id } }
                                ?: cards.firstOrNull()?.cardId,
                            transactions = txPage.items,
                            transactionsTotal = txPage.total,
                            transactionsPage = 0,
                            accessLogs = accPage.items,
                            accessLogsTotal = accPage.total,
                            accessLogsPage = 0,
                            invoices = invDef.await(),
                            supportRequests = reqDef.await(),
                            topupOrders = ordDef.await(),
                            error = null
                        )
                    }
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(isLoading = false, error = apiClient.extractErrorMessage(err))
                }
            }
        }
    }

    fun loadMoreTransactions() {
        val cur = _uiState.value
        if (cur.isLoadingMoreTx || cur.transactions.size >= cur.transactionsTotal) return
        val nextPage = cur.transactionsPage + 1
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingMoreTx = true) }
            runCatching {
                apiClient.service().getMyTransactions(nextPage, PAGE_SIZE)
            }.onSuccess { res ->
                _uiState.update { s ->
                    val existingIds = s.transactions.map { it.id }.toSet()
                    val merged = s.transactions + res.items.filterNot { it.id in existingIds }
                    s.copy(
                        isLoadingMoreTx = false,
                        transactions = merged,
                        transactionsTotal = res.total,
                        transactionsPage = nextPage
                    )
                }
            }.onFailure { err ->
                _uiState.update { it.copy(isLoadingMoreTx = false, error = apiClient.extractErrorMessage(err)) }
            }
        }
    }

    fun loadMoreAccessLogs() {
        val cur = _uiState.value
        if (cur.isLoadingMoreAccess || cur.accessLogs.size >= cur.accessLogsTotal) return
        val nextPage = cur.accessLogsPage + 1
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingMoreAccess = true) }
            runCatching {
                apiClient.service().getMyAccessLogs(nextPage, PAGE_SIZE)
            }.onSuccess { res ->
                _uiState.update { s ->
                    s.copy(
                        isLoadingMoreAccess = false,
                        accessLogs = s.accessLogs + res.items,
                        accessLogsTotal = res.total,
                        accessLogsPage = nextPage
                    )
                }
            }.onFailure { err ->
                _uiState.update { it.copy(isLoadingMoreAccess = false, error = apiClient.extractErrorMessage(err)) }
            }
        }
    }

    fun changePin(cardId: String, oldPin: String, newPin: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isActionLoading = true, error = null, infoMessage = null) }

            val tag = lastNfcTag
            if (tag != null && cardId.equals(lastNfcCardId, ignoreCase = true)) {
                val nfcRes = withContext(Dispatchers.IO) { NfcCardClient.changePin(tag, oldPin, newPin) }
                val snap = nfcRes.snapshot
                if (snap != null) {
                    val status = applet.applyExternalStatus(cardId, snap.state, snap.pinTries, snap.pukTries)
                    updateChipAction(cardId, nfcRes.ok, nfcRes.message, status, "NFC", clearPinVerified = false)
                    return@launch
                }
            }

            val local = applet.changePin(cardId, oldPin, newPin)
            updateChipAction(cardId, local.ok, local.message, local.status, "LOCAL", clearPinVerified = false)
        }
    }

    fun unblockWithPuk(cardId: String, puk: String, newPin: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isActionLoading = true, error = null, infoMessage = null) }

            val tag = lastNfcTag
            if (tag != null && cardId.equals(lastNfcCardId, ignoreCase = true)) {
                val nfcRes = withContext(Dispatchers.IO) { NfcCardClient.unblockWithPuk(tag, puk, newPin) }
                val snap = nfcRes.snapshot
                if (snap != null) {
                    val status = applet.applyExternalStatus(cardId, snap.state, snap.pinTries, snap.pukTries, false)
                    updateChipAction(cardId, nfcRes.ok, nfcRes.message, status, "NFC", clearPinVerified = nfcRes.ok)
                    return@launch
                }
            }

            val local = applet.unblockWithPuk(cardId, puk, newPin)
            updateChipAction(cardId, local.ok, local.message, local.status, "LOCAL", clearPinVerified = local.ok)
        }
    }

    private fun updateChipAction(
        cardId: String,
        ok: Boolean,
        message: String,
        status: VirtualCardApplet.ChipStatus,
        mode: String,
        clearPinVerified: Boolean
    ) {
        _uiState.update { cur ->
            val nextMap = cur.chipStatuses.toMutableMap().apply { put(cardId, status) }
            cur.copy(
                isActionLoading = false,
                chipStatuses = nextMap,
                chipSyncMode = mode,
                pinVerified = if (clearPinVerified) false else cur.pinVerified,
                infoMessage = if (ok) message else null,
                error = if (ok) null else message
            )
        }
    }

    fun reportCardLost(cardId: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isActionLoading = true, error = null, infoMessage = null) }
            runCatching {
                val res = apiClient.service().reportCardLost(cardId)
                if (!res.isSuccessful) throw HttpException(res)
            }.onSuccess {
                _uiState.update {
                    it.copy(
                        isActionLoading = false,
                        infoMessage = "Đã báo mất và đưa thẻ $cardId vào danh sách đen."
                    )
                }
                loadAllStudentData()
            }.onFailure { err ->
                _uiState.update {
                    it.copy(isActionLoading = false, error = apiClient.extractErrorMessage(err))
                }
            }
        }
    }

    fun submitSupportRequest(type: String, note: String) {
        if (note.isBlank()) {
            _uiState.update { it.copy(error = "Vui lòng nhập nội dung yêu cầu.") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isActionLoading = true, error = null, infoMessage = null) }
            runCatching {
                apiClient.service().createSupportRequest(CreateSupportRequestBody(type, note.trim()))
            }.onSuccess { created ->
                _uiState.update {
                    it.copy(
                        isActionLoading = false,
                        infoMessage = "Đã gửi yêu cầu hỗ trợ #${created.id}."
                    )
                }
                loadAllStudentData()
            }.onFailure { err ->
                _uiState.update {
                    it.copy(isActionLoading = false, error = apiClient.extractErrorMessage(err))
                }
            }
        }
    }

    fun createTopupOrder(amount: Long) {
        if (amount < 10_000L || amount > 10_000_000L) {
            _uiState.update { it.copy(error = "Số tiền nạp từ 10.000 ₫ đến 10.000.000 ₫.") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isActionLoading = true, error = null, infoMessage = null) }
            runCatching {
                apiClient.service().createTopupOrder(CreateTopupOrderBody(amount))
            }.onSuccess { created ->
                _uiState.update {
                    it.copy(
                        isActionLoading = false,
                        infoMessage = "Đã tạo lệnh nạp tiền #${created.id}. Sau khi quản trị xác nhận, tiền sẽ vào thẻ ở lần quẹt tiếp theo."
                    )
                }
                loadAllStudentData()
            }.onFailure { err ->
                _uiState.update {
                    it.copy(isActionLoading = false, error = apiClient.extractErrorMessage(err))
                }
            }
        }
    }

    fun cancelTopupOrder(orderId: Long) {
        viewModelScope.launch {
            _uiState.update { it.copy(isActionLoading = true, error = null, infoMessage = null) }
            runCatching {
                val res = apiClient.service().cancelTopupOrder(orderId)
                if (!res.isSuccessful) throw HttpException(res)
            }.onSuccess {
                _uiState.update {
                    it.copy(isActionLoading = false, infoMessage = "Đã hủy lệnh nạp tiền #$orderId.")
                }
                loadAllStudentData()
            }.onFailure { err ->
                _uiState.update {
                    it.copy(isActionLoading = false, error = apiClient.extractErrorMessage(err))
                }
            }
        }
    }

    fun logout() {
        viewModelScope.launch {
            val refresh = tokenStore.refreshToken
            if (!refresh.isNullOrBlank()) {
                runCatching { apiClient.service().logout(RefreshRequest(refresh)) }
            }
            lastNfcTag = null
            lastNfcCardId = null
            applet.resetSession()
            tokenStore.clearSession()
            _uiState.update {
                DormUiState(
                    isLoggedIn = false,
                    user = null,
                    baseUrl = tokenStore.baseUrl
                )
            }
        }
    }

    companion object {
        private const val PAGE_SIZE = 30
    }
}
