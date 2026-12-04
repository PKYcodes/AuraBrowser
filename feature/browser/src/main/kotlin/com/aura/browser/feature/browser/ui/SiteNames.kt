package com.aura.browser.feature.browser.ui

import android.net.Uri

private val KNOWN_SITES = mapOf(
    "youtube.com" to "YouTube",
    "youtu.be" to "YouTube",
    "instagram.com" to "Instagram",
    "twitter.com" to "Twitter",
    "x.com" to "Twitter",
    "facebook.com" to "Facebook",
    "reddit.com" to "Reddit",
    "linkedin.com" to "LinkedIn",
    "telegram.org" to "Telegram",
    "web.telegram.org" to "Telegram",
    "discord.com" to "Discord",
    "whatsapp.com" to "WhatsApp",
    "web.whatsapp.com" to "WhatsApp",
    "pinterest.com" to "Pinterest",
    "snapchat.com" to "Snapchat",
    "github.com" to "GitHub",
    "wikipedia.org" to "Wikipedia",
    "duckduckgo.com" to "DuckDuckGo",
    "mail.google.com" to "Gmail",
    "accounts.google.com" to "Google Account",
    "google.com" to "Google",
)

/** The only thing shown in the top bar: a short site name, never the URL. */
fun siteLabel(url: String): String {
    val host = (Uri.parse(url).host ?: return "Browser").removePrefix("www.").removePrefix("m.")
    KNOWN_SITES.entries.firstOrNull { host == it.key || host.endsWith("." + it.key) }?.let { return it.value }
    val core = host.split('.').let { parts -> if (parts.size >= 2) parts[parts.size - 2] else parts.first() }
    return core.replaceFirstChar { it.uppercase() }
}
