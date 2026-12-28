package org.jetbrains.kotlin.cli.utilities

import gg.sona.sora.client.Tool

fun main(arguments: Array<String>) = Tool.fromInstallation("main").run(arguments)

fun daemonMain(arguments: Array<String>) = Tool.fromInstallation("daemonMain").run(arguments)

fun daemonMainWithXcodeRenderer(arguments: Array<String>) = Tool.fromInstallation("daemonMainWithXcodeRenderer").run(arguments)
