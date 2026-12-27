package dev.pelotasplus.frontier.draw.paint

/** What a thing to draw was made from; whoever makes it says what that is. */
interface Origin

/** One thing to draw. Places are pixels, colours are entries of `Colours`, which get their numbers only when the list is complete. */
sealed class Item {
    /** Where it comes from in the model, before anything was rounded to pixels. */
    var source: Origin? = null
        internal set
    /** The same before it was rounded, when the list wants that; never for a [Label], a [Group] or a [Branch]. */
    var form: Form? = null
        internal set

    class Line(val x1: Int, val y1: Int, val x2: Int, val y2: Int, val entry: Int) : Item()
    class Triangle(val corners: IntArray, val entry: Int) : Item()
    /** The corners two and two, as [Canvas.quad] wants them. */
    class Quad(val corners: IntArray, val entry: Int) : Item()
    /** Three corners, or four that go around. */
    class Textured(val corners: IntArray, val picture: Int, val entries: IntArray) : Item()
    class Curve(val points: IntArray, val entry: Int) : Item()
    class Outlined(val path: Path) : Item()
    /** The borders on a ball; its own outline has the colour 0. */
    class Banded(val path: Path) : Item() {
        var entries = IntArray(0)
            internal set
    }
    class Disc(val x: Int, val y: Int, val size: Int, val entry: Int) : Item()
    class Discs(val places: IntArray, val size: Int, val entry: Int) : Item()
    /** A disc with a darker rim. */
    class Dot(val x: Int, val y: Int, val size: Int, val entry: Int, val rim: Int) : Item()
    /** A small star that shines. */
    class Beacon(val x: Int, val y: Int, val size: Int, val entry: Int, val rim: Int) : Item()
    class Label(val text: ByteArray, val x: Int, val y: Int) : Item()
    class Group(val items: List<Item>) : Item()
    class Branch(val tree: Tree) : Item()
}

/** The parts of an outline: lines, curves and fills, in numbers. [bytes] is what they take in the original's list. */
class Path {
    var parts = IntArray(24)
        private set
    var size = 0
        private set
    internal var bytes = 2
    private var x = 0
    private var y = 0

    private fun room(more: Int) {
        if (size + more > parts.size) parts = parts.copyOf(maxOf(2 * parts.size, size + more))
    }

    internal fun line(x1: Int, y1: Int, x2: Int, y2: Int, colour: Int = 0) {
        room(6)
        parts[size] = LINE
        parts[size + 1] = colour
        parts[size + 2] = x1
        parts[size + 3] = y1
        parts[size + 4] = x2
        parts[size + 5] = y2
        size += 6
        at(x2, y2)
        bytes += 10
    }

    internal fun to(x: Int, y: Int) {
        line(this.x, this.y, x, y)
        bytes -= 4
    }

    /** From here the next [to] goes on. */
    internal fun move(x: Int, y: Int) {
        at(x, y)
        bytes += 6
    }

    internal fun at(x: Int, y: Int) {
        this.x = x
        this.y = y
    }

    internal fun curve(points: IntArray, colour: Int = 0) {
        room(10)
        parts[size] = CURVE
        parts[size + 1] = colour
        points.copyInto(parts, size + 2, 0, 8)
        size += 10
        at(points[6], points[7])
        bytes += 18
    }

    internal fun fill(entry: Int) {
        room(2)
        parts[size] = FILL
        parts[size + 1] = entry
        size += 2
        bytes += 4
    }

    /** The left edge of the view changes its colour from [row] up. */
    internal fun left(row: Int, colour: Int) {
        room(3)
        parts[size] = LEFT
        parts[size + 1] = colour
        parts[size + 2] = row
        size += 3
    }

    companion object {
        const val LINE = 0
        const val CURVE = 1
        const val FILL = 2
        const val LEFT = 3
    }
}

/** Things in the order of their distance, main:29b3 and 2a35. A key is a number without sign, the larger the farther. */
class Tree {
    private class Node(val key: Int) {
        var near: Node? = null
        var far: Node? = null
        var item: Item? = null
    }

    private val root = Node(0)

    internal fun insert(key: Int, item: Item?) {
        var at = root
        while (true) {
            val far = key.toUInt() > at.key.toUInt()
            val next = if (far) at.far else at.near
            if (next == null) {
                val node = Node(key)
                node.item = item
                if (far) at.far = node else at.near = node
                return
            }
            at = next
        }
    }

    /** Farther first; what is as near as nothing is never reached. */
    fun eachFarToNear(paint: (Item) -> Unit) {
        val waiting = ArrayList<Node>()
        var at = root.far
        while (true) {
            while (at != null) {
                waiting += at
                at = at.far
            }
            val node = waiting.removeLastOrNull() ?: return
            node.item?.let(paint)
            at = node.near
        }
    }

    internal fun clear() {
        root.near = null
        root.far = null
    }
}

/**
 * All that one pass wants to draw. [top] counts the bytes the original's list would have and [stack] is where its stack
 * stands: when they come near each other a program ends early, there and here.
 */
class DrawList(var top: Int = 0, var stack: Int = 0x10000) {
    val root = Tree()
    private var trees = listOf(root, root, root, root)
    private var group: ArrayList<Item>? = null

    /** The colour of the air around the eye, for the entry behind everything. */
    var air: Int? = null
    var stopped = false
    /** A model makes a sound: which effect, and how loud. */
    var heard: (effect: Int, loudness: Int) -> Unit = { _, _ -> }
    /** Whether a model held another one since this was last cleared. */
    var inner = false
    /** Whether things are to tell what they were made from, for a sharper picture. */
    var hasForms = false

    fun reset(top: Int = 0, stack: Int = 0x10000) {
        root.clear()
        trees = listOf(root, root, root, root)
        group = null
        air = null
        stopped = false
        inner = false
        this.top = top
        this.stack = stack
    }

    /** By its distance, or in its place in the group. */
    fun put(key: Int, size: Int, item: Item?) {
        val items = group
        if (items == null) {
            trees[0].insert(key, item)
            top += NODE
        } else if (item != null) items += item
        top += size
    }

    /** What follows is drawn in this order, as one thing. */
    fun open(key: Int) {
        val items = ArrayList<Item>()
        trees[0].insert(key, Item.Group(items))
        group = items
        top += NODE + 2
    }

    fun close() {
        if (group == null) return
        group = null
        top += 2
    }

    /** No room is left. What still comes for the open group is lost. */
    fun stop() {
        stopped = true
        if (group == null) return
        group = ArrayList()
        top += 2
    }

    /** What follows has an order of its own, and as a whole the distance [key]. */
    fun branch(key: Int) {
        val tree = Tree()
        trees[0].insert(key, Item.Branch(tree))
        trees = listOf(tree) + trees.take(3)
        top += NODE + 12
    }

    fun unbranch() {
        trees = trees.drop(1) + root
    }

    private companion object {
        const val NODE = 8
    }
}
