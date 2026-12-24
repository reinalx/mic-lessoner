package com.proactivedevs.lessoner

import com.proactivedevs.lessoner.users.UsersCommandMode
import org.springframework.boot.autoconfigure.SpringBootApplication
import org.springframework.boot.runApplication
import kotlin.system.exitProcess

@SpringBootApplication
class MainApplication

fun main(args: Array<String>) {
    if (args.firstOrNull() == UsersCommandMode.ARGUMENT) {
        exitProcess(UsersCommandMode.run(args.drop(1)))
    }
    runApplication<MainApplication>(*args)
}
