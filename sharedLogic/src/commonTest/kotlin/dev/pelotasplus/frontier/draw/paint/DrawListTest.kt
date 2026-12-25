package dev.pelotasplus.frontier.draw.paint

import kotlin.test.Test
import kotlin.test.assertEquals

class DrawListTest {
    private fun thing(n: Int) = Item.Disc(n, 0, 1, 0)

    /** The marks of all discs in the order they are painted. */
    private fun painted(tree: Tree): List<Int> {
        val out = ArrayList<Int>()
        fun look(item: Item) {
            when (item) {
                is Item.Disc -> out += item.x
                is Item.Group -> item.items.forEach(::look)
                is Item.Branch -> item.tree.eachFarToNear(::look)
                else -> error("$item")
            }
        }
        tree.eachFarToNear(::look)
        return out
    }

    @Test fun aTreeIsWalkedFarToNear() {
        val list = DrawList()
        for ((i, key) in listOf(5, 9, 5, 1, -1, 7, 5, Int.MIN_VALUE).withIndex()) list.put(key, 4, thing(i))
        // A key is a number without sign; of equal ones the later is painted later.
        assertEquals(listOf(4, 7, 1, 5, 0, 2, 6, 3), painted(list.root))
        assertEquals(8 * (8 + 4), list.top)
    }

    @Test fun whatIsAsNearAsNothingIsNeverPainted() {
        val list = DrawList()
        list.put(0, 4, thing(0))
        list.put(3, 4, thing(1))
        assertEquals(listOf(1), painted(list.root))
    }

    @Test fun aGroupStaysTogether() {
        val list = DrawList()
        list.put(5, 4, thing(0))
        list.open(6)
        list.put(1, 4, thing(1))
        list.put(9, 4, thing(2))
        list.put(5, 4, thing(3))
        list.close()
        list.put(7, 4, thing(4))
        assertEquals(listOf(4, 1, 2, 3, 0), painted(list.root))
    }

    @Test fun aBranchInABranch() {
        val list = DrawList()
        list.branch(5)
        list.put(1, 4, thing(1))
        list.branch(3)
        list.put(9, 4, thing(2))
        list.put(8, 4, thing(3))
        list.unbranch()
        list.put(2, 4, thing(4))
        list.unbranch()
        list.put(4, 4, thing(5))
        list.put(6, 4, thing(6))
        assertEquals(listOf(6, 2, 3, 4, 1, 5), painted(list.root))
    }

    @Test fun nothingIsLeftAfterAReset() {
        val list = DrawList(top = 382)
        list.branch(5)
        list.open(4)
        list.put(4, 4, thing(1))
        list.air = 9
        list.stopped = true
        list.reset(100)
        assertEquals(emptyList(), painted(list.root))
        list.put(3, 4, thing(2))
        assertEquals(listOf(2), painted(list.root))
        assertEquals(listOf<Any?>(112, null, false), listOf(list.top, list.air, list.stopped))
    }
}
