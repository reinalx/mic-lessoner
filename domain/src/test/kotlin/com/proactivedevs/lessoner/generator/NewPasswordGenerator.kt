package com.proactivedevs.lessoner.generator

import com.proactivedevs.lessoner.domain.user.NewPassword
import org.instancio.Random

class NewPasswordGenerator : DomainGenerator<NewPassword> {
    override fun targetClass(): Class<NewPassword> = NewPassword::class.java

    override fun generate(random: Random): NewPassword =
        NewPassword.of(random.alphanumeric(random.intRange(NewPassword.MIN_LENGTH, NewPassword.MAX_BYTES)))
}
