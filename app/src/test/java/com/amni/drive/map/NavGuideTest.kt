package com.amni.drive.map
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
class NavGuideTest {
    private fun st(t: String, m: String, n: String, lat: Double, d: Double) = RouteStep(t, m, n, lat, -80.0, d)
    private val route = RouteResult(
        listOf(RoutePoint(40.0, -80.0), RoutePoint(40.03, -80.0)), listOf(10.0), 3000.0, 300.0,
        listOf(st("depart", "", "Main St", 40.000, 1000.0), st("turn", "left", "Oak Ave", 40.009, 1500.0), st("turn", "right", "Pine Rd", 40.0225, 500.0), st("arrive", "", "", 40.027, 0.0))
    )
    @Test fun firstManeuverIsTheNextTurnNotTheDepartStep() {
        val p = NavGuide.plan(route, 40.0, -80.0, 0)!!
        assertEquals(1, p.now.idx)
        assertEquals("←", p.now.arrow)
        assertTrue(p.now.text.contains("Oak Ave"))
        assertEquals(2, p.next.size)
    }
    @Test fun upcomingDistancesAccumulateAlongTheRoute() {
        val p = NavGuide.plan(route, 40.0, -80.0, 0)!!
        assertTrue(p.next[0].distM > p.now.distM)
        assertEquals(p.now.distM + 1500.0, p.next[0].distM, 0.5)
        assertEquals(p.now.distM + 2000.0, p.next[1].distM, 0.5)
    }
    @Test fun remainingShrinksAsYouProgress() {
        val a = NavGuide.plan(route, 40.0, -80.0, 0)!!
        val b = NavGuide.plan(route, 40.0095, -80.0, 0)!!
        assertTrue(b.remainingM < a.remainingM)
        assertTrue(b.remainingS < a.remainingS)
    }
    @Test fun noStepsGivesNoPlan() {
        assertEquals(null, NavGuide.plan(RouteResult(emptyList(), emptyList(), 0.0, 0.0), 0.0, 0.0, 0))
    }
    @Test fun etaAndRemainText() {
        assertEquals("5 min", NavGuide.etaText(300.0))
        assertEquals("1 h 5 min", NavGuide.etaText(3900.0))
        assertEquals("100 ft", NavGuide.remainText(30.48))
        assertEquals("1.0 mi", NavGuide.remainText(1609.34))
    }
}
