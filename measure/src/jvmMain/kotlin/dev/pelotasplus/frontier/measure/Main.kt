package dev.pelotasplus.frontier.measure

import java.io.File

fun main(args: Array<String>) = measure(File(args.single()).readBytes())
