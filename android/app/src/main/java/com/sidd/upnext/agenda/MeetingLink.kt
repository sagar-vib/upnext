package com.sidd.upnext.agenda

import java.net.URI
import java.net.URLDecoder

private const val URL_TAIL = """[^\s<>"'()\[\]{}]+"""

enum class MeetingService(val label: String, prefix: String?) {
    Meet("Google Meet", """https?://meet\.google\.com/"""),
    Zoom("Zoom", """https?://(?:[a-z0-9-]+\.)*zoom(?:gov)?\.(?:us|com)/(?:j|my|w|s|wc/join)/"""),
    Teams("Teams", """https?://teams\.(?:microsoft|live)\.com/(?:l/meetup-join|meet|dl/launcher)/"""),
    Webex("Webex", """https?://(?:[a-z0-9-]+\.)*webex\.com/(?:meet/|join/|[a-z0-9-]+/j\.php)"""),
    Slack("Slack huddle", """https?://app\.slack\.com/huddle/"""),
    Whereby("Whereby", """https?://(?:[a-z0-9-]+\.)?whereby\.com/"""),
    Around("Around", """https?://(?:meet\.)?around\.co/"""),
    Chime("Chime", """https?://(?:app\.)?chime\.aws/"""),
    GoTo("GoTo Meeting", """https?://(?:global\.gotomeeting\.com/join|meet\.goto\.com|app\.goto\.com/meeting|gotomeet\.me)/"""),
    Jitsi("Jitsi", """https?://meet\.jit\.si/"""),
    Discord("Discord", """https?://(?:(?:www\.)?discord(?:app)?\.com/channels|discord\.gg)/"""),
    FaceTime("FaceTime", """https?://facetime\.apple\.com/join"""),
    Skype("Skype", """https?://join\.skype\.com/"""),
    Other("meeting", null);

    /** Matches a whole join URL for this service. */
    internal val regex: Regex? = prefix?.let { Regex(it + URL_TAIL, RegexOption.IGNORE_CASE) }
}

data class MeetingLink(val service: MeetingService, val url: String)

/** Finds join links the same way the Mac app does. */
object MeetingLinks {
    private val safeLinks = Regex("""https?://[a-z0-9.-]*safelinks\.protection\.outlook\.com/\?[^\s<>"']+""", RegexOption.IGNORE_CASE)

    /** Looks for a join link in the event URL, then location, then notes. Falls back to a plain URL in the location. */
    fun detect(url: String?, location: String?, notes: String?): MeetingLink? {
        for(text in listOf(url, location, notes)) {
            if(text.isNullOrEmpty()) continue
            firstLink(unwrapSafeLinks(text))?.let { return it }
        }
        return plainUrl(location)
    }

    /** The link that appears first in [text], whichever service it's for. */
    private fun firstLink(text: String): MeetingLink? =
        MeetingService.entries
            .mapNotNull { service -> service.regex?.find(text)?.let { it to service } }
            .minByOrNull { (match, _) -> match.range.first }
            ?.let { (match, service) -> MeetingLink(service, trimmed(match.value)) }

    private fun trimmed(raw: String): String = raw.replace("&amp;", "&").trimEnd { it in ".,;:!?*" }

    private fun plainUrl(location: String?): MeetingLink? {
        val value = location?.trim()?.takeIf { it.isNotEmpty() && ' ' !in it } ?: return null
        val uri = runCatching { URI(value) }.getOrNull() ?: return null
        if(uri.scheme?.lowercase() !in setOf("http", "https") || uri.host == null) return null
        return MeetingLink(MeetingService.Other, value)
    }

    /** Outlook wraps links in safelinks.protection.outlook.com redirects. Swap in the real URL. */
    private fun unwrapSafeLinks(text: String): String {
        if("safelinks" !in text) return text
        return safeLinks.replace(text) { match ->
            val query = match.value.replace("&amp;", "&").substringAfter('?')
            query.split('&')
                .firstOrNull { it.startsWith("url=") }
                ?.let { URLDecoder.decode(it.removePrefix("url=").replace("+", "%2B"), Charsets.UTF_8.name()) }
                ?: match.value
        }
    }
}
