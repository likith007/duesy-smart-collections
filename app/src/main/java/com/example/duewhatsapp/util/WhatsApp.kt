package com.example.duewhatsapp.util

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import java.net.URLEncoder

/**
 * WhatsApp deep-link helpers. We never claim delivery/read: the app only opens WhatsApp with a
 * prefilled message and the user must press Send inside WhatsApp.
 */
object WhatsApp {
    const val PACKAGE_WHATSAPP = "com.whatsapp"
    const val PACKAGE_BUSINESS = "com.whatsapp.w4b"

    /**
     * Builds a wa.me URL. The phone path segment contains digits only (no leading "+"), as
     * required by wa.me. Returns null when the phone number is invalid.
     */
    fun buildWaMeUrl(
        phoneRaw: String,
        message: String,
    ): String? {
        val digits = Formatters.normalizePhone(phoneRaw)
        return if (digits == null || digits.length !in 8..15 || !digits.all { it.isDigit() }) {
            null
        } else {
            val encoded = URLEncoder.encode(message, "UTF-8").replace("+", "%20")
            "https://wa.me/$digits?text=$encoded"
        }
    }

    /**
     * Opens WhatsApp (regular, then Business), falling back to any handler for the wa.me link.
     * Returns true only if an activity was actually started — not that a message was sent.
     */
    fun send(
        context: Context,
        phoneRaw: String,
        message: String,
    ): Boolean {
        val url = buildWaMeUrl(phoneRaw, message)
        return if (url == null) {
            false
        } else {
            val base = Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            val candidates =
                listOf(
                    Intent(base).setPackage(PACKAGE_WHATSAPP),
                    Intent(base).setPackage(PACKAGE_BUSINESS),
                    Intent(base),
                )
            candidates.any { intent ->
                try {
                    context.startActivity(intent)
                    true
                } catch (_: ActivityNotFoundException) {
                    false
                } catch (_: SecurityException) {
                    false
                }
            }
        }
    }

    /** Dial intent using a normalized phone number, or null when invalid. */
    fun dialIntent(phoneRaw: String): Intent? {
        val digits = Formatters.normalizePhone(phoneRaw) ?: return null
        return Intent(Intent.ACTION_DIAL, Uri.parse("tel:+$digits"))
    }
}
