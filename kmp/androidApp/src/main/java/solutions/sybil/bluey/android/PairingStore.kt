package solutions.sybil.bluey.android

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import solutions.sybil.bluey.shared.PairingRecord
import solutions.sybil.bluey.shared.blueyJson
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** The QR credential is encrypted at rest with a device-only Keystore key. */
internal class PairingStore(context: Context) {
    private val prefs = context.getSharedPreferences("bluey_pairing", Context.MODE_PRIVATE)
    private val alias = "bluey-pairing-device-key"
    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(alias, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
            init(KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256).build())
        }.generateKey()
    }
    fun save(record: PairingRecord) {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val data = cipher.iv + cipher.doFinal(blueyJson.encodeToString(record).toByteArray())
        check(prefs.edit().putString("credential", Base64.encodeToString(data, Base64.NO_WRAP)).commit())
    }
    fun load(): PairingRecord? = runCatching {
        val data = Base64.decode(prefs.getString("credential", null) ?: return null, Base64.DEFAULT)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, data.copyOfRange(0, 12)))
        blueyJson.decodeFromString<PairingRecord>(cipher.doFinal(data.copyOfRange(12, data.size)).decodeToString())
            .takeIf { it.version == 1 && it.secretBytes() != null }
    }.getOrNull()
}
