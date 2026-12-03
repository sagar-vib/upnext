package com.sidd.upnext.agenda

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MeetingLinkTest {
    private fun detect(url: String? = null, location: String? = null, notes: String? = null) = MeetingLinks.detect(url, location, notes)

    @Test
    fun findsServicesInLocationAndNotes() {
        assertEquals(MeetingLink(MeetingService.Zoom, "https://us02web.zoom.us/j/8123456789?pwd=abc"), detect(location = "https://us02web.zoom.us/j/8123456789?pwd=abc"))
        assertEquals(MeetingLink(MeetingService.Meet, "https://meet.google.com/abc-defg-hij"), detect(notes = "Join with Google Meet: https://meet.google.com/abc-defg-hij."))
        assertEquals(MeetingService.Teams, detect(notes = "<a href=\"https://teams.microsoft.com/l/meetup-join/19%3ameeting\">Join</a>")?.service)
    }

    @Test
    fun theEarliestLinkWinsAndTheUrlFieldComesFirst() {
        assertEquals(MeetingService.Meet, detect(notes = "Backup https://meet.google.com/x then https://zoom.us/j/1 ")?.service)
        assertEquals(MeetingService.Zoom, detect(notes = "Zoom https://zoom.us/j/1 or Meet https://meet.google.com/x")?.service)
        assertEquals(MeetingService.Teams, detect(url = "https://teams.live.com/meet/123", location = "https://zoom.us/j/1")?.service)
    }

    @Test
    fun cleansUpTheUrl() {
        assertEquals("https://zoom.us/j/1?pwd=a&uname=b", detect(notes = "https://zoom.us/j/1?pwd=a&amp;uname=b!!")?.url)
        val wrapped = "https://nam12.safelinks.protection.outlook.com/?url=https%3A%2F%2Fzoom.us%2Fj%2F42%3Fpwd%3Dx&amp;data=05"
        assertEquals("https://zoom.us/j/42?pwd=x", detect(notes = "Join: $wrapped")?.url)
    }

    @Test
    fun fallsBackToAPlainUrlInTheLocation() {
        assertEquals(MeetingLink(MeetingService.Other, "https://example.com/room/7"), detect(location = " https://example.com/room/7 "))
        assertNull(detect(location = "Room 4 https://example.com"))
        assertNull(detect(location = "Conference room B"))
        assertNull(detect(notes = "https://example.com/room/7"))
    }
}
