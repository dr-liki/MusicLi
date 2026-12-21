package com.drliki.MusicLi.data.video.potoken

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import okio.ByteString.Companion.decodeBase64
import okio.ByteString.Companion.toByteString
import java.net.URLDecoder
import java.util.Base64

class PoTokenException(message: String) : Exception(message)

class BadWebViewException(message: String) : Exception(message)

fun buildExceptionForJsError(error: String): Exception =
    if (error.contains("SyntaxError")) BadWebViewException(error) else PoTokenException(error)

class PoTokenResult(
    val playerRequestPoToken: String,
    val streamingDataPoToken: String,
)

object PoTokenAttestationPolicy {
    const val MIN_TRUSTED_POT_LENGTH = 110

    fun tokenLength(base64Token: String): Int = base64Token.trimEnd('=').length

    fun isLowTrust(base64Token: String): Boolean = tokenLength(base64Token) < MIN_TRUSTED_POT_LENGTH

    fun shouldReattest(
        forceRecreate: Boolean,
        hasSession: Boolean,
        isExpired: Boolean,
        sessionIdChanged: Boolean,
        lastTokenWasLowTrust: Boolean,
    ): Boolean = forceRecreate || !hasSession || isExpired || sessionIdChanged || lastTokenWasLowTrust
}

object VisitorId {
    private const val ID_START = 2
    private const val ID_LENGTH = 11
    private val ID_PATTERN = Regex("[A-Za-z0-9_-]{$ID_LENGTH}")

    fun extract(visitorData: String?): String? {
        if (visitorData.isNullOrBlank()) return null
        return try {
            val decoded = URLDecoder.decode(visitorData, Charsets.UTF_8.name()).trimEnd('=')
            val padded = decoded.padEnd(decoded.length + (4 - decoded.length % 4) % 4, '=')
            val bytes = Base64.getUrlDecoder().decode(padded)
            if (bytes.size < ID_START + ID_LENGTH) return null
            val id = String(bytes, ID_START, ID_LENGTH, Charsets.UTF_8)
            id.takeIf { ID_PATTERN.matches(it) }
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    fun gvsBinding(visitorData: String): String = extract(visitorData) ?: visitorData
}

fun parseChallengeData(rawChallengeData: String): String {
    val scrambled = Json.parseToJsonElement(rawChallengeData).jsonArray
    val challengeData = if (scrambled.size > 1 && scrambled[1].jsonPrimitive.isString) {
        val descrambled = descramble(scrambled[1].jsonPrimitive.content)
        Json.parseToJsonElement(descrambled).jsonArray
    } else {
        scrambled[0].jsonArray
    }

    val messageId = challengeData[0].jsonPrimitive.content
    val interpreterHash = challengeData[3].jsonPrimitive.content
    val program = challengeData[4].jsonPrimitive.content
    val globalName = challengeData[5].jsonPrimitive.content
    val clientExperimentsStateBlob = challengeData[7].jsonPrimitive.content

    val privateDoNotAccessOrElseSafeScriptWrappedValue = challengeData[1]
        .takeIf { it !is JsonNull }
        ?.jsonArray
        ?.find { it.jsonPrimitive.isString }
    val privateDoNotAccessOrElseTrustedResourceUrlWrappedValue = challengeData[2]
        .takeIf { it !is JsonNull }
        ?.jsonArray
        ?.find { it.jsonPrimitive.isString }

    return Json.encodeToString(
        JsonObject.serializer(),
        JsonObject(
            mapOf(
                "messageId" to JsonPrimitive(messageId),
                "interpreterJavascript" to JsonObject(
                    mapOf(
                        "privateDoNotAccessOrElseSafeScriptWrappedValue" to
                            (privateDoNotAccessOrElseSafeScriptWrappedValue ?: JsonNull),
                        "privateDoNotAccessOrElseTrustedResourceUrlWrappedValue" to
                            (privateDoNotAccessOrElseTrustedResourceUrlWrappedValue ?: JsonNull),
                    ),
                ),
                "interpreterHash" to JsonPrimitive(interpreterHash),
                "program" to JsonPrimitive(program),
                "globalName" to JsonPrimitive(globalName),
                "clientExperimentsStateBlob" to JsonPrimitive(clientExperimentsStateBlob),
            ),
        ),
    )
}

fun parseIntegrityTokenData(rawIntegrityTokenData: String): Pair<String, Long> {
    val integrityTokenData = Json.parseToJsonElement(rawIntegrityTokenData).jsonArray
    if (integrityTokenData.size < 2) {
        throw PoTokenException("GenerateIT returned no integrity token")
    }
    val token = integrityTokenData[0].jsonPrimitive.content
    val lifetimeSeconds = integrityTokenData[1].jsonPrimitive.long
    if (token.isBlank() || lifetimeSeconds <= 0L) {
        throw PoTokenException("GenerateIT returned a degraded integrity response")
    }
    return base64ToU8(token) to lifetimeSeconds
}

fun stringToU8(identifier: String): String = newUint8Array(identifier.toByteArray())

fun u8ToBase64(poToken: String): String =
    poToken.split(",")
        .map { it.toUByte().toByte() }
        .toByteArray()
        .toByteString()
        .base64()
        .replace("+", "-")
        .replace("/", "_")

private fun descramble(scrambledChallenge: String): String =
    base64ToByteString(scrambledChallenge)
        .map { (it + 97).toByte() }
        .toByteArray()
        .decodeToString()

private fun base64ToU8(base64: String): String = newUint8Array(base64ToByteString(base64))

private fun newUint8Array(contents: ByteArray): String =
    "new Uint8Array([" + contents.joinToString(separator = ",") { it.toUByte().toString() } + "])"

private fun base64ToByteString(base64: String): ByteArray {
    val base64Mod = base64
        .replace('-', '+')
        .replace('_', '/')
        .replace('.', '=')

    return (base64Mod.decodeBase64() ?: throw PoTokenException("Cannot base64 decode"))
        .toByteArray()
}
