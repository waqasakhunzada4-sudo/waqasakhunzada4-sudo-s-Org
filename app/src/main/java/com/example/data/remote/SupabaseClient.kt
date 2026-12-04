package com.example.data.remote

import com.example.config.SupabaseConfig
import com.example.data.local.AuthSession
import com.example.data.local.SecureTokenStore
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

sealed class ApiResult<out T> {
    data class Success<T>(val data: T) : ApiResult<T>()
    data class Error(
        val kind: ErrorKind,
        val message: String,
        val httpCode: Int = 0
    ) : ApiResult<Nothing>()
}

enum class ErrorKind {
    NETWORK,
    AUTH,
    PERMISSION,
    VALIDATION,
    CONFLICT,
    UNKNOWN
}

class SupabaseClient(
    private val tokenStore: SecureTokenStore
) {
    val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val refreshMutex = Mutex()
    private val serverClockOffsetMs = AtomicLong(0L)
    private val _serverClockOffsetFlow = MutableStateFlow(0L)
    val serverClockOffsetFlow: StateFlow<Long> = _serverClockOffsetFlow.asStateFlow()

    fun initializeClockOffset(savedOffsetMs: Long) {
        serverClockOffsetMs.set(savedOffsetMs)
        _serverClockOffsetFlow.value = savedOffsetMs
    }

    fun authoritativeNowMs(): Long = System.currentTimeMillis() + serverClockOffsetMs.get()

    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    private fun baseUrl(): String = SupabaseConfig.SUPABASE_URL.trimEnd('/')

    private fun classifyHttpError(code: Int, rawBody: String): ApiResult.Error {
        val parsedMsg = try {
            val adapter = moshi.adapter(SupabaseErrorDto::class.java)
            val err = adapter.fromJson(rawBody)
            err?.message ?: err?.errorDescription ?: err?.error ?: rawBody
        } catch (_: Exception) {
            rawBody
        }.ifBlank { "Request failed ($code)" }

        val kind = when {
            code == 401 -> ErrorKind.AUTH
            code == 403 -> ErrorKind.PERMISSION
            code == 409 || parsedMsg.contains("conflict", ignoreCase = true) ||
                parsedMsg.contains("duplicate", ignoreCase = true) -> ErrorKind.CONFLICT
            code in 400..422 -> ErrorKind.VALIDATION
            else -> ErrorKind.UNKNOWN
        }
        return ApiResult.Error(kind, parsedMsg.take(240), code)
    }

    suspend fun signUp(
        email: String,
        password: String,
        fullName: String,
        phone: String
    ): ApiResult<AuthSession?> = withContext(Dispatchers.IO) {
        val body = JSONObject().apply {
            put("email", email.trim())
            put("password", password)
            put("data", JSONObject().apply {
                put("full_name", fullName.trim())
                put("phone", phone.trim())
            })
        }
        val req = Request.Builder()
            .url("${baseUrl()}/auth/v1/signup")
            .addHeader("apikey", SupabaseConfig.SUPABASE_ANON_KEY)
            .addHeader("Content-Type", "application/json")
            .post(body.toString().toRequestBody(jsonMediaType))
            .build()

        executeRaw(req) { responseBody ->
            val dto = moshi.adapter(AuthResponseDto::class.java).fromJson(responseBody)
            if (dto?.accessToken != null && dto.refreshToken != null && dto.user != null) {
                val expiresAt = (System.currentTimeMillis() / 1000L) + (dto.expiresIn ?: 3600L)
                val session = AuthSession(
                    accessToken = dto.accessToken,
                    refreshToken = dto.refreshToken,
                    userId = dto.user.id,
                    email = dto.user.email ?: email.trim(),
                    role = "gym_admin",
                    activeGymId = null,
                    expiresAtEpochSec = expiresAt
                )
                tokenStore.saveSession(session)
                session
            } else {
                // Email confirmation may be required before session is issued
                null
            }
        }
    }

    suspend fun signIn(email: String, password: String): ApiResult<AuthSession> =
        withContext(Dispatchers.IO) {
            val body = JSONObject().apply {
                put("email", email.trim())
                put("password", password)
            }
            val req = Request.Builder()
                .url("${baseUrl()}/auth/v1/token?grant_type=password")
                .addHeader("apikey", SupabaseConfig.SUPABASE_ANON_KEY)
                .addHeader("Content-Type", "application/json")
                .post(body.toString().toRequestBody(jsonMediaType))
                .build()

            val authRes = executeRaw(req) { responseBody ->
                val dto = moshi.adapter(AuthResponseDto::class.java).fromJson(responseBody)
                if (dto?.accessToken == null || dto.refreshToken == null || dto.user == null) {
                    throw IllegalStateException("Missing session tokens")
                }
                val expiresAt = (System.currentTimeMillis() / 1000L) + (dto.expiresIn ?: 3600L)
                AuthSession(
                    accessToken = dto.accessToken,
                    refreshToken = dto.refreshToken,
                    userId = dto.user.id,
                    email = dto.user.email ?: email.trim(),
                    role = "gym_admin",
                    activeGymId = null,
                    expiresAtEpochSec = expiresAt
                )
            }

            when (authRes) {
                is ApiResult.Error -> authRes
                is ApiResult.Success -> {
                    val baseSession = authRes.data
                    tokenStore.saveSession(baseSession)
                    val accessRes = checkMyAccountAccess()
                    if (accessRes is ApiResult.Success && !accessRes.data.allowed) {
                        signOutRemote()
                        tokenStore.clearSession()
                        return@withContext ApiResult.Error(
                            ErrorKind.PERMISSION,
                            accessRes.data.reason.ifBlank { "Your account has been blocked or deactivated." },
                            403
                        )
                    }
                    val role = fetchUserRole(baseSession.userId).let {
                        if (it is ApiResult.Success) it.data else "gym_admin"
                    }
                    val updated = baseSession.copy(role = role)
                    tokenStore.saveSession(updated)
                    ApiResult.Success(updated)
                }
            }
        }

    suspend fun signOutRemote() = withContext(Dispatchers.IO) {
        val token = tokenStore.getSession()?.accessToken ?: return@withContext
        val req = Request.Builder()
            .url("${baseUrl()}/auth/v1/logout")
            .addHeader("apikey", SupabaseConfig.SUPABASE_ANON_KEY)
            .addHeader("Authorization", "Bearer $token")
            .post("{}".toRequestBody(jsonMediaType))
            .build()
        try {
            httpClient.newCall(req).execute().close()
        } catch (_: Exception) {
        }
    }

    private suspend fun refreshSessionIfNeeded(): ApiResult<AuthSession> = refreshMutex.withLock {
        val current = tokenStore.getSession()
            ?: return@withLock ApiResult.Error(ErrorKind.AUTH, "Session expired. Please sign in again.", 401)

        val nowSec = System.currentTimeMillis() / 1000L
        if (current.expiresAtEpochSec > nowSec + 60) {
            return@withLock ApiResult.Success(current)
        }

        val body = JSONObject().apply { put("refresh_token", current.refreshToken) }
        val req = Request.Builder()
            .url("${baseUrl()}/auth/v1/token?grant_type=refresh_token")
            .addHeader("apikey", SupabaseConfig.SUPABASE_ANON_KEY)
            .addHeader("Content-Type", "application/json")
            .post(body.toString().toRequestBody(jsonMediaType))
            .build()

        val result = executeRaw(req) { responseBody ->
            val dto = moshi.adapter(AuthResponseDto::class.java).fromJson(responseBody)
            if (dto?.accessToken == null || dto.refreshToken == null || dto.user == null) {
                throw IllegalStateException("Refresh returned empty tokens")
            }
            val expiresAt = (System.currentTimeMillis() / 1000L) + (dto.expiresIn ?: 3600L)
            current.copy(
                accessToken = dto.accessToken,
                refreshToken = dto.refreshToken,
                expiresAtEpochSec = expiresAt
            )
        }
        if (result is ApiResult.Success) {
            tokenStore.saveSession(result.data)
        }
        result
    }

    private suspend fun <T> authorizedRequest(
        builder: (token: String) -> Request,
        parser: (String) -> T
    ): ApiResult<T> = withContext(Dispatchers.IO) {
        val sessionResult = refreshSessionIfNeeded()
        val session = when (sessionResult) {
            is ApiResult.Success -> sessionResult.data
            is ApiResult.Error -> return@withContext sessionResult
        }

        val firstRes = executeRaw(builder(session.accessToken), parser)
        if (firstRes is ApiResult.Error && firstRes.httpCode == 401) {
            // Force refresh once
            val current = tokenStore.getSession() ?: return@withContext firstRes
            tokenStore.saveSession(current.copy(expiresAtEpochSec = 0L))
            val refreshed = refreshSessionIfNeeded()
            if (refreshed is ApiResult.Success) {
                return@withContext executeRaw(builder(refreshed.data.accessToken), parser)
            }
        }
        firstRes
    }

    private fun <T> executeRaw(request: Request, parser: (String) -> T): ApiResult<T> {
        return try {
            httpClient.newCall(request).execute().use { resp ->
                resp.headers.getDate("Date")?.time?.let { serverMs ->
                    val offset = serverMs - System.currentTimeMillis()
                    serverClockOffsetMs.set(offset)
                    _serverClockOffsetFlow.value = offset
                }
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    return classifyHttpError(resp.code, raw)
                }
                ApiResult.Success(parser(raw))
            }
        } catch (e: IOException) {
            ApiResult.Error(ErrorKind.NETWORK, e.message ?: "Network unreachable")
        } catch (e: Exception) {
            ApiResult.Error(ErrorKind.UNKNOWN, e.message ?: "Unexpected error")
        }
    }

    private inline fun <reified T> parseList(json: String): List<T> {
        if (json.isBlank()) return emptyList()
        val type = Types.newParameterizedType(List::class.java, T::class.java)
        return moshi.adapter<List<T>>(type).fromJson(json) ?: emptyList()
    }

    suspend fun fetchUserRole(userId: String): ApiResult<String> = authorizedRequest(
        builder = { token ->
            Request.Builder()
                .url("${baseUrl()}/rest/v1/user_roles?user_id=eq.$userId&select=user_id,role")
                .addHeader("apikey", SupabaseConfig.SUPABASE_ANON_KEY)
                .addHeader("Authorization", "Bearer $token")
                .get()
                .build()
        },
        parser = { raw ->
            parseList<UserRoleDto>(raw).firstOrNull()?.role ?: "gym_admin"
        }
    )

    suspend fun checkMyAccountAccess(): ApiResult<AccountAccessDto> = rpcCall(
        fnName = "check_my_account_access",
        params = JSONObject(),
        parser = { raw ->
            moshi.adapter(AccountAccessDto::class.java).fromJson(raw) ?: AccountAccessDto()
        }
    )

    suspend fun bootstrapCreateOrGetGym(name: String, phone: String, city: String): ApiResult<GymDto> =
        rpcCall(
            fnName = "bootstrap_create_or_get_gym",
            params = JSONObject().apply {
                put("p_name", name)
                put("p_phone", phone)
                put("p_city", city)
            },
            parser = { raw ->
                moshi.adapter(GymDto::class.java).fromJson(raw)
                    ?: throw IllegalStateException("Empty gym response")
            }
        )

    suspend fun fetchMyGyms(ownerId: String): ApiResult<List<GymDto>> = authorizedRequest(
        builder = { token ->
            Request.Builder()
                .url("${baseUrl()}/rest/v1/gyms?owner_id=eq.$ownerId&deleted_at=is.null&order=created_at.asc")
                .addHeader("apikey", SupabaseConfig.SUPABASE_ANON_KEY)
                .addHeader("Authorization", "Bearer $token")
                .get()
                .build()
        },
        parser = { parseList(it) }
    )

    suspend fun updateGymSettings(
        gymId: String,
        name: String,
        phone: String,
        city: String,
        expiryAlertDays: Int
    ): ApiResult<GymDto> {
        val body = JSONObject().apply {
            put("name", name)
            put("phone", phone)
            put("city", city)
            put("expiry_alert_days", expiryAlertDays)
        }
        return authorizedRequest(
            builder = { token ->
                Request.Builder()
                    .url("${baseUrl()}/rest/v1/gyms?id=eq.$gymId")
                    .addHeader("apikey", SupabaseConfig.SUPABASE_ANON_KEY)
                    .addHeader("Authorization", "Bearer $token")
                    .addHeader("Prefer", "return=representation")
                    .patch(body.toString().toRequestBody(jsonMediaType))
                    .build()
            },
            parser = { parseList<GymDto>(it).first() }
        )
    }

    suspend fun fetchPlans(gymId: String): ApiResult<List<MembershipPlanDto>> = fetchTable("membership_plans", gymId)
    suspend fun fetchMembers(gymId: String): ApiResult<List<MemberDto>> = fetchTable("gym_members", gymId)
    suspend fun fetchMemberships(gymId: String): ApiResult<List<MemberMembershipDto>> = fetchTable("member_memberships", gymId)
    suspend fun fetchPayments(gymId: String): ApiResult<List<MemberPaymentDto>> = fetchTable("member_payments", gymId)
    suspend fun fetchExpenses(gymId: String): ApiResult<List<ExpenseDto>> = fetchTable("expenses", gymId)

    private suspend inline fun <reified T> fetchTable(table: String, gymId: String): ApiResult<List<T>> =
        authorizedRequest(
            builder = { token ->
                Request.Builder()
                    .url("${baseUrl()}/rest/v1/$table?gym_id=eq.$gymId&order=updated_at.desc")
                    .addHeader("apikey", SupabaseConfig.SUPABASE_ANON_KEY)
                    .addHeader("Authorization", "Bearer $token")
                    .get()
                    .build()
            },
            parser = { parseList(it) }
        )

    suspend fun <T> upsertRow(
        table: String,
        payloadJson: String,
        adapterClass: Class<T>
    ): ApiResult<T> = authorizedRequest(
        builder = { token ->
            Request.Builder()
                .url("${baseUrl()}/rest/v1/$table")
                .addHeader("apikey", SupabaseConfig.SUPABASE_ANON_KEY)
                .addHeader("Authorization", "Bearer $token")
                .addHeader("Prefer", "resolution=merge-duplicates,return=representation")
                .post(payloadJson.toRequestBody(jsonMediaType))
                .build()
        },
        parser = { raw ->
            val type = Types.newParameterizedType(List::class.java, adapterClass)
            val list = moshi.adapter<List<T>>(type).fromJson(raw)
            list?.firstOrNull() ?: throw IllegalStateException("Empty upsert representation")
        }
    )

    suspend fun <T> patchWithVersionCheck(
        table: String,
        id: String,
        expectedVersion: Int,
        payloadJson: String,
        adapterClass: Class<T>
    ): ApiResult<T> {
        val result = authorizedRequest(
            builder = { token ->
                Request.Builder()
                    .url("${baseUrl()}/rest/v1/$table?id=eq.$id&version=eq.$expectedVersion")
                    .addHeader("apikey", SupabaseConfig.SUPABASE_ANON_KEY)
                    .addHeader("Authorization", "Bearer $token")
                    .addHeader("Prefer", "return=representation")
                    .patch(payloadJson.toRequestBody(jsonMediaType))
                    .build()
            },
            parser = { raw ->
                val type = Types.newParameterizedType(List::class.java, adapterClass)
                moshi.adapter<List<T>>(type).fromJson(raw) ?: emptyList()
            }
        )
        return when (result) {
            is ApiResult.Error -> result
            is ApiResult.Success -> {
                val first = result.data.firstOrNull()
                if (first == null) {
                    ApiResult.Error(ErrorKind.CONFLICT, "Version conflict: cloud record was modified elsewhere", 409)
                } else {
                    ApiResult.Success(first)
                }
            }
        }
    }

    suspend fun fetchPublicPlans(): ApiResult<List<PlatformPlanDto>> = authorizedRequest(
        builder = { token ->
            Request.Builder()
                .url("${baseUrl()}/rest/v1/platform_subscription_plans?order=first_payment_amount.asc")
                .addHeader("apikey", SupabaseConfig.SUPABASE_ANON_KEY)
                .addHeader("Authorization", "Bearer $token")
                .get()
                .build()
        },
        parser = { parseList(it) }
    )

    suspend fun fetchAppSettings(): ApiResult<AppSettingsDto?> = authorizedRequest(
        builder = { token ->
            Request.Builder()
                .url("${baseUrl()}/rest/v1/app_settings?setting_key=eq.global&limit=1")
                .addHeader("apikey", SupabaseConfig.SUPABASE_ANON_KEY)
                .addHeader("Authorization", "Bearer $token")
                .get()
                .build()
        },
        parser = { parseList<AppSettingsDto>(it).firstOrNull() }
    )

    suspend fun fetchSubscriptionRequestsForGym(gymId: String): ApiResult<List<SubscriptionRequestDto>> =
        authorizedRequest(
            builder = { token ->
                Request.Builder()
                    .url("${baseUrl()}/rest/v1/subscription_requests?gym_id=eq.$gymId&order=created_at.desc")
                    .addHeader("apikey", SupabaseConfig.SUPABASE_ANON_KEY)
                    .addHeader("Authorization", "Bearer $token")
                    .get()
                    .build()
            },
            parser = { parseList(it) }
        )

    suspend fun validateInviteCode(
        code: String,
        gymId: String,
        planId: String? = null
    ): ApiResult<InviteValidationResultDto> =
        rpcCall(
            fnName = "validate_invite_code",
            params = JSONObject().apply {
                put("p_code", code)
                put("p_gym_id", gymId)
                if (planId != null) put("p_plan_id", planId) else put("p_plan_id", JSONObject.NULL)
            },
            parser = { raw ->
                moshi.adapter(InviteValidationResultDto::class.java).fromJson(raw)
                    ?: InviteValidationResultDto(valid = false, message = "Unable to validate code")
            }
        )

    suspend fun uploadPrivateReceipt(
        storagePath: String,
        bytes: ByteArray,
        mimeType: String
    ): ApiResult<String> = authorizedRequest(
        builder = { token ->
            Request.Builder()
                .url("${baseUrl()}/storage/v1/object/${SupabaseConfig.RECEIPTS_BUCKET}/$storagePath")
                .addHeader("apikey", SupabaseConfig.SUPABASE_ANON_KEY)
                .addHeader("Authorization", "Bearer $token")
                .addHeader("x-upsert", "true")
                .post(bytes.toRequestBody(mimeType.toMediaType()))
                .build()
        },
        parser = { storagePath }
    )

    suspend fun submitSubscriptionRequest(
        gymId: String,
        planId: String,
        payerName: String,
        payerPhone: String,
        receiptPath: String,
        mimeType: String,
        fileSize: Long,
        inviteCode: String?,
        idempotencyKey: String
    ): ApiResult<SubscriptionRequestDto> = rpcCall(
        fnName = "submit_subscription_request",
        params = JSONObject().apply {
            put("p_gym_id", gymId)
            put("p_plan_id", planId)
            put("p_payer_name", payerName)
            put("p_payer_phone", payerPhone)
            put("p_receipt_storage_path", receiptPath)
            put("p_receipt_mime_type", mimeType)
            put("p_receipt_file_size", fileSize)
            if (!inviteCode.isNullOrBlank()) put("p_invite_code", inviteCode) else put("p_invite_code", JSONObject.NULL)
            put("p_idempotency_key", idempotencyKey)
        },
        parser = { raw ->
            moshi.adapter(SubscriptionRequestDto::class.java).fromJson(raw)
                ?: throw IllegalStateException("Empty subscription request result")
        }
    )

    suspend fun deleteDemoDataRemote(gymId: String): ApiResult<Unit> = rpcCall(
        fnName = "delete_demo_data_for_gym",
        params = JSONObject().apply { put("p_gym_id", gymId) },
        parser = { Unit }
    )

    // ---------------------- SUPER ADMIN RPCs & QUERIES ----------------------

    suspend fun fetchPlatformOverview(): ApiResult<PlatformOverviewDto> = rpcCall(
        fnName = "get_platform_overview",
        params = JSONObject(),
        parser = { raw ->
            moshi.adapter(PlatformOverviewDto::class.java).fromJson(raw) ?: PlatformOverviewDto()
        }
    )

    suspend fun fetchAllGymsSuperAdmin(): ApiResult<List<GymDto>> = authorizedRequest(
        builder = { token ->
            Request.Builder()
                .url("${baseUrl()}/rest/v1/gyms?deleted_at=is.null&is_demo=eq.false&order=created_at.desc")
                .addHeader("apikey", SupabaseConfig.SUPABASE_ANON_KEY)
                .addHeader("Authorization", "Bearer $token")
                .get()
                .build()
        },
        parser = { parseList(it) }
    )

    suspend fun fetchAllSubscriptionRequestsSuperAdmin(): ApiResult<List<SubscriptionRequestDto>> =
        authorizedRequest(
            builder = { token ->
                Request.Builder()
                    .url("${baseUrl()}/rest/v1/subscription_requests?order=created_at.desc")
                    .addHeader("apikey", SupabaseConfig.SUPABASE_ANON_KEY)
                    .addHeader("Authorization", "Bearer $token")
                    .get()
                    .build()
            },
            parser = { parseList(it) }
        )

    suspend fun createSignedReceiptUrl(storagePath: String): ApiResult<String> {
        val body = JSONObject().apply { put("expiresIn", SupabaseConfig.SIGNED_URL_EXPIRY_SECONDS) }
        return authorizedRequest(
            builder = { token ->
                Request.Builder()
                    .url("${baseUrl()}/storage/v1/object/sign/${SupabaseConfig.RECEIPTS_BUCKET}/$storagePath")
                    .addHeader("apikey", SupabaseConfig.SUPABASE_ANON_KEY)
                    .addHeader("Authorization", "Bearer $token")
                    .addHeader("Content-Type", "application/json")
                    .post(body.toString().toRequestBody(jsonMediaType))
                    .build()
            },
            parser = { raw ->
                val dto = moshi.adapter(SignedUrlResponseDto::class.java).fromJson(raw)
                val path = dto?.signedUrl ?: throw IllegalStateException("No signedURL returned")
                if (path.startsWith("http")) path else "${baseUrl()}/storage/v1$path"
            }
        )
    }

    suspend fun reviewSubscriptionRequest(
        requestId: String,
        decision: String,
        reason: String
    ): ApiResult<SubscriptionRequestDto> = rpcCall(
        fnName = "review_subscription_request",
        params = JSONObject().apply {
            put("p_request_id", requestId)
            put("p_decision", decision)
            put("p_reason", reason)
        },
        parser = { raw ->
            moshi.adapter(SubscriptionRequestDto::class.java).fromJson(raw)
                ?: throw IllegalStateException("Empty review response")
        }
    )

    suspend fun fetchAccountsSuperAdmin(): ApiResult<List<SuperAdminAccountDto>> = rpcCall(
        fnName = "super_admin_list_accounts",
        params = JSONObject(),
        parser = { parseList(it) }
    )

    suspend fun setGymStatusSuperAdmin(gymId: String, status: String, reason: String): ApiResult<GymDto> =
        rpcCall(
            fnName = "super_admin_set_gym_status",
            params = JSONObject().apply {
                put("p_gym_id", gymId)
                put("p_status", status)
                put("p_reason", reason)
            },
            parser = { raw ->
                moshi.adapter(GymDto::class.java).fromJson(raw)
                    ?: throw IllegalStateException("Empty gym response")
            }
        )

    suspend fun blockAccountSuperAdmin(gymId: String, block: Boolean, reason: String): ApiResult<GymDto> =
        rpcCall(
            fnName = "super_admin_block_account",
            params = JSONObject().apply {
                put("p_gym_id", gymId)
                put("p_block", block)
                put("p_reason", reason)
            },
            parser = { raw ->
                moshi.adapter(GymDto::class.java).fromJson(raw)
                    ?: throw IllegalStateException("Empty block response")
            }
        )

    suspend fun deleteAccountSuperAdmin(gymId: String, reason: String): ApiResult<Unit> =
        rpcCall(
            fnName = "super_admin_delete_account",
            params = JSONObject().apply {
                put("p_gym_id", gymId)
                put("p_reason", reason)
            },
            parser = { Unit }
        )

    suspend fun fetchAllInviteCodesSuperAdmin(): ApiResult<List<InviteCodeDto>> = authorizedRequest(
        builder = { token ->
            Request.Builder()
                .url("${baseUrl()}/rest/v1/invite_codes?order=created_at.desc")
                .addHeader("apikey", SupabaseConfig.SUPABASE_ANON_KEY)
                .addHeader("Authorization", "Bearer $token")
                .get()
                .build()
        },
        parser = { parseList(it) }
    )

    suspend fun fetchInviteRedemptionsSuperAdmin(): ApiResult<List<InviteRedemptionDto>> = authorizedRequest(
        builder = { token ->
            Request.Builder()
                .url("${baseUrl()}/rest/v1/invite_redemptions?order=redeemed_at.desc&limit=50")
                .addHeader("apikey", SupabaseConfig.SUPABASE_ANON_KEY)
                .addHeader("Authorization", "Bearer $token")
                .get()
                .build()
        },
        parser = { parseList(it) }
    )

    suspend fun upsertPlatformPlanSuperAdmin(
        id: String?,
        code: String,
        name: String,
        firstPayment: String,
        monthlyFee: String,
        durationDays: Int,
        isPublic: Boolean,
        isActive: Boolean,
        description: String = "",
        billingCycle: String = "monthly",
        originalPrice: String = firstPayment,
        discountPercentage: String = "0",
        applicableInviteCode: String? = null
    ): ApiResult<PlatformPlanDto> = rpcCall(
        fnName = "super_admin_upsert_plan",
        params = JSONObject().apply {
            if (id != null) put("p_id", id) else put("p_id", JSONObject.NULL)
            put("p_code", code)
            put("p_name", name)
            put("p_first_payment_amount", firstPayment.toBigDecimalOrNull() ?: 8000)
            put("p_monthly_fee_amount", monthlyFee.toBigDecimalOrNull() ?: 3000)
            put("p_duration_days", durationDays)
            put("p_is_public", isPublic)
            put("p_is_active", isActive)
            put("p_description", description)
            put("p_billing_cycle", billingCycle)
            put("p_original_price", originalPrice.toBigDecimalOrNull() ?: 8000)
            put("p_discount_percentage", discountPercentage.toBigDecimalOrNull() ?: 0)
            if (!applicableInviteCode.isNullOrBlank()) {
                put("p_applicable_invite_code", applicableInviteCode.trim())
            } else {
                put("p_applicable_invite_code", JSONObject.NULL)
            }
        },
        parser = { raw ->
            moshi.adapter(PlatformPlanDto::class.java).fromJson(raw)
                ?: throw IllegalStateException("Empty plan response")
        }
    )

    suspend fun upsertInviteCodeSuperAdmin(
        id: String?,
        code: String,
        firstPayment: String,
        monthlyFee: String,
        maxUses: Int?,
        isActive: Boolean,
        notes: String,
        annualOriginalPrice: String = "36000",
        annualFinalPrice: String = "12000",
        discountPercentage: String = "0",
        expiresAt: String? = null
    ): ApiResult<InviteCodeDto> = rpcCall(
        fnName = "super_admin_upsert_invite_code",
        params = JSONObject().apply {
            if (id != null) put("p_id", id) else put("p_id", JSONObject.NULL)
            put("p_code", code)
            put("p_first_payment_amount", firstPayment.toBigDecimalOrNull() ?: 4000)
            put("p_monthly_fee_amount", monthlyFee.toBigDecimalOrNull() ?: 1500)
            if (maxUses != null) put("p_max_uses", maxUses) else put("p_max_uses", JSONObject.NULL)
            put("p_is_active", isActive)
            put("p_notes", notes)
            put("p_annual_original_price", annualOriginalPrice.toBigDecimalOrNull() ?: 36000)
            put("p_annual_final_price", annualFinalPrice.toBigDecimalOrNull() ?: 12000)
            put("p_discount_percentage", discountPercentage.toBigDecimalOrNull() ?: 0)
            if (!expiresAt.isNullOrBlank()) {
                put("p_expires_at", "${expiresAt.take(10)}T23:59:59Z")
            } else {
                put("p_expires_at", JSONObject.NULL)
            }
        },
        parser = { raw ->
            moshi.adapter(InviteCodeDto::class.java).fromJson(raw)
                ?: throw IllegalStateException("Empty invite code response")
        }
    )

    suspend fun updateAppSettingsSuperAdmin(
        bankName: String,
        accountTitle: String,
        accountNumber: String,
        iban: String,
        branchName: String,
        instructions: String,
        supportContact: String,
        defaultLang: String,
        expiryAlertDays: Int
    ): ApiResult<AppSettingsDto> {
        val combinedIban = listOf(accountNumber.trim(), iban.trim())
            .filter { it.isNotBlank() }
            .joinToString(" / ")
        val v2Result = rpcCall(
            fnName = "super_admin_update_settings",
            params = JSONObject().apply {
                put("p_bank_name", bankName.trim())
                put("p_account_title", accountTitle.trim())
                put("p_account_number_iban", combinedIban)
                put("p_branch_reference_instructions", instructions.trim())
                put("p_support_contact", supportContact.trim())
                put("p_default_language", defaultLang)
                put("p_default_expiry_alert_days", expiryAlertDays)
                put("p_account_number", accountNumber.trim())
                put("p_iban", iban.trim())
                put("p_branch_name", branchName.trim())
            },
            parser = { raw ->
                moshi.adapter(AppSettingsDto::class.java).fromJson(raw)
                    ?: throw IllegalStateException("Empty settings response")
            }
        )
        if (v2Result is ApiResult.Error &&
            (v2Result.httpCode == 404 || v2Result.message.contains("PGRST202") || v2Result.message.contains("Could not find the function"))
        ) {
            val fallbackInstructions = if (branchName.isNotBlank() && !instructions.contains(branchName, ignoreCase = true)) {
                "Branch: ${branchName.trim()}\n${instructions.trim()}".trim()
            } else {
                instructions.trim()
            }
            return rpcCall(
                fnName = "super_admin_update_settings",
                params = JSONObject().apply {
                    put("p_bank_name", bankName.trim())
                    put("p_account_title", accountTitle.trim())
                    put("p_account_number_iban", combinedIban)
                    put("p_branch_reference_instructions", fallbackInstructions)
                    put("p_support_contact", supportContact.trim())
                    put("p_default_language", defaultLang)
                    put("p_default_expiry_alert_days", expiryAlertDays)
                },
                parser = { raw ->
                    moshi.adapter(AppSettingsDto::class.java).fromJson(raw)
                        ?: throw IllegalStateException("Empty settings response")
                }
            )
        }
        return v2Result
    }

    suspend fun fetchAuditLogsSuperAdmin(): ApiResult<List<AuditLogDto>> = authorizedRequest(
        builder = { token ->
            Request.Builder()
                .url("${baseUrl()}/rest/v1/audit_logs?order=created_at.desc&limit=80")
                .addHeader("apikey", SupabaseConfig.SUPABASE_ANON_KEY)
                .addHeader("Authorization", "Bearer $token")
                .get()
                .build()
        },
        parser = { parseList(it) }
    )

    private suspend fun <T> rpcCall(
        fnName: String,
        params: JSONObject,
        parser: (String) -> T
    ): ApiResult<T> = authorizedRequest(
        builder = { token ->
            Request.Builder()
                .url("${baseUrl()}/rest/v1/rpc/$fnName")
                .addHeader("apikey", SupabaseConfig.SUPABASE_ANON_KEY)
                .addHeader("Authorization", "Bearer $token")
                .addHeader("Content-Type", "application/json")
                .post(params.toString().toRequestBody(jsonMediaType))
                .build()
        },
        parser = parser
    )
}
