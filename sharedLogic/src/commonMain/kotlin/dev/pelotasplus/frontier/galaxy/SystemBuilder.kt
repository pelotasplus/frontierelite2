package dev.pelotasplus.frontier.galaxy

import dev.pelotasplus.frontier.data.Program
import dev.pelotasplus.frontier.numbers.Num
import dev.pelotasplus.frontier.numbers.Numbers
import dev.pelotasplus.frontier.texts.Names

/**
 * Makes the bodies around a star from four numbers (el2m00:3f20): a random walk outwards from the star that
 * shares out its matter, the same around each body for its moons, and then what people have built there.
 */
class SystemBuilder(program: Program, private val numbers: Numbers, private val names: Names) {
    private val tables = program["el2m00"]

    fun build(from: Origin, leftovers: Leftovers = Leftovers.NONE): StarSystem {
        val work = Work(from, leftovers)
        val byHand = from.seed ushr 16 == 0
        if (byHand) work.copy() else work.make()
        return work.finish(byHand)
    }

    private inner class Work(private val from: Origin, private val old: Leftovers) {
        private val list = old.list.copyOf(SPACE)

        /** The state of the dice: a throw is the low word of [a] after a step. */
        private var a = 0
        private var b = 0

        /** How many bodies there are, and the place where the next goes. */
        private var count = 0
        private var next = 0

        /** The place of the body being made or its last settlement. */
        private var at = 0

        /** The body others now go around, and the one a settlement belongs to, both from 1. */
        private var parent = 0
        private var planet = 0

        /** The count before the last body; -1 where the original never wrote it. */
        private var before = -1
        private var companions = from.companions and 0xFF
        private var starsLeft = companions
        private var mass = 0
        private var major = 0
        private var stars = 0
        private var settled = 0
        private var orbital = 0

        /** The last number or letter in a name, at each depth. */
        private var last = IntArray(3)
        private var depth = 0

        /** Where the way outwards from the last body starts. */
        private var inner = 0

        /** Where the original's register DI points: the tilt of an orbit takes a word from there. -1 before its first use. */
        private var pointer = -1

        private fun u8(at: Int) = list[at].toInt() and 0xFF
        private fun u16(at: Int) = u8(at) or (u8(at + 1) shl 8)
        private fun s16(at: Int) = signed(u16(at))
        private fun i32(at: Int) = u16(at) or (u16(at + 2) shl 16)
        private fun num(at: Int) = Num(u16(at), u16(at + 2))
        private fun put8(at: Int, value: Int) { list[at] = value.toByte() }
        private fun put16(at: Int, value: Int) { put8(at, value); put8(at + 1, value shr 8) }
        private fun put32(at: Int, value: Int) { put16(at, value); put16(at + 2, value shr 16) }
        private fun put(at: Int, value: Num) { put16(at, value.mantissa); put16(at + 2, value.exponent) }
        private fun put(at: Int, text: ByteArray) { text.copyInto(list, at) }

        /** el2m00:4df5. */
        private fun random(): Int {
            b += a
            a = a.rotateLeft(3) + b
            b = b.rotateLeft(5)
            a += b
            return a
        }

        // ------------------------------------------------------------- one body

        /** A name of its own from the body's seed (el2m00:4db8). */
        private fun callIt(at: Int, kind: Int) {
            put8(at + 0x3B, u8(at + 0x3B) or 0x80)
            val name = names.of(kind, i32(at + 4)) + 0
            put(at + 0x22, name)
            pointer = at + 0x22 + name.size
        }

        /** el2m00:468a. False for so little mass that there is no body. */
        private fun body(at: Int, mass: Int, axis: Int, unit: Int, around: Int): Boolean {
            // ORIGINAL BUG: a mass above every limit makes the game search for ever (Beta Lyrae). Here it takes the last class.
            val c = (0..<CLASSES).firstOrNull { mass.toUInt() < tables.i32(0xFF + 4 * it).toUInt() } ?: (CLASSES - 1)
            val model = tables.u16(0xD1 + 2 * c)
            put32(at + 0x18, tables.i32(0x1B7 + 4 * c))
            put16(at + 0x0A, tables.u16(0xA3 + 2 * c))
            put16(at + 0x20, tables.u16(0x189 + 2 * c))
            put16(at + 0x0C, model)
            inner = tables.u16(0x15B + 2 * c)
            this.at = at
            pointer = 2 * c
            if (model == 0) return false
            major++
            if (isStar(mass)) {
                nameStar(at)
            } else if (u8(around + 0x3B) and 0x80 != 0) {
                put32(at + 4, b)
                callIt(at, 10)
            } else {
                nameAfter(at, around)
            }
            orbit(at, mass, axis, unit, around, tables.u16(0x213 + 2 * c))
            return true
        }

        private fun nameStar(at: Int) {
            put(at + 0x22, from.name + ' '.code.toByte())
            pointer = at + 0x22 + from.name.size + 1
            stars++
            if (parent != 0) put8(pointer++, stars + 0x40)
            put8(pointer, 0)
        }

        /** The parent's name and a number, a letter, or a number again (el2m00:474b). */
        private fun nameAfter(at: Int, around: Int) {
            val start = around + 0x22
            var end = start
            while (list[end].toInt() != 0) end++
            var name = list.copyOfRange(start, end)
            val level = minOf(depth, 2)
            last[level] = last[level] + 1 and 0xFF
            var n = last[level]
            if (level == 0 && s8(n) >= 10) {
                name += '1'.code.toByte()
                n -= 10
            }
            put(at + 0x22, name + (n + (if (level == 1) 0x60 else 0x30)).toByte())
            pointer = at + 0x22 + name.size + 1
            put8(pointer, 0)
        }

        /** Seconds for one orbit: 0.7412 times the root of the axis cubed over the mass. */
        private fun period(axis: Num, mass: Num): Num {
            val cube = numbers.mul(axis, numbers.mul(axis, axis))
            return numbers.mul(Num(0x5EDB, 0), numbers.root(numbers.div(cube, mass)))
        }

        /** Around the point between two stars the mass that pulls is twice as far away. */
        private fun pulled(size: Num, above: Int, apart: Int) = if (u16(above + 0x0A) == 0 && apart <= 0x81) Num(size.mantissa, size.exponent + 1) else size

        /** el2m00:47d8. */
        private fun orbit(at: Int, mass: Int, axis: Int, unit: Int, around: Int, maker: Int) {
            val far = (axis.toLong() * unit.toUInt().toLong() shr 16).toInt()
            put32(at + 0x0E, far)
            if (far != 0) {
                val size = numbers.make(far).let { Num(it.mantissa, it.exponent + 0x19) }
                put(at + 0x0E, size)
                var period = Num(0)
                if (parent != 0) {
                    pointer = around
                    period = period(pulled(size, around, at - around), num(around))
                }
                put(at + 0x14, period)
                put16(at + 0x12, a)
            }
            put32(at + 4, b)
            count++
            put16(at + 8, parent)
            put(at, massOf(mass))
            var high = a ushr 16
            put16(at + 0x1C, high * high ushr 24)
            high = low((high ushr 3) or (high shl 13))
            // ORIGINAL BUG: what is added is meant to be the parent's word, and is any the register points at.
            put16(at + 0x1E, (high * high ushr 20) + if (pointer < 0) old.tilt else u16(pointer + 0x3E))
            high = b ushr 16
            put16(at + 0x3E, high * high ushr 17)
            put8(at + 0x3A, high * high ushr 17 and 3)
            put8(at + 0x3B, depth)
            if (s16(at + 0x20) <= 1000) put16(at + 0x20, u16(at + 0x20) + warmth(at))
            put16(at + 0x3C, 0)
            planet = count
            if (maker != 0) people(maker, at, mass)
        }

        private fun massOf(mass: Int) = numbers.make(mass).let { Num(it.mantissa, it.exponent + 0x3F) }

        /** The fourth root of light over distance squared, for every body above (el2m00:48ee). */
        private fun warmth(at: Int): Int {
            var total = Num(0)
            var below = at
            while (u16(below + 8) != 0) {
                val above = (u16(below + 8) - 1) * Body.SIZE
                val light = i32(above + 0x18)
                if (light != 0) {
                    val strength = numbers.make(light).let { Num(it.mantissa, it.exponent + 0x32) }
                    val part = numbers.div(strength, num(below + 0x0E))
                    total = numbers.add(numbers.mul(part, part), total)
                }
                below = above
            }
            return numbers.whole(numbers.root(numbers.root(total)))
        }

        // ------------------------------------------------------- kinds of world

        /** The maker of a class, by its place in the original. */
        private fun people(maker: Int, at: Int, mass: Int) = when (maker) {
            0x4990 -> rocky(at, mass)
            0x4ABB -> mild(at)
            0x4B69 -> cold(at)
            0x4BAD -> small(at)
            0x4BDA -> asteroid(at)
            0x4BFF -> dwarf(at)
            0x4C2C -> if (random() < 0) dwarf(at) else Unit
            0x4C27 -> if (random() < 0 && random() < 0) dwarf(at) else Unit
            else -> Unit
        }

        private fun becomes(at: Int, type: Int, model: Int) {
            put16(at + 0x0A, type)
            put16(at + 0x0C, model)
        }

        private fun warm(at: Int, temperature: Int) = put16(at + 0x20, temperature)

        /** el2m00:4990. */
        private fun rocky(at: Int, mass: Int) {
            val people = from.population and 0xFF
            val cool = s16(at + 0x20)
            when {
                u16(at + 0x20) > 0x139 -> {
                    becomes(at, 0x18, 0x84)
                    warm(at, cool + (low(mass) shr 1))
                }
                u16(at + 0x20) > 0xD7 -> living(at, cool + 0x23, people)
                cool >= 0xAA -> {
                    warm(at, cool + 0x19)
                    if (people >= 0xC8) terraformed(at, cool + 0x19, people) else becomes(at, 0x0C, 0x84)
                }
                cool in 0x42..0x7B -> {
                    becomes(at, 0x0E, 0x86)
                    warm(at, cool + 0x16)
                }
                else -> mild(at)
            }
        }

        private fun living(at: Int, temperature: Int, people: Int) {
            warm(at, temperature)
            val chance = (random() and 0xFF) shr 2
            if (chance > (temperature - 0xFA and 0xFF)) {
                if (people >= 0x78) terraformed(at, temperature - 0xFA, people) else becomes(at, 0x10, 0x8E)
                return
            }
            if (people < 4) return
            callIt(at, 9)
            if (people < 0x10) return
            if (temperature <= 0x118) {
                put16(at + 0x0C, 0x8C)
                ground(people shr 6, 0x30, people)
                if (people >= 0x28) station(if (people >= 0x50) 1 else 0)
                return
            }
            if (a and 15 == 0) {
                put16(at + 0x0C, 0x8E)
                cities(0x48, people)
            } else {
                cities(0, people)
            }
        }

        /** el2m00:4a45. */
        private fun terraformed(at: Int, temperature: Int, people: Int) {
            if (temperature < 0x127) warm(at, 0x127)
            becomes(at, 0x16, 0x8A)
            callIt(at, 8)
            cities(0, people)
        }

        private fun cities(row: Int, people: Int) {
            ground(people shr 5, row, people)
            if (people >= 0x1E) station(if (people >= 0xF2) 2 else if (people >= 0x32) 1 else 0)
        }

        /** el2m00:4abb. */
        private fun mild(at: Int) {
            val people = from.population and 0xFF
            val temperature = signed(u16(at + 0x20) + 0x14)
            warm(at, temperature)
            if (people >= 0x96 && temperature in 0x111..0x139) {
                becomes(at, 0x12, 0x88)
                warm(at, 0x127)
                callIt(at, 8)
                ground(people shr 6, 0, people)
                station(if (people >= 0xB4) 1 else 0)
                return
            }
            becomes(at, 8, 0x7E)
            val lived = people >= 0xC8 && temperature >= 0xA0 || temperature >= 0xB4 && people > 6
            if (temperature > 0x212 || !lived) return
            if (s16(at + 2) >= 0x47) put16(at + 2, 0x47)
            callIt(at, 10)
            if (people >= 0x1E) ground(0, 0x18, people)
            if (people >= 0x64) station(if (people >= 0xAA) 1 else 0)
        }

        /** el2m00:4b69. */
        private fun cold(at: Int) {
            val people = from.population and 0xFF
            val temperature = s16(at + 0x20)
            if (temperature !in 0x96..0x1F4 || people <= 0xB4 && (temperature < 0xC8 || people <= 8)) return
            callIt(at, 10)
            if (people >= 0x2D) ground(0, 0x18, people)
            if (people >= 0x96) station(0)
        }

        private fun mined(at: Int) = s16(at + 0x20) >= 0xDC && from.population and 0xFF > 0x32

        /** el2m00:4bad. */
        private fun small(at: Int) {
            if (!mined(at)) return
            callIt(at, 10)
            if (from.population and 0xFF >= 0x50) ground(0, 0x18, from.population and 0xFF)
        }

        /** el2m00:4bda. */
        private fun asteroid(at: Int) {
            put(at, Num(0, 0x38))
            if (mined(at)) callIt(at, 10)
        }

        /** A white dwarf, but not as one of the first two bodies (el2m00:4bff). */
        private fun dwarf(at: Int) {
            if (count <= 2) return
            becomes(at, 0x32, 0xAE)
            warm(at, 0x2C09)
            put32(at + 0x18, 0x3E2)
            put16(at + 2, u16(at + 2) - 1)
        }

        // ---------------------------------------------------------- settlements

        /** A new record behind the last, from a template. */
        private fun settle(template: Int, seed: Int) {
            at += Body.SIZE
            put(at, tables.copy(template, Body.SIZE))
            put32(at, 0x390000)
            put32(at + 4, seed)
            put16(at + 8, planet)
            count++
            settled++
        }

        /** Up to four starports on the ground (el2m00:4c32). */
        private fun ground(many: Int, row: Int, people: Int) {
            if (settled >= MOST_SETTLEMENTS) return
            var a = a
            var b = b
            repeat(minOf(many * low(b) ushr 16, 3) + 1) {
                b += a
                a = (a.rotateLeft(5) + b).rotateLeft(16) + b
                settle(0x1D63, a)
                val spot = 0x3E99 + 4 * (count and 15)
                put16(at + 0x1E, tables.u16(spot))
                put16(at + 0x12, tables.u16(spot + 2))
                callIt(at, 6)
                put16(at + 0x0C, tables.u16(0x3E39 + (people shr 4 and 0x1E) + row + (u16(at + 6) and 6)))
                if (settled >= MOST_SETTLEMENTS) return
            }
        }

        /** One in space, of three sizes (el2m00:4d10). */
        private fun station(size: Int) {
            if (settled >= MOST_SETTLEMENTS) return
            settle(STATIONS[size], a)
            orbital++
            val axis = Num(0x7FFF, 0x22)
            put(at + 0x0E, axis)
            put(at + 0x14, period(axis, num(at + (planet - count) * Body.SIZE)))
            callIt(at, 7)
        }

        // ----------------------------------------------------- pairs and orbits

        /** Two stars and the point between them; a giant stays where it is and its companion goes around it (el2m00:50d6). */
        private fun pair(mass: Int, axis: Int, unit: Int, around: Int, apart: Int) {
            val kept = parent
            val size = mass.toUInt()
            if (size >= 0xFFFFFFEFu || size in 0xA21FE80u..<0xA6E49C0u) {
                body(next, mass, axis, unit, around)
                next = at + Body.SIZE
                parent = count
                body(next, mass ushr 2, apart, unit, around)
                next = at + Body.SIZE
                parent = kept
                return
            }
            val middle = next
            put16(middle + 0x0A, 0)
            put16(middle + 0x0C, 0x20)
            orbit(middle, mass, axis, unit, around, 0)
            val name = if (from.name.size < 12) from.name + ' '.code.toByte() else from.name.copyOf(12) + '.'.code.toByte()
            put(middle + 0x22, name + byteArrayOf((stars + 0x41).toByte(), 0x2C, (stars + 0x42).toByte(), 0))
            next += Body.SIZE
            parent = count
            val share = low(signed(random() or 0x8000) shr 2)
            val other = maxOf((share * (mass ushr 16)).toUInt(), STAR)
            put(middle, massOf(minOf(size.toLong() + other.toLong(), 0xFFFFFFFFL).toInt()))
            for ((i, one) in intArrayOf(mass, other.toInt()).withIndex()) {
                body(next, one, apart, unit, around)
                put16(at + 0x12, if (i == 0) 0 else 0x7FFF)
                if (i == 0) put32(middle + 0x18, i32(at + 0x18))
                next = at + Body.SIZE
            }
            parent = kept
        }

        /** How much of the matter lies within [x] (el2m00:4e29). */
        private fun within(x: Int) = if (x >= 0x4000) 0xFFFF else tables.u16(0x3C39 + (x shr 5 and 0x1FE))

        /** Everything that goes around one body, from the inside out (el2m00:4e3f). */
        private fun around(start: Int, from: Int, unitHere: Int, matter: Int, around: Int) {
            // ORIGINAL BUG: a way that starts at 0 stays there for ever (Edexphi). Here nothing more goes around.
            if (from == 0) return
            var x = from
            val unit = double(unitHere)
            var edge = within(x)
            while (true) {
                var width = (x shr 2).let { it + (it shr 1) }
                val share = (low(random()) shr 3) + start
                width += if (share > 0xFFFF) x else share * x ushr 16
                if (width > 0xFFFF) return
                val room = low(within(low(x + width)) - edge)
                var part = low(random())
                part = part * part ushr 16
                part = (part * part ushr 16) * room ushr 16
                edge = low(edge + part)
                val mass = (part.toLong() * matter.toUInt().toLong() shr 16).toInt()
                if (x + width > 0xFFFF) return
                val axis = x + (width shr 1)
                x += width
                if (mass.toUInt() >= 0x20u && !member(mass, axis, unit, around, room)) return
                if (edge >= 0xFFE0) return
            }
        }

        private fun double(value: Int) = if (value < 0) -1 else value shl 1

        /** One of them, and what goes around it (el2m00:4efa). False when the list is full. */
        private fun member(found: Int, axis: Int, unit: Int, around: Int, apart: Int): Boolean {
            var mass = if (found.toUInt() < SMALL) found ushr 3 else found
            val kept = parent
            if (isStar(mass) && starsLeft != 0) {
                mass = minOf(mass.toUInt(), this.mass.toUInt() shr 1).toInt()
                starsLeft--
                if (starsLeft != 0) {
                    random()
                    val first = count
                    pair(mass, axis, unit, around, (b ushr 8 and 0xFF) shr 3)
                    parent = first + 1
                    inner = 0x3000
                    starsLeft = starsLeft - 1 and 0xFF
                    inside(mass ushr 2, unit)
                    parent = kept
                    return true
                }
            } else if (isStar(mass)) {
                mass = low(random()) * 0x103
            }
            before = count
            if (count >= MOST_BODIES) return false
            val made = body(next, mass, axis, unit, around)
            next = at
            if (made) {
                parent = before + 1
                next += Body.SIZE
                inside(mass, unit)
            }
            parent = kept
            return true
        }

        /** el2m00:4fca. */
        private fun inside(whole: Int, unit: Int) {
            val mass = if (whole.toUInt() < SMALL) whole shl 3 else whole
            val centre = next + (parent - count - 1) * Body.SIZE
            val keptA = a
            val keptB = b
            val keptLast = last
            val keptDepth = depth
            last = if (isStar(mass)) IntArray(3) else last.copyOf()
            depth = if (isStar(mass)) 0 else depth + 1 and 0xFF
            val from = inner
            val start = low(random())
            around(start, from, minOf(unit.toUInt() shr 6, mass.toUInt()).toInt(), mass ushr 7, centre)
            a = keptA
            b = keptB
            last = keptLast
            depth = keptDepth
        }

        // ------------------------------------------------------------ the whole

        /** el2m00:3f8b. */
        fun make() {
            a = from.seed
            b = from.mass
            mass = from.mass
            if (companions == 0) {
                // ORIGINAL BUG: the star itself gets an axis, from memory nobody has set.
                if (!body(0, mass, low(mass), old.axis shl 16, 0)) return
                parent = 1
                next = at + Body.SIZE
                around(low(random()), inner, mass, mass ushr 8, 0)
            } else if (s8(companions) >= 2) {
                random()
                val apart = b ushr 8 and 0xFF
                pair(mass, 0, -1, 0, apart)
                parent = 1
                starsLeft--
                val matter = if (s8(starsLeft) > 2) -1 else mass + 0x81B3200
                around(low(signed(random() or 0x8000) shr 2), apart shl 4, -1, matter, 0)
            } else {
                starsLeft--
                random()
                val apart = low(b) shr 3
                val unit = double(double(double(mass)))
                pair(mass, 0, unit, 0, apart)
                parent = 1
                around(low(random()), apart shl 3, unit, mass ushr 6, 0)
            }
        }

        /** A system from the table (el2m00:40f9), or the one for a number that is not in it. */
        fun copy() {
            companions = 0
            starsLeft = 0
            val entry = (0..<12).map { 0x3ED9 + 6 * it }.first { tables.i32(it) == from.number.bits || tables.i32(it) == 0 }
            var at = if (tables.i32(entry) != 0) tables.u16(entry + 4) else 0x3A51
            while (tables.i32(at) != 0) {
                if (tables.u16(at + 0x0A) == Body.SETTLEMENT) put(next, tables.copy(at, Body.SIZE)) else prepare(at, next)
                at += Body.SIZE
                next += Body.SIZE
            }
            major = tables.u8(at + 4)
            stars = tables.u8(at + 5)
            last[0] = tables.u8(at + 6)
            last[1] = tables.u8(at + 7)
            settled = tables.u8(at + 8)
            orbital = tables.u8(at + 9)
            mass = from.mass
        }

        private fun prepare(at: Int, to: Int) {
            put(to, massOf(tables.i32(at) - 1))
            for ((first, size) in KEPT_FIELDS) put(to + first, tables.copy(at + first, size))
            val axis = numbers.make(tables.i32(at + 0x0E)).let { Num(it.mantissa, it.exponent + 0x19) }
            put(to + 0x0E, axis)
            val above = (u16(to + 8) - 1) * Body.SIZE
            put(to + 0x14, if (above < 0) Num(0) else period(pulled(axis, above, to - above), num(above)))
            put(to + 0x22, tables.untilZero(at + 0x22) + 0)
        }

        /** The state is what the original leaves from DS:202d on; where it writes nothing the old stays. */
        fun finish(byHand: Boolean): StarSystem {
            put32(next, 0)
            val state = ByteArray(34)
            fun set(at: Int, value: Int, size: Int) = repeat(size) { state[at + it] = (value ushr (8 * it)).toByte() }
            set(0, count, 2)
            set(2, major, 1)
            set(3, stars, 1)
            for (i in 0..2) set(4 + i, last[i], 1)
            set(7, depth, 1)
            set(8, maxOf(before, 0), 2)
            set(10, parent, 2)
            set(12, companions, 1)
            set(13, starsLeft, 1)
            set(14, mass, 4)
            set(18, 0x214B0004, 4)
            set(24, from.number.bits, 4)
            set(28, from.population and 0xFF, 2)
            set(30, planet, 2)
            set(32, settled, 1)
            set(33, orbital, 1)
            val untouched = if (byHand) intArrayOf(8, 9, 12, 13, 30, 31) else if (before < 0) intArrayOf(8, 9) else IntArray(0)
            for (i in untouched) state[i] = old.state.getOrElse(i) { 0 }
            return StarSystem(list, state, next / Body.SIZE, if (byHand) null else intArrayOf(a, b))
        }

        private fun isStar(mass: Int) = mass.toUInt() >= STAR
    }

    private companion object {
        /** Room for the longest system, 63 bodies, and its end. */
        const val SPACE = 4480
        const val CLASSES = 23
        const val MOST_BODIES = 60
        const val MOST_SETTLEMENTS = 18
        const val STAR = 0x1036640u
        const val SMALL = 0x3A98u
        /** Templates of Daedalus, Galileo and Abraham Lincoln. */
        val STATIONS = intArrayOf(0x19E3, 0x1DA3, 0x1C63)
        /** What a body made by hand has as it is in the table: first byte and size. */
        val KEPT_FIELDS = listOf(4 to 10, 0x12 to 2, 0x1C to 6, 0x38 to 4, 0x3E to 2)
    }
}
