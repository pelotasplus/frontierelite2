package dev.pelotasplus.frontier.measure

import dev.pelotasplus.frontier.data.Bytes
import dev.pelotasplus.frontier.data.GameFiles
import dev.pelotasplus.frontier.draw.Framebuffer
import dev.pelotasplus.frontier.draw.Palettes
import dev.pelotasplus.frontier.draw.paint.Canvas
import dev.pelotasplus.frontier.draw.view.Opening
import dev.pelotasplus.frontier.draw.view.Scenery
import dev.pelotasplus.frontier.draw.view.World
import kotlin.time.TimeSource

/** Something to be drawn: a fresh world, which is not timed, and what is done with it. */
private class Picture(val name: String, val world: () -> World, val draw: (World) -> Unit)

private const val PASSES = 15

/** Times every picture of the pack that tools/appcheck.py made: after one round of all, each [PASSES] times. Then, if the pack says so, whole passes. */
fun measure(pack: ByteArray) {
    val data = Bytes(pack)
    val files = HashMap<String, ByteArray>()
    var at = 0
    while (at < pack.size) {
        val name = data.untilZero(at)
        at += name.size + 1
        files[name.decodeToString()] = data.copy(at + 4, data.i32(at))
        at += 4 + data.i32(at)
    }
    val isPlayed = files.remove("flights") != null
    val hasDesks = files.remove("desks") != null
    val hasBattles = files.remove("battles") != null
    val hasCareers = files.remove("careers") != null
    val hasSounds = files.remove("sounds") != null
    val views = readViews(Bytes(files.remove("views")!!))
    val program = GameFiles.open(files)
    val scenery = Scenery(program)
    val opening = Opening(program, scenery)
    val fixed = Palettes(program).fixed
    val canvas = Canvas(scenery.art)
    val on = Framebuffer()
    var kept = 0
    val pictures = views.map { view ->
        Picture("view ${view.name}", view::world) { world ->
            scenery.views.paint(world, scenery.views.build(world), canvas)
            kept += world.colours.palette(fixed).rgb[400] + canvas.pixels[5000]
        }
    } + opening.scenes.map { scene ->
        Picture("scene ${scene.number}", { views[0].world().also { it.clock = scene.start + (scene.end - scene.start) / 2; it.titled = true } }) { world ->
            opening.paint(world, canvas, on)
            kept += world.colours.palette(fixed).rgb[400] + on.pixels[5000]
        }
    }
    for (picture in pictures) picture.draw(picture.world())
    val medians = HashMap<Picture, Long>()
    for (picture in pictures) {
        val took = LongArray(PASSES) {
            val world = picture.world()
            val from = TimeSource.Monotonic.markNow()
            picture.draw(world)
            from.elapsedNow().inWholeMicroseconds
        }
        took.sort()
        medians[picture] = took[PASSES / 2]
        println("${picture.name} median ${took[PASSES / 2]} us slowest ${took.last()} us")
    }
    if (isPlayed) Flights(program, scenery).measure()
    if (hasDesks) Desks(program, scenery).measure()
    if (hasBattles) Battles(program, scenery).measure()
    if (hasCareers) Careers(program, scenery).measure()
    if (hasSounds) {
        fun slowest(kind: String) = pictures.filter { it.name.startsWith(kind) }.maxBy(medians::getValue).let { picture -> { picture.draw(picture.world()) } }
        Sounds(program, scenery, slowest("view"), slowest("scene")).measure()
    }
    if (kept == Int.MIN_VALUE) println("nothing was done")
    println("measured")
}
