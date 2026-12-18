package carlife.phone.security

import carlife.phone.protocol.DeviceInfo
import java.security.KeyFactory
import java.security.MessageDigest
import java.security.PrivateKey
import java.security.spec.PKCS8EncodedKeySpec
import java.util.Base64
import javax.crypto.Cipher

/**
 * Phone's response to the authentication request.
 * Implements the two authentication response variants described below.
 *
 * The response variant is selected by the challenge value received from the head unit:
 * - "2.0;<rnd>" (CarLife 2.0): `md5hex("CARLIFE" + brand + model + sdk + rnd)` in lowercase, where brand, model and
 *   sdk are byte-identical to the fields of the MD_INFO the phone sent ([mdInfoKey]);
 * - anything else: the value after [versionVerify] is RSA-"signed" (RSA/ECB/PKCS1Padding in ENCRYPT_MODE with the
 *   private key). The authentication response is encoded in Base64 without line breaks.
 *
 * The head unit reports its authentication result through HU_AUTHEN_RESULT. Authentication requirements vary
 * by receiver and firmware. The implementation uses standard JVM cryptographic APIs (Android API 26+).
 */
object HuAuth {
    private const val ERROR_VERSION = "_00.00.00"
    private const val TRANSFORMATION = "RSA/ECB/PKCS1Padding"

    /** Protocol-defined prefix used by the V2 digest. */
    private const val V2_SALT = "CARLIFE"

    /** Environment variable that can hold the RSA key on a desktop JVM or in CI. */
    const val KEY_ENVIRONMENT = "CARLIFE_HU_AUTH_KEY"

    /** System property that can hold the RSA key. */
    const val KEY_PROPERTY = "carlife.huAuthKey"

    @Volatile private var configured: PrivateKey? = null

    /**
     * Installs the RSA private key used to answer non-2.0 challenges. No key is bundled with the library: supply
     * your own authorized key (for example from a secret store) before a session starts. Replaces any earlier key.
     */
    fun configure(key: PrivateKey) {
        require(key.algorithm == "RSA") { "an RSA private key is required" }
        configured = key
    }

    /** Removes the installed key; [privateKey] falls back to [KEY_PROPERTY] and [KEY_ENVIRONMENT]. */
    fun clear() { configured = null }

    /**
     * The key for the RSA answer: the one installed with [configure], else the [KEY_PROPERTY] system property, else the
     * [KEY_ENVIRONMENT] environment variable. Throws [IllegalStateException] when none is available.
     */
    val privateKey: PrivateKey
        get() = configured ?: fromSettings()?.also { configured = it }
            ?: throw IllegalStateException("no head-unit authentication key: call HuAuth.configure or set $KEY_ENVIRONMENT")

    private fun fromSettings(): PrivateKey? {
        val text = System.getProperty(KEY_PROPERTY)?.takeIf { it.isNotBlank() }
            ?: System.getenv(KEY_ENVIRONMENT)?.takeIf { it.isNotBlank() } ?: return null
        return parsePrivateKey(text)
    }

    /**
     * Parses an RSA private key from PEM ("BEGIN PRIVATE KEY" or "BEGIN RSA PRIVATE KEY") or from bare Base64 of
     * PKCS#8 or PKCS#1 DER. Whitespace and line breaks are ignored. The key text is never logged or kept.
     */
    fun parsePrivateKey(text: String): PrivateKey {
        val body = text.lines().filterNot { it.trim().startsWith("-----") }.joinToString("").filterNot { it.isWhitespace() }
        val der = try { Base64.getMimeDecoder().decode(body) } catch (e: IllegalArgumentException) {
            throw IllegalArgumentException("the authentication key is not valid Base64 or PEM")
        }
        val factory = KeyFactory.getInstance("RSA")
        return try {
            factory.generatePrivate(PKCS8EncodedKeySpec(der))
        } catch (e: Exception) {
            try { factory.generatePrivate(PKCS8EncodedKeySpec(pkcs1ToPkcs8(der))) } catch (e: Exception) {
                throw IllegalArgumentException("the authentication key is not an RSA private key in PKCS#8 or PKCS#1 form")
            }
        }
    }

    /** Wraps a PKCS#1 RSAPrivateKey in a PKCS#8 PrivateKeyInfo with the rsaEncryption algorithm identifier. */
    private fun pkcs1ToPkcs8(pkcs1: ByteArray): ByteArray {
        val version = byteArrayOf(0x02, 0x01, 0x00)
        val algorithm = byteArrayOf(0x30, 0x0D, 0x06, 0x09, 0x2A, 0x86.toByte(), 0x48, 0x86.toByte(), 0xF7.toByte(),
            0x0D, 0x01, 0x01, 0x01, 0x05, 0x00)
        val octets = der(0x04, pkcs1)
        return der(0x30, version + algorithm + octets)
    }

    private fun der(tag: Int, content: ByteArray): ByteArray {
        val n = content.size
        val length = when {
            n < 0x80 -> byteArrayOf(n.toByte())
            n < 0x100 -> byteArrayOf(0x81.toByte(), n.toByte())
            n < 0x10000 -> byteArrayOf(0x82.toByte(), (n shr 8).toByte(), n.toByte())
            else -> byteArrayOf(0x83.toByte(), (n shr 16).toByte(), (n shr 8).toByte(), n.toByte())
        }
        return byteArrayOf(tag.toByte()) + length + content
    }

    /** Identifies the V2 challenge format. */
    fun isV2Branch(random: String): Boolean {
        val parts = javaSplit(random, ";")
        return parts.size >= 2 && parts[0] == "2.0" && parts[1].isNotEmpty()
    }

    /**
     * Identifies challenges for which the existing compatibility rule permits no response.
     * This rule is used for the documented Mobis CCNC receiver behavior.
     */
    fun baiduStaysSilent(random: String): Boolean = !isV2Branch(random) && !random.contains('_')

    /** `String.split(regex)` of Java: trailing empty elements are dropped. */
    private fun javaSplit(s: String, sep: String): List<String> {
        val p = s.split(sep)
        return if (p.size == 1) p else p.dropLastWhile { it.isEmpty() }
    }

    /**
     * Compares the challenge's version suffix with [mdVersion]. A newer version or different component count
     * produces the error-version suffix. A missing suffix leaves the challenge unchanged in this implementation.
     * Non-numeric components are skipped.
     */
    fun versionVerify(str: String, mdVersion: String = DeviceInfo.MD_VERSION): String {
        val idx = str.indexOf('_')
        if (idx < 0) return str
        val suffix = str.substring(idx)
        val stripped = str.replace(suffix, "")
        val theirs = javaSplit(suffix.replace("_", ""), ".")
        val ours = javaSplit(mdVersion, ".")
        if (ours.size != theirs.size) return stripped + ERROR_VERSION
        for (i in ours.indices) {
            val a = theirs[i].toIntOrNull() ?: continue
            val b = ours[i].toIntOrNull() ?: continue
            if (a > b) return stripped + ERROR_VERSION
            if (a < b) return str
        }
        return str
    }

    /**
     * Concatenates the brand, model and SDK fields sent in MD_INFO. The values must remain consistent with MD_INFO.
     */
    fun mdInfoKey(info: DeviceInfo): String = info.brand + info.model + info.sdk

    /**
     * Returns the V2 digest as lowercase hexadecimal. This implementation does not perform APK signature
     * verification. The digest alone does not establish application identity or authorization.
     */
    fun verifyCode(str: String): String {
        val d = MessageDigest.getInstance("MD5").digest((V2_SALT + str).toByteArray(Charsets.UTF_8))
        return d.joinToString("") { "%02x".format(it.toInt() and 0xFF) }
    }

    /** Computes the MD_AUTHEN_RESPONSE value for the received challenge. */
    fun encryptValue(random: String, mdInfoKey: String = ""): String {
        if (isV2Branch(random)) return verifyCode(mdInfoKey + javaSplit(random, ";")[1])
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, privateKey)
        val sig = cipher.doFinal(versionVerify(random).toByteArray(Charsets.UTF_8))
        return Base64.getEncoder().encodeToString(sig)
    }
}
