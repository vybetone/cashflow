package com.example.ui.screens

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.security.KeyStore
import java.util.concurrent.TimeUnit
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

private data class Mt5CloudConfig(val endpoint: String, val token: String)

private object Mt5CloudVault {
    private const val PREFS = "cashflow_mt5_cloud_vault"
    private const val KEY_ALIAS = "cashflow_mt5_cloud_aes_v1"
    private const val VALUE_KEY = "encrypted_config"

    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            ).setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .build()
        )
        return generator.generateKey()
    }

    fun save(context: Context, config: Mt5CloudConfig) {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val plain = JSONObject().put("endpoint", config.endpoint).put("token", config.token).toString().toByteArray(Charsets.UTF_8)
        val encrypted = cipher.doFinal(plain)
        val encoded = Base64.encodeToString(cipher.iv, Base64.NO_WRAP) + ":" +
            Base64.encodeToString(encrypted, Base64.NO_WRAP)
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(VALUE_KEY, encoded).apply()
    }

    fun load(context: Context): Mt5CloudConfig? = runCatching {
        val stored = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(VALUE_KEY, null) ?: return null
        val parts = stored.split(":", limit = 2)
        require(parts.size == 2)
        val iv = Base64.decode(parts[0], Base64.NO_WRAP)
        val ciphertext = Base64.decode(parts[1], Base64.NO_WRAP)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, iv))
        val json = JSONObject(String(cipher.doFinal(ciphertext), Charsets.UTF_8))
        Mt5CloudConfig(json.getString("endpoint"), json.getString("token"))
    }.getOrNull()

    fun clear(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(VALUE_KEY).apply()
        runCatching { KeyStore.getInstance("AndroidKeyStore").apply { load(null) }.deleteEntry(KEY_ALIAS) }
    }
}

private data class Mt5CloudSnapshot(
    val accountId: String,
    val server: String,
    val currency: String,
    val balance: Double?,
    val equity: Double?,
    val freeMargin: Double?,
    val positions: Int,
    val receivedAt: String,
    val ageSeconds: Int?,
    val isStale: Boolean,
    val verification: String
)

private object Mt5CloudReader {
    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .callTimeout(15, TimeUnit.SECONDS)
        .build()

    suspend fun fetch(config: Mt5CloudConfig): Mt5CloudSnapshot = withContext(Dispatchers.IO) {
        val endpoint = config.endpoint.trim()
        require(endpoint.startsWith("https://") && endpoint.length <= 500) { "Use the deployed HTTPS Cloud Function URL." }
        require(config.token.length >= 32) { "The read-only token is invalid." }
        val request = Request.Builder().url(endpoint).get()
            .header("Authorization", "Bearer ${config.token}")
            .header("Cache-Control", "no-store").build()
        client.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                val code = runCatching { JSONObject(body).optString("error") }.getOrDefault("HTTP_${response.code}")
                throw IllegalStateException(
                    when (code) {
                        "NO_TELEMETRY_YET" -> "Bridge has not sent telemetry yet. The cloud MT5 terminal must be running."
                        "READ_ACCESS_DENIED" -> "This token is not a read-only mobile token."
                        "UNAUTHORIZED" -> "The mobile read token was rejected."
                        else -> "Cloud bridge request failed: $code"
                    }
                )
            }
            val json = JSONObject(body)
            require(json.optBoolean("ok") && json.optBoolean("executionEnabled").not()) { "Unexpected bridge response; execution must remain disabled." }
            val positions = json.optJSONArray("positions")
            Mt5CloudSnapshot(
                accountId = json.optString("accountId"),
                server = json.optString("server"),
                currency = json.optString("currency"),
                balance = json.opt("balance")?.let { if (it == JSONObject.NULL) null else (it as? Number)?.toDouble() },
                equity = json.opt("equity")?.let { if (it == JSONObject.NULL) null else (it as? Number)?.toDouble() },
                freeMargin = json.opt("freeMargin")?.let { if (it == JSONObject.NULL) null else (it as? Number)?.toDouble() },
                positions = positions?.length() ?: 0,
                receivedAt = json.optLong("receivedAtEpochMs", 0L).takeIf { it > 0L }
                    ?.let { java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.US).format(java.util.Date(it)) }
                    ?: "Timestamp unavailable",
                ageSeconds = json.opt("ageSeconds")?.let { value ->
                    if (value == JSONObject.NULL) null else (value as? Number)?.toInt()
                },
                isStale = json.optBoolean("isStale", true),
                verification = json.optString("demoVerification", "UNVERIFIED")
            )
        }
    }
}

@Composable
fun AndroidMt5CloudBridgeCard(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var showSetup by remember { mutableStateOf(false) }
    var endpoint by remember { mutableStateOf("") }
    var token by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("NOT CONFIGURED") }
    var message by remember { mutableStateOf("Read-only cloud telemetry. This does not connect the MT5 mobile app or place trades.") }
    var snapshot by remember { mutableStateOf<Mt5CloudSnapshot?>(null) }
    var busy by remember { mutableStateOf(false) }

    fun refresh(config: Mt5CloudConfig) {
        if (busy) return
        busy = true
        status = "CHECKING"
        scope.launch {
            try {
                val result = Mt5CloudReader.fetch(config)
                snapshot = result
                status = if (result.isStale) "STALE TELEMETRY" else "TELEMETRY RECEIVED"
                message = if (result.isStale) {
                    "Last terminal update is stale or its timestamp is unavailable. Do not rely on these values."
                } else {
                    "Demo data reported by the remote MT5 terminal. Not independently verified."
                }
            } catch (error: Exception) {
                status = "NOT CONNECTED"
                message = error.message ?: "Unable to read cloud telemetry."
            } finally {
                busy = false
            }
        }
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF131822)),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("ANDROID → MT5 CLOUD BRIDGE", color = Color(0xFF00E5FF), style = MaterialTheme.typography.titleSmall)
            Text(status, color = if (status == "TELEMETRY RECEIVED") Color(0xFF00E676) else Color(0xFFFFB74D), style = MaterialTheme.typography.labelLarge)
            snapshot?.let {
                fun amount(value: Double?): String = value?.let { number ->
                    String.format(java.util.Locale.US, "%.2f", number)
                } ?: "Unavailable"
                Text("Account: ${it.accountId}  •  ${it.server}", color = Color.White)
                Text("Balance: ${amount(it.balance)} ${it.currency}    Equity: ${amount(it.equity)} ${it.currency}", color = Color.White)
                Text("Free margin: ${amount(it.freeMargin)} ${it.currency}    Open positions: ${it.positions}", color = Color.White)
                Text("Received: ${it.receivedAt}  •  Age: ${it.ageSeconds?.let { age -> "${age}s" } ?: "unknown"}", color = Color.LightGray, style = MaterialTheme.typography.bodySmall)
                Text("Verification: ${it.verification}", color = Color.LightGray, style = MaterialTheme.typography.bodySmall)
            }
            Text(message, color = Color.LightGray, style = MaterialTheme.typography.bodySmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = {
                    val saved = Mt5CloudVault.load(context)
                    if (saved == null) showSetup = true else refresh(saved)
                }, enabled = !busy) { Text(if (status == "NOT CONFIGURED") "SET UP CLOUD READ" else "REFRESH") }
                OutlinedButton(onClick = { showSetup = true }, enabled = !busy) { Text("CONFIGURE") }
                TextButton(onClick = {
                    Mt5CloudVault.clear(context)
                    snapshot = null
                    token = ""
                    endpoint = ""
                    status = "DISCONNECTED"
                    message = "Encrypted mobile read token cleared from this device."
                }, enabled = !busy) { Text("DISCONNECT") }
            }
        }
    }

    if (showSetup) {
        AlertDialog(
            onDismissRequest = { showSetup = false },
            title = { Text("Connect read-only MT5 cloud telemetry") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Enter the deployed HTTPS Cloud Function URL and the one-time mobile READ token. The token is encrypted with Android Keystore on this device.")
                    OutlinedTextField(value = endpoint, onValueChange = { endpoint = it }, label = { Text("Cloud Function HTTPS URL") }, singleLine = true)
                    OutlinedTextField(value = token, onValueChange = { token = it }, label = { Text("Mobile read-only token") }, visualTransformation = PasswordVisualTransformation(), singleLine = true)
                }
            },
            confirmButton = {
                Button(onClick = {
                    val config = Mt5CloudConfig(endpoint.trim(), token.trim())
                    if (config.endpoint.startsWith("https://") && config.token.length >= 32) {
                        Mt5CloudVault.save(context, config)
                        showSetup = false
                        refresh(config)
                    } else {
                        message = "Enter a valid HTTPS function URL and a token of at least 32 characters."
                    }
                }) { Text("SAVE & TEST") }
            },
            dismissButton = { TextButton(onClick = { showSetup = false }) { Text("CANCEL") } }
        )
    }
}
