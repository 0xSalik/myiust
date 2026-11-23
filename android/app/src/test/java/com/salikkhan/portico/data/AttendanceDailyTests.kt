package com.salikkhan.portico.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Tests for the daily attendance grid and the portal's navigation menu. */
class AttendanceDailyTests {
    private fun fixture(name: String): String =
        checkNotNull(javaClass.classLoader?.getResourceAsStream("fixtures/$name")) {
            "Missing fixture $name"
        }.bufferedReader().use { it.readText() }

    @Test
    fun monthOptionsCarryThePortalsLabels() {
        val descriptor = AttendanceParser.formDescriptor(fixture("attendance-monthly.html"))
        assertNotNull(descriptor)
        assertEquals(6, descriptor!!.monthOptions.size)
        assertEquals(
            listOf("August", "September", "October", "November", "December", "January"),
            descriptor.monthOptions.map { it.label },
        )
        assertEquals("ctl00\$cphMain\$dlMonth\$ctl00\$chkMonth", descriptor.monthOptions.first().field)
        assertEquals(11, descriptor.monthOptions[3].monthNumber)
        assertEquals("NOV", descriptor.monthOptions[3].shortLabel)
        assertNotNull(descriptor.monthOption("November"))
        assertFalse(descriptor.monthOption("March") != null)
    }

    @Test
    fun dailyButtonAppearsAfterGetDetails() {
        val before = AttendanceParser.formDescriptor(fixture("attendance-monthly.html"))
        assertNull(before!!.dailyButtonField)

        val after = AttendanceParser.formDescriptor(fixture("attendance-monthly-details.html"))
        assertEquals("ctl00\$cphMain\$btnDailyAttendance", after!!.dailyButtonField)
        assertEquals("Daily Attendance", after.dailyButtonValue)
    }

    @Test
    fun dailyGridHasDatesAndWeekdays() {
        val daily = AttendanceParser.parseDailyPage(
            html = fixture("attendance-daily.html"),
            course = Course("5629", "Operating System"),
            session = "AUTUMN-2026",
            month = "November",
        )
        assertEquals("Operating System", daily.courseName)
        assertEquals("AUTUMN-2026", daily.session)
        assertEquals("November", daily.month)
        assertEquals(11, daily.monthNumber)
        assertEquals("SAMPLE-ROLL-02", daily.rollNumber)
        assertEquals(listOf(9, 10), daily.days.map { it.day })
        assertEquals(listOf("2", "1"), daily.days.map { it.value })
        assertEquals(3, daily.total)
        assertEquals(listOf("Monday", "Tuesday"), daily.days.map { it.weekday })
        assertEquals("9 Nov 2026", daily.days.first().dateLabel)
    }

    @Test
    fun dailyGridReadsHiddenFieldsWhenArgumentsAreMissing() {
        val daily = AttendanceParser.parseDailyPage(fixture("attendance-daily.html"))
        assertEquals("AUTUMN-2026", daily.session)
        assertEquals("5629", daily.courseId)
        assertEquals(11, daily.monthNumber)
        assertEquals(3, daily.total)
    }

    @Test
    fun attendanceCalendarUsesTheSessionYear() {
        assertEquals(2026, AttendanceCalendar.yearFor(11, "AUTUMN-2026"))
        assertEquals(2027, AttendanceCalendar.yearFor(1, "AUTUMN-2026"))
        assertEquals(2026, AttendanceCalendar.yearFor(3, "SPRING-2026"))
        assertEquals(2025, AttendanceCalendar.yearFor(8, "SPRING-2026"))
        assertEquals("Monday", AttendanceCalendar.weekday(9, 11, "AUTUMN-2026"))
        assertEquals("9 Nov 2026", AttendanceCalendar.dateLabel(9, 11, "AUTUMN-2026"))
    }

    @Test
    fun monthlyDetailsPageShowsOnlyTheSelectedMonth() {
        val snapshot = AttendanceParser.parseCoursePage(
            html = fixture("attendance-monthly-details.html"),
            course = Course("5629", "Operating System"),
            session = "AUTUMN-2026",
            requiredPercentage = 75.0,
        )
        assertNotNull(snapshot)
        assertEquals(listOf("NOV"), snapshot!!.months.map { it.month })
        assertEquals(3, snapshot.months.first().attended)
        assertEquals(3, snapshot.attended)
        assertEquals(3, snapshot.held)
    }

    @Test
    fun portalMenuIsReadFromAnyAuthenticatedPage() {
        val items = PortalMenuParser.items(fixture("service-account-details.html"))
        assertTrue(items.isNotEmpty())
        fun href(title: String) = items.firstOrNull { it.title.equals(title, ignoreCase = true) }?.href
        assertEquals("TransportCancelForm", href("Cancel Bus"))
        assertEquals("HostelCancelForm", href("Cancel Hostel"))
        assertEquals("AccountDetails", href("Pending Dues"))
        assertEquals(true, items.firstOrNull { it.title == "E-Content" }?.isExternal)
        assertNotNull(items.firstOrNull { it.title == "Cancel Bus" }?.group?.contains("Transport"))
        assertTrue(items.none { it.title.contains("Log off", ignoreCase = true) })
        assertTrue(items.none { it.group.contains("IUST") })
    }

    @Test
    fun catalogUsesLiveRoutesAndKeepsDestructiveServicesOnThePortal() {
        val menu = PortalMenuParser.items(fixture("service-account-details.html"))
        val services = ServiceCatalog.resolved(menu, "https://studentservice.iust.ac.in/Services/")
        val registration = services.first { it.title == "Semester Registration" }
        assertTrue(registration.liveRoute!!.contains("RegistrationForm"))
        assertTrue(registration.liveRoute!!.contains("NotId="))

        val bus = services.first { it.title == "Cancel Bus" }
        assertEquals(ServiceBehavior.WebPage, bus.behavior)
        assertTrue(bus.isDestructive)
        assertEquals("https://studentservice.iust.ac.in/Services/TransportCancelForm", bus.liveRoute)

        val transport = services.first { it.title == "Transport Apply" }
        assertEquals("https://studentservice.iust.ac.in/Services/TransportApplication", transport.liveRoute)
        val hostel = services.first { it.title == "Hostel Apply" }
        assertEquals("https://studentservice.iust.ac.in/Services/HostelApplicationForm", hostel.liveRoute)
    }

    private fun assertNull(value: Any?) {
        if (value != null) throw AssertionError("Expected null, got $value")
    }
}
