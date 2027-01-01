package dev.lifestyleagent.core

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.sqrt

/** A horizontal slice, in cm: an ellipse [a] wide and [b] deep each way, centred at ([x], [z]), [y] above the floor. */
data class BodyRing(val y: Double, val x: Double, val z: Double, val a: Double, val b: Double) {
    val girth: Double get() = 2 * PI * sqrt((a * a + b * b) / 2)
}

/** A plain mannequin. Each of [parts] is a stack of slices, ready to be drawn. [measured] tells which girths are real,
 * and [doubtful] which were left out because they do not fit a body of this height and weight. */
data class BodyShape(
    val heightCm: Double,
    val parts: List<List<BodyRing>>,
    val measured: Set<Girth>,
    val doubtful: Set<Girth> = emptySet(),
    /** The slice where each girth is taken, for pointing at it. */
    val places: Map<Girth, BodyRing> = emptyMap(),
) {
    companion object {
        /** Girth as a share of height at a BMI of 23; a missing measurement is estimated from it. */
        private val MALE = mapOf(
            Girth.NECK to .215, Girth.SHOULDER to .66, Girth.CHEST to .55, Girth.WAIST to .47, Girth.HIP to .55, Girth.HEAD to .325,
            Girth.LEFT_ARM to .172, Girth.RIGHT_ARM to .172, Girth.LEFT_THIGH to .315, Girth.RIGHT_THIGH to .315,
            Girth.LEFT_CALF to .208, Girth.RIGHT_CALF to .208,
        )
        private val FEMALE = MALE + mapOf(
            Girth.NECK to .193, Girth.SHOULDER to .61, Girth.CHEST to .53, Girth.WAIST to .435, Girth.HIP to .585,
            Girth.LEFT_ARM to .163, Girth.RIGHT_ARM to .163, Girth.LEFT_THIGH to .335, Girth.RIGHT_THIGH to .335,
            Girth.LEFT_CALF to .212, Girth.RIGHT_CALF to .212,
        )

        /** A measurement this far from the estimate is taken for a slip of the tape. */
        private val FITS = .65..1.6

        fun of(p: Profile, girths: Map<Girth, Double>): BodyShape {
            val h = p.heightCm
            val bmi = p.weightKg / (h / 100 * h / 100)
            val build = sqrt(bmi / 23).coerceIn(0.75, 1.6)
            val usual = if (p.sex == Sex.MALE) MALE else FEMALE
            fun estimate(part: Girth) = usual.getValue(part) * h * if (part == Girth.HEAD) 1.0 else build
            val (fitting, doubtful) = girths.entries.partition { (part, cm) -> cm / estimate(part) in FITS }
            val used = fitting.associate { it.key to it.value }
            fun g(part: Girth) = used[part] ?: estimate(part)

            fun ring(y: Double, girth: Double, depth: Double, x: Double = 0.0, z: Double = 0.0): BodyRing {
                val a = girth / (2 * PI * sqrt((1 + depth * depth) / 2))
                return BodyRing(y * h, x, z, a, a * depth)
            }

            val neck = g(Girth.NECK)
            val shoulder = ring(.805, g(Girth.SHOULDER), .42)
            val chest = ring(.725, g(Girth.CHEST), .68)
            val waist = ring(.615, g(Girth.WAIST), .74)
            val hip = ring(.515, g(Girth.HIP), .72)
            val torso = listOf(
                ring(.875, neck, 1.0), ring(.850, neck * 1.03, .95), ring(.830, (neck + shoulder.girth) / 2, .55),
                shoulder, ring(.775, (shoulder.girth + chest.girth) / 2, .55), chest,
                ring(.665, (chest.girth + waist.girth) / 2, .70), waist, ring(.565, (waist.girth + hip.girth) / 2, .72),
                hip, ring(.475, hip.girth * .93, .74),
            )

            val head = g(Girth.HEAD) / (2 * PI * sqrt((1 + 1.25 * 1.25) / 2))
            val skull = (0..16).map { i ->
                val t = i / 16.0
                val jaw = .80 + .20 * (t / .5).coerceAtMost(1.0) // narrower towards the chin
                val a = head * sin(PI * (.17 + .83 * t)).coerceAtLeast(.02).let { sqrt(it) } * jaw
                BodyRing((.858 + .142 * t) * h, 0.0, head * .12, a, a * 1.25)
            }

            fun leg(side: Int, thigh: Double, calf: Double): List<BodyRing> {
                val r = thigh / (2 * PI)
                val top = maxOf(hip.a - r, r * 1.02)
                val foot = minOf(top, .055 * h)
                fun x(t: Double) = side * (top + (foot - top) * t)
                val knee = (thigh * .45 + calf * .55) * .97
                return listOf(
                    ring(.480, thigh, 1.0, x(.0)), ring(.440, thigh * .98, 1.0, x(.1)), ring(.370, thigh * .86, 1.0, x(.3)),
                    ring(.285, knee, 1.0, x(.5)), ring(.215, calf, 1.0, x(.7), -.006 * h), ring(.130, calf * .78, 1.0, x(.85)),
                    ring(.055, calf * .62, 1.1, x(1.0)), ring(.030, calf * .78, 1.7, x(1.0), .018 * h), ring(.004, calf * .95, 2.3, x(1.0), .032 * h),
                )
            }

            fun arm(side: Int, girth: Double): List<BodyRing> {
                val r = girth / (2 * PI)
                val top = shoulder.a - r * .75
                val elbow = maxOf(top + .018 * h, waist.a + r + .02 * h)
                val wrist = maxOf(elbow + .012 * h, hip.a + r * .7 + .02 * h)
                return listOf(
                    ring(.832, girth * .25, 1.0, side * (top - r * .35)), ring(.822, girth * .72, 1.0, side * (top - r * .2)),
                    ring(.800, girth * 1.0, 1.0, side * top), ring(.770, girth * 1.08, 1.0, side * top),
                    ring(.710, girth, 1.0, side * (top * .55 + elbow * .45)), ring(.630, girth * .84, 1.0, side * elbow),
                    ring(.590, girth * .86, 1.0, side * (elbow * .75 + wrist * .25)), ring(.490, girth * .55, .8, side * wrist, .012 * h),
                    ring(.455, girth * .66, 1.7, side * wrist, .016 * h), ring(.405, girth * .46, 1.7, side * wrist, .020 * h),
                    ring(.392, girth * .15, 1.7, side * wrist, .021 * h),
                )
            }

            // The body faces the viewer, so its left is on positive x.
            val leftArm = arm(1, g(Girth.LEFT_ARM)); val rightArm = arm(-1, g(Girth.RIGHT_ARM))
            val leftLeg = leg(1, g(Girth.LEFT_THIGH), g(Girth.LEFT_CALF)); val rightLeg = leg(-1, g(Girth.RIGHT_THIGH), g(Girth.RIGHT_CALF))
            fun List<BodyRing>.at(share: Double) = minBy { abs(it.y - share * h) }
            val places = mapOf(
                Girth.HEAD to skull.maxBy { it.a }, Girth.NECK to torso.first(), Girth.SHOULDER to shoulder,
                Girth.CHEST to chest, Girth.WAIST to waist, Girth.HIP to hip,
                Girth.LEFT_ARM to leftArm.at(.710), Girth.RIGHT_ARM to rightArm.at(.710),
                Girth.LEFT_THIGH to leftLeg.at(.480), Girth.RIGHT_THIGH to rightLeg.at(.480),
                Girth.LEFT_CALF to leftLeg.at(.215), Girth.RIGHT_CALF to rightLeg.at(.215),
            )
            val parts = listOf(
                smooth(torso, 4), skull,
                smooth(leftArm, 4), smooth(rightArm, 4),
                smooth(leftLeg, 4), smooth(rightLeg, 4),
            )
            return BodyShape(h, parts, used.keys, doubtful.map { it.key }.toSet(), places)
        }

        /** The newest value of each part: one session may hold only some of them. */
        fun latest(readings: List<GirthReading>): Map<Girth, Double> =
            readings.sortedBy { it.time }.fold(emptyMap()) { all, r -> all + r.cm }

        /** Catmull-Rom through the given slices, so they are kept exactly and the rest is rounded. */
        private fun smooth(rings: List<BodyRing>, steps: Int): List<BodyRing> = buildList {
            fun at(i: Int) = rings[i.coerceIn(rings.indices)]
            for (i in 0 until rings.lastIndex) for (s in 0 until steps) {
                val t = s.toDouble() / steps
                fun mix(f: (BodyRing) -> Double): Double {
                    val (p0, p1, p2, p3) = listOf(f(at(i - 1)), f(at(i)), f(at(i + 1)), f(at(i + 2)))
                    return p1 + t / 2 * (p2 - p0 + t * (2 * p0 - 5 * p1 + 4 * p2 - p3 + t * (3 * (p1 - p2) + p3 - p0)))
                }
                add(BodyRing(mix { it.y }, mix { it.x }, mix { it.z }, mix { it.a }.coerceAtLeast(.3), mix { it.b }.coerceAtLeast(.3)))
            }
            add(rings.last())
        }
    }
}
