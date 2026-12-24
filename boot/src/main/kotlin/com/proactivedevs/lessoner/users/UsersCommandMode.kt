package com.proactivedevs.lessoner.users

import com.proactivedevs.lessoner.MainApplication
import org.springframework.boot.Banner
import org.springframework.boot.WebApplicationType
import org.springframework.boot.builder.SpringApplicationBuilder
import java.io.FileDescriptor
import java.io.FileOutputStream
import java.io.PrintStream

object UsersCommandMode {
    const val ARGUMENT = "users"

    fun run(args: List<String>): Int {
        val out = utf8(FileDescriptor.out)
        val err = utf8(FileDescriptor.err)
        val command = UsersCommand.parse(args)
        if (command == null) {
            err.println(UsersCommand.USAGE)
            return UsersCommandLine.WRONG_USAGE
        }
        return try {
            // Lazy, so the beans that need a web server are never created.
            SpringApplicationBuilder(MainApplication::class.java)
                .web(WebApplicationType.NONE)
                .lazyInitialization(true)
                .bannerMode(Banner.Mode.OFF)
                .logStartupInfo(false)
                .run("--logging.config=classpath:logback-users.xml")
                .use { context ->
                    val commandLine = context.getBean(UsersCommandLine::class.java)
                    commandLine.run(command, PasswordPrompt.system(), out, err)
                }
        } catch (failure: Exception) {
            err.println(UsersMessages.of(failure))
            UsersCommandLine.FAILURE
        }
    }

    private fun utf8(descriptor: FileDescriptor) = PrintStream(FileOutputStream(descriptor), true, Charsets.UTF_8)
}
