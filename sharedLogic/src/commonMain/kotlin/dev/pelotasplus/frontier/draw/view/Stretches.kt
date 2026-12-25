package dev.pelotasplus.frontier.draw.view

/** code2:4279 to 475f: what a ray goes through, as a list in the order of its distance. */
internal class Stretches {
    /** From [at] to the next place the ray is in something of this [kind]; [normal] is the side where it comes in. */
    class Place(var at: Int, var next: Place?, var kind: Int, var mark: Int, var normal: IntArray) {
        val isOpen get() = kind and 2 != 0
        val after: Place get() = next!!

        fun set(kind: Int, mark: Int) {
            this.kind = kind
            this.mark = mark
        }
    }

    private val end = Place(FAR, null, STOP, 0x1D, UNSET)
    val start = Place(0, end, START, 0x1F, UNSET)

    private fun add(a: Place, at: Int, like: Place? = null) = Place(at, a.next, like?.kind ?: 0, like?.mark ?: 0, UNSET).also { a.next = it }

    /** The place before [at]. */
    private fun find(at: Int): Place {
        var a = start
        while (at >= a.after.at && a.after !== end) a = a.after
        return a
    }

    /** code2:4279. */
    fun hole(low: Int, high: Int, normal: IntArray, mark: Int) {
        var a = find(low)
        var b = a.after
        if (a.isOpen) {
            if (high <= b.at) {
                if (high != b.at) b = add(a, high, a)
                if (low != a.at) a = add(a, low)
                a.set(HOLE, mark)
                b.normal = normal
                return
            }
            while (b.isOpen) {
                var e = b.after
                if (high > e.at) {
                    b = e
                    a.next = b
                    continue
                }
                if (high != e.at) e = add(b, high, b)
                b.at = low
                b.set(HOLE, mark)
                e.normal = normal
                return
            }
            add(a, low).set(HOLE, mark)
            b = b.after
        }
        while (high > b.at) {
            if (!b.isOpen) {
                b = b.after
                continue
            }
            var c = b.after
            if (high <= c.at) {
                if (high != c.at) c = add(b, high, b)
                b.set(HOLE, mark)
                c.normal = normal
                return
            }
            b.set(HOLE, mark)
            while (c.isOpen) {
                val e = c.after
                if (high >= e.at) {
                    val more = high > e.at
                    c = e
                    b.next = c
                    if (more) continue
                }
                c.at = high
                c.normal = normal
                return
            }
            b = c.after
        }
    }

    /** code2:450f: nothing goes on behind it. */
    fun shut(low: Int, high: Int, normal: IntArray, mark: Int) {
        var a = find(low)
        if (a.isOpen) {
            if (low != a.at) a = add(a, low)
            a.normal = normal
            a.set(SHUT, mark)
            a.next = end
            return
        }
        var b = a.after
        while (high > b.at) {
            if (b.isOpen) {
                b.set(HOLE, mark)
                b.next = end
                return
            }
            b = b.after
        }
    }

    /** code2:45d6: all that is outside of it is gone. */
    fun solid(low: Int, high: Int, normal: IntArray, mark: Int) {
        var c = start
        var b: Place
        while (true) {
            if (c.isOpen) {
                b = c.after
                if (low < b.at) {
                    if (low != c.at) c = add(c, low)
                    c.normal = normal
                    break
                }
                c.set(GONE, 0x1F)
                c = b
            } else {
                c = c.after
                if (low >= c.at) continue
                c = open(c, high)
                if (high <= c.at) return rest(c)
                b = c.after
                break
            }
        }
        while (true) {
            c.set(SOLID, mark)
            var more = false
            while (high > b.at) {
                if (!b.isOpen) {
                    c = open(c.after, high)
                    if (high <= c.at) return rest(c)
                    b = c.after
                    more = true
                    break
                }
                b = b.after
                c.next = b
            }
            if (more) continue
            if (high != b.at) add(c, high).set(GONE, 0x1F)
            return rest(b)
        }
    }

    /** The next place from here that is open, or the first at or behind [high]. */
    private fun open(from: Place, high: Int): Place {
        var c = from
        while (high > c.at && !c.isOpen) c = c.after
        return c
    }

    private fun rest(from: Place) {
        var c = from
        while (true) {
            val next = c.next ?: return
            if (c.isOpen) c.set(GONE, 0x1F)
            c = next
        }
    }

    /** Where the ray stops, and the mark of the place before. */
    fun first(): Pair<Place, Int> {
        if (start.kind and 1 != 0) return start to 0x1E
        var a = start
        while (a.after.kind and 1 == 0) a = a.after
        return a.after to a.mark
    }

    companion object {
        const val SOLID = 7
        const val HOLE = 8
        const val SHUT = 0x0D
        const val START = 2
        const val GONE = 0x10
        const val STOP = 0x15
        private const val FAR = 0xFFFF
        private val UNSET = IntArray(3)
    }
}
