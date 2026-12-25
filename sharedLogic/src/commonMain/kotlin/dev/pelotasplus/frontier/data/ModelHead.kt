package dev.pelotasplus.frontier.data

/** The head of a model: its size as mantissas under one [exponent], bits of its kind, and the numbers a ship flies by. */
class ModelHead(val exponent: Int, val radius: Int, val secondRadius: Int, val flags: Int, val controls: IntArray?)

/** The head of the game's model [model], which counts in twos (seg_42aa:0004). Models with a short head have no size and are not asked for. */
fun Program.modelHead(model: Int): ModelHead {
    val image = this["seg_42aa"]
    val at = 4 + image.u16(4 + model)
    val text = image.u16(at + 0x1A)
    val controls = image.u16(at + 0x1C)
    return ModelHead(
        exponent = (image.u16(at + 0x0A) + image.u16(at + 0x0C)).toShort().toInt(),
        radius = image.s16(at + 0x16),
        secondRadius = image.s16(at + 0x18),
        flags = (if (text != 0 && image.u8(at + text) != 0) 0x80 else 0) or (image.u8(at + 0x13) shr 4),
        controls = if (controls == 0) null else IntArray(11) { image.u16(at + controls + 2 * it) },
    )
}
