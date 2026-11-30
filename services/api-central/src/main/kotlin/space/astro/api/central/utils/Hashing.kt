package space.astro.api.central.utils

import java.security.MessageDigest
import java.util.HexFormat

fun sha256(value: ByteArray): ByteArray = MessageDigest.getInstance("SHA-256").digest(value)

fun sha256Hex(value: ByteArray): String = HexFormat.of().formatHex(sha256(value))

fun sha256Hex(value: String): String = sha256Hex(value.toByteArray())
