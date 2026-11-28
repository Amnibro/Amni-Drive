package com.amni.drive.map
object NavGuide {
    data class Row(val idx: Int, val arrow: String, val text: String, val street: String, val distM: Double, val distText: String)
    data class Plan(val now: Row, val next: List<Row>, val remainingM: Double, val remainingS: Double, val arrived: Boolean)
    private fun row(steps: List<RouteStep>, idx: Int, distM: Double): Row {
        val s = steps[idx]
        return Row(idx, TurnGuidance.arrowFor(s.type, s.modifier), TurnGuidance.phrase(s.type, s.modifier, s.name), s.name, distM, TurnGuidance.distText(distM))
    }
    fun plan(route: RouteResult, lat: Double, lon: Double, fromIdx: Int, maxNext: Int = 6): Plan? {
        val steps = route.steps
        val cue = TurnGuidance.cue(route, lat, lon, fromIdx) ?: return null
        val idx = cue.idx
        val now = row(steps, idx, cue.distM)
        var acc = cue.distM
        val next = ArrayList<Row>()
        var k = idx
        while (k < steps.lastIndex && next.size < maxNext) {
            acc += steps[k].distanceM
            k++
            next.add(row(steps, k, acc))
        }
        var rem = cue.distM
        for (j in idx until steps.lastIndex) rem += steps[j].distanceM
        val secs = if (route.distanceM > 1.0) route.durationS * (rem / route.distanceM).coerceIn(0.0, 1.0) else 0.0
        return Plan(now, next, rem, secs, steps[idx].type == "arrive" && cue.distM < TurnGuidance.ADVANCE_M * 2)
    }
    fun etaText(remainingS: Double): String {
        val m = Math.round(remainingS / 60.0).toInt().coerceAtLeast(0)
        return if (m < 60) "$m min" else "${m / 60} h ${m % 60} min"
    }
    fun remainText(remainingM: Double): String = if (remainingM < 160.0) "${(remainingM * 3.28084).toInt()} ft" else "%.1f mi".format(remainingM / 1609.34)
}
