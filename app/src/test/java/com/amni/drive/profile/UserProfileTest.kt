package com.amni.drive.profile
import org.junit.Assert.assertEquals
import org.junit.Test
class UserProfileTest {
    @Test fun blankNameGreetsWithoutAName() {
        assertEquals("Good morning", UserProfile.greeting(8, ""))
        assertEquals("Good afternoon", UserProfile.greeting(13, "  "))
        assertEquals("Good evening", UserProfile.greeting(20, ""))
    }
    @Test fun namedGreeting() { assertEquals("Good morning, Sam", UserProfile.greeting(8, "Sam")) }
    @Test fun sanitizeTrimsCollapsesAndCaps() {
        assertEquals("Mary Ann", UserProfile.sanitize("  Mary \n  Ann\t"))
        assertEquals(24, UserProfile.sanitize("x".repeat(80)).length)
        assertEquals("", UserProfile.sanitize("\u0000\u0007"))
    }
    @Test fun neverDefaultsToTheDeveloper() { assertEquals("", UserProfile.name.value) }
}
