package com.dormcard.android.data

data class LoginRequest(
    val username: String,
    val password: String
)

data class RefreshRequest(
    val refreshToken: String
)

data class ChangePasswordRequest(
    val oldPassword: String,
    val newPassword: String
)

data class AuthResponse(
    val accessToken: String,
    val refreshToken: String,
    val expiresIn: Long = 900,
    val user: UserDto
)

data class UserDto(
    val id: Long,
    val username: String,
    val role: String,
    val studentId: Long? = null,
    val mustChangePassword: Boolean = false,
    val disabled: Boolean = false
)

data class StudentDto(
    val id: Long,
    val studentCode: String,
    val fullName: String,
    val dateOfBirth: String,
    val className: String? = null,
    val roomId: Long? = null,
    val roomCode: String? = null,
    val buildingCode: String? = null,
    val contractEnd: String
)

/**
 * Khớp Card.View trong Dormcard/backend (openapi.yaml):
 * state: 0 BLANK, 1 ACTIVE, 2 LOCKED, 3 TERMINATED
 */
data class CardViewDto(
    val cardId: String,
    val studentId: Long,
    val studentCode: String,
    val fullName: String,
    val state: Int,
    val balance: Long,
    val lastCounter: Long,
    val accessExpiresAt: Long? = null,
    val curfewStart: Int? = null,
    val curfewEnd: Int? = null,
    val blacklisted: Boolean = false,
    val needsReconciliation: Boolean = false
)

data class TransactionDto(
    val id: Long,
    val cardId: String,
    val counter: Long,
    val type: Int, // 1 = TOPUP, 2 = PAY
    val amount: Long,
    val serviceCode: Int, // 0 TOPUP, 1 ELECTRIC, 2 WATER, 3 ROOM, 4 LAUNDRY, 5 CANTEEN/OTHER
    val balanceAfter: Long,
    val timestamp: Long, // Epoch seconds UTC
    val terminalId: Long
)

data class AccessEventDto(
    val cardId: String,
    val direction: Int, // 1 = ENTER, 2 = EXIT
    val result: Int, // 0 = OK, 1 = CURFEW_VIOLATION
    val sequence: Int,
    val timestamp: Long, // Epoch seconds UTC
    val gateId: Long
)

data class PageResultDto<T>(
    val items: List<T> = emptyList(),
    val total: Long = 0
)

data class InvoiceDetailDto(
    val roomCode: String? = null,
    val previousReading: Long? = null,
    val currentReading: Long? = null,
    val quantity: Long = 0,
    val unitPrice: Long = 0,
    val occupants: Int = 1
)

data class InvoiceDto(
    val id: Long,
    val studentId: Long,
    val studentCode: String? = null,
    val fullName: String? = null,
    val kind: String, // ELECTRIC, WATER, ROOM, OTHER
    val period: String,
    val amount: Long,
    val paidTransactionId: Long? = null,
    val paid: Boolean = false,
    val detail: InvoiceDetailDto? = null
)

data class SupportRequestDto(
    val id: Long,
    val studentId: Long,
    val studentCode: String? = null,
    val fullName: String? = null,
    val type: String, // REISSUE_CARD, UNLOCK_PIN, CHANGE_ROOM, EXTEND_CONTRACT, UPDATE_PROFILE, OTHER
    val note: String,
    val status: String, // PENDING, APPROVED, REJECTED, DONE
    val response: String? = null,
    val createdAt: String? = null
)

data class CreateSupportRequestBody(
    val type: String,
    val note: String
)

data class TopupOrderDto(
    val id: Long,
    val studentId: Long,
    val studentCode: String? = null,
    val fullName: String? = null,
    val amount: Long,
    val status: String, // WAITING_PAYMENT, PAID, APPLYING, APPLIED, CANCELLED
    val appliedCard: String? = null,
    val createdAt: String? = null,
    val sourceCard: String? = null
)

data class CreateTopupOrderBody(
    val amount: Long
)

data class CreatedIdResponse(
    val id: Long
)

data class ApiErrorResponse(
    val code: String?,
    val message: String?
)
