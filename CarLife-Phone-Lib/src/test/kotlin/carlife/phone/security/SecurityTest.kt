package carlife.phone.security

import carlife.phone.protocol.Channel
import carlife.phone.protocol.DataMsg
import carlife.phone.protocol.DeviceInfo
import carlife.phone.protocol.FrameParser
import carlife.phone.protocol.InnerAssembler
import carlife.phone.protocol.Msgs
import carlife.phone.protocol.MsgType
import carlife.phone.protocol.PbReader
import carlife.phone.protocol.Wire
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.interfaces.RSAPrivateCrtKey
import java.security.spec.RSAPublicKeySpec
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.spec.SecretKeySpec
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.assertThrows
import org.junit.Assume
import org.junit.Test

class SecurityTest {

    // ---------------- HU_AUTHEN_REQUEST ----------------

    @Test
    fun versionVerifyLikeBaidu() {
        assertEquals("txGaIEnzYVCaFOEArS9O_00.00.00", HuAuth.versionVerify("txGaIEnzYVCaFOEArS9O_0"))
        // same number of parts, head unit version above the phone's: replaced
        assertEquals("abc_00.00.00", HuAuth.versionVerify("abc_9.0.0"))
        assertEquals("abc_00.00.00", HuAuth.versionVerify("abc_8.6.8"))
        // equal or lower: unchanged
        assertEquals("abc_8.6.7", HuAuth.versionVerify("abc_8.6.7"))
        assertEquals("abc_8.6.6", HuAuth.versionVerify("abc_8.6.6"))
        assertEquals("abc_1.9.9", HuAuth.versionVerify("abc_1.9.9"))
        // the first lower part decides
        assertEquals("abc_8.5.99", HuAuth.versionVerify("abc_8.5.99"))
        // a non-numeric part is skipped (Baidu swallows the exception)
        assertEquals("abc_x.6.7", HuAuth.versionVerify("abc_x.6.7"))
        // different number of parts
        assertEquals("abc_00.00.00", HuAuth.versionVerify("abc_1.0"))
        // replace() removes every occurrence of the suffix
        assertEquals("a_00.00.00", HuAuth.versionVerify("a_1.0.0b_1.0.0"))
        // without "_" the value is signed as it is
        assertEquals("plain", HuAuth.versionVerify("plain"))
    }

    @Test
    fun v2BranchDetection() {
        assertTrue(HuAuth.isV2Branch("2.0;abcdef"))
        assertFalse(HuAuth.isV2Branch("txGaIEnzYVCaFOEArS9O_0"))
        assertFalse(HuAuth.isV2Branch("1.0;abc"))
        assertFalse(HuAuth.isV2Branch("2.0;")) // Java's split drops the empty tail
        // Mobis CCNC sends "1": Baidu's app throws and stays silent
        assertTrue(HuAuth.baiduStaysSilent("1"))
        assertFalse(HuAuth.baiduStaysSilent("abc_1.0.0"))
        assertFalse(HuAuth.baiduStaysSilent("2.0;abc"))
    }

    @Test
    fun v2VerifyCodeLikeLibEncryption() {
        // md5("CARLIFE" + str) as lowercase hex
        assertEquals("2fce147802726d1aeae532116434339d", HuAuth.verifyCode("HUAWEIADY-LX9312026-10-14-12-01-33"))
        // key brand + model + sdk from MD_INFO + the part after ";"
        val key = HuAuth.mdInfoKey(DeviceInfo(brand = "HUAWEI", model = "ADY-LX9", sdk = "31", sdkInt = 31))
        assertEquals("HUAWEIADY-LX931", key)
        assertEquals("2fce147802726d1aeae532116434339d", HuAuth.encryptValue("2.0;2026-10-14-12-01-33", key))
        // a third part after ";" is not used (Baidu takes strArrSplit[1])
        assertEquals(HuAuth.verifyCode("ab"), HuAuth.encryptValue("2.0;b;c", "a"))
    }

    @Test
    fun authSignatureDecryptsWithPublicKey() {
        HuAuth.configure(TEST_KEY.private)
        try {
            val rnd = "txGaIEnzYVCaFOEArS9O_0"
            val enc = HuAuth.encryptValue(rnd)
            assertFalse(enc.contains("\n") || enc.contains("\r"))
            val sig = Base64.getDecoder().decode(enc)
            assertEquals(128, sig.size)
            assertEquals("txGaIEnzYVCaFOEArS9O_00.00.00", decrypt(sig, HuAuth.privateKey as RSAPrivateCrtKey))
            val body = Msgs.authenResponse(enc)
            assertEquals(enc, PbReader.str(PbReader.parse(body)!!, 1))
            assertEquals(0x00010049, MsgType.MD_AUTHEN_RESPONSE)
        } finally { HuAuth.clear() }
    }

    @Test
    fun noKeyIsBundled() {
        HuAuth.clear()
        if (System.getenv(HuAuth.KEY_ENVIRONMENT) != null || System.getProperty(HuAuth.KEY_PROPERTY) != null) return
        assertThrows(IllegalStateException::class.java) { HuAuth.privateKey }
        assertThrows(IllegalStateException::class.java) { HuAuth.encryptValue("abc_1.0.0") }
        // the CarLife 2.0 answer needs no key
        assertEquals(HuAuth.verifyCode("ab"), HuAuth.encryptValue("2.0;b", "a"))
    }

    @Test
    fun parsesPkcs8AndPkcs1InPemAndBareBase64() {
        val pkcs8 = TEST_KEY.private.encoded
        // A Java RSA PKCS#8 encoding is 30 82 LL LL | 02 01 00 | 30 0D <rsaEncryption> 05 00 | 04 82 LL LL <PKCS#1>
        val pkcs1 = pkcs8.copyOfRange(26, pkcs8.size)
        assertEquals(0x30, pkcs1[0].toInt())
        val mime = Base64.getMimeEncoder(64, "\n".toByteArray())
        val forms = listOf(
            "-----BEGIN PRIVATE KEY-----\n" + mime.encodeToString(pkcs8) + "\n-----END PRIVATE KEY-----\n",
            "-----BEGIN RSA PRIVATE KEY-----\r\n" + mime.encodeToString(pkcs1).replace("\n", "\r\n") + "\r\n-----END RSA PRIVATE KEY-----",
            Base64.getEncoder().encodeToString(pkcs8),
            "  " + Base64.getEncoder().encodeToString(pkcs1) + "\n")
        for (form in forms) assertArrayEquals(pkcs8, HuAuth.parsePrivateKey(form).encoded)
        assertThrows(IllegalArgumentException::class.java) { HuAuth.parsePrivateKey("not a key!") }
        assertThrows(IllegalArgumentException::class.java) { HuAuth.parsePrivateKey(Base64.getEncoder().encodeToString(ByteArray(64))) }
    }

    @Test
    fun keyFromTheSystemPropertyIsUsed() {
        HuAuth.clear()
        System.setProperty(HuAuth.KEY_PROPERTY, Base64.getEncoder().encodeToString(TEST_KEY.private.encoded))
        try {
            val sig = Base64.getDecoder().decode(HuAuth.encryptValue("abc_1.0.0"))
            assertEquals(HuAuth.versionVerify("abc_1.0.0"), decrypt(sig, HuAuth.privateKey as RSAPrivateCrtKey))
            assertArrayEquals(TEST_KEY.private.encoded, HuAuth.privateKey.encoded)
        } finally {
            System.clearProperty(HuAuth.KEY_PROPERTY)
            HuAuth.clear()
        }
    }

    /** Runs in CI with the repository secret: the configured key must parse and produce a verifiable answer. */
    @Test
    fun suppliedKeySignsAVerifiableAnswer() {
        val text = System.getenv(HuAuth.KEY_ENVIRONMENT)
        Assume.assumeTrue("${HuAuth.KEY_ENVIRONMENT} is not set", !text.isNullOrBlank())
        val key = HuAuth.parsePrivateKey(text!!) as RSAPrivateCrtKey
        HuAuth.configure(key)
        try {
            val sig = Base64.getDecoder().decode(HuAuth.encryptValue("abc_1.0.0"))
            assertEquals((key.modulus.bitLength() + 7) / 8, sig.size)
            assertEquals(HuAuth.versionVerify("abc_1.0.0"), decrypt(sig, key))
        } finally { HuAuth.clear() }
    }

    private fun decrypt(sig: ByteArray, priv: RSAPrivateCrtKey): String {
        val pub = KeyFactory.getInstance("RSA").generatePublic(RSAPublicKeySpec(priv.modulus, priv.publicExponent))
        val c = Cipher.getInstance("RSA/ECB/PKCS1Padding")
        c.init(Cipher.DECRYPT_MODE, pub)
        return String(c.doFinal(sig), Charsets.UTF_8)
    }

    companion object {
        /** A throwaway key generated for the tests; never a real credential. */
        val TEST_KEY = KeyPairGenerator.getInstance("RSA").apply { initialize(1024) }.generateKeyPair()!!
    }

    // ---------------- content encryption ----------------

    @Test
    fun negotiatesWithTheHeadUnitAndKeepsHandshakeFramesReadable() {
        val session = ContentCrypto()
        val payload = Msgs.protocolVersion(2, 0)
        assertArrayEquals(
            Wire.cmdInner(MsgType.HU_PROTOCOL_VERSION, payload),
            session.command(MsgType.HU_PROTOCOL_VERSION, payload),
        )
        assertFalse(session.enableOutgoing { error("no key yet") })
        assertTrue(session.beginNegotiation())
        assertFalse(session.beginNegotiation())
        assertNull(session.aesKeyRequest("invalid"))
        val key = exchangeKey(session)
        val otherSide = peerCipher(Cipher.ENCRYPT_MODE, key)
        val encrypted = Wire.cmdInner(MsgType.HU_PROTOCOL_VERSION, otherSide.doFinal(payload))
        assertArrayEquals(payload, session.decodeCommand(encrypted)!!.body)
        assertEquals(MsgType.HU_PROTOCOL_VERSION, session.decodeCommand(encrypted)!!.type)
        assertTrue(session.decodeCommand(encrypted.copyOf(encrypted.size - 1))!!.truncated)
        // a late clear-text reply still reads
        assertArrayEquals(payload, session.decodeCommand(Wire.cmdInner(MsgType.HU_PROTOCOL_VERSION, payload))!!.body)

        var ready: ByteArray? = null
        assertTrue(session.enableOutgoing {
            assertFalse(session.active)
            ready = session.command(MsgType.MD_ENCRYPT_READY, null)
        })
        assertArrayEquals(Wire.cmdInner(MsgType.MD_ENCRYPT_READY, null), ready)
        assertFalse(session.enableOutgoing { error("duplicate acknowledgement") })

        val packet = Wire.parseCmd(session.command(MsgType.VIDEO_ENCODER_INIT_DONE, payload))!!
        assertEquals(16, packet.declaredLength)
        assertArrayEquals(payload, peerCipher(Cipher.DECRYPT_MODE, key).doFinal(packet.body))
        session.reset()
        assertFalse(session.active)
        assertFalse(session.negotiating)
        assertFalse(session.hasPendingKey)
        assertArrayEquals(payload, Wire.parseCmd(session.command(MsgType.VIDEO_ENCODER_INIT_DONE, payload))!!.body)
    }

    @Test
    fun encryptedVideoSurvivesUsbFragmentationAndKeepsClearHeaders() {
        val session = ContentCrypto()
        val key = exchangeKey(session)
        assertTrue(session.enableOutgoing { })
        val payload = ByteArray(16_384) { it.toByte() }
        val packet = session.stream(MsgType.VIDEO_DATA, 0x11223344, payload, encrypt = true)
        val outer = Wire.writeSequence(Channel.VIDEO, packet).fold(ByteArray(0)) { acc, part -> acc + part }
        val assembler = InnerAssembler()
        val parser = FrameParser()
        val received = ArrayList<DataMsg>()
        for (offset in outer.indices step 29) {
            parser.feed(outer, offset, minOf(29, outer.size - offset)) { channel, body ->
                assembler.feed(channel, body) { actualChannel, inner ->
                    assertEquals(Channel.VIDEO, actualChannel)
                    received += Wire.parseData(inner)!!
                }
            }
        }
        val video = received.single()
        assertEquals(0, parser.pending())
        assertEquals(0, assembler.waiting())
        assertEquals(MsgType.VIDEO_DATA, video.type)
        assertEquals(0x11223344, video.timestamp)
        assertEquals(payload.size + 16, video.declaredLength)
        assertArrayEquals(payload, peerCipher(Cipher.DECRYPT_MODE, key).doFinal(video.data))
        assertArrayEquals(
            Wire.dataInner(MsgType.VIDEO_HEARTBEAT, 7, null),
            session.stream(MsgType.VIDEO_HEARTBEAT, 7, ByteArray(0), encrypt = true),
        )
        assertArrayEquals(
            Wire.dataInner(MsgType.MEDIA_INIT, 0, payload),
            session.stream(MsgType.MEDIA_INIT, 0, payload, encrypt = false),
        )
    }

    @Test
    fun maxPlaintextLeavesRoomForPadding() {
        for (limit in listOf(15_000, 16, 32, 1000)) {
            val n = ContentCrypto.maxPlaintextFor(limit)
            val c = Cipher.getInstance("AES/ECB/PKCS5Padding")
            c.init(Cipher.ENCRYPT_MODE, SecretKeySpec(ByteArray(16), "AES"))
            assertTrue("limit=$limit", c.doFinal(ByteArray(n)).size <= limit)
        }
        assertEquals(14_991, ContentCrypto.maxPlaintextFor(15_000))
    }

    private fun exchangeKey(session: ContentCrypto): SecretKey {
        val peer = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
        val publicKey = Base64.getEncoder().encodeToString(peer.public.encoded)
        val request = checkNotNull(session.aesKeyRequest(publicKey))
        val rsa = Cipher.getInstance("RSA/ECB/PKCS1Padding").apply { init(Cipher.DECRYPT_MODE, peer.private) }
        session.armIncoming()
        val key = rsa.doFinal(Base64.getDecoder().decode(request))
        assertEquals(16, key.size)
        return SecretKeySpec(key, "AES")
    }

    private fun peerCipher(mode: Int, key: SecretKey): Cipher =
        Cipher.getInstance("AES/ECB/PKCS5Padding").apply { init(mode, key) }
}
