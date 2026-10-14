package com.proactivedevs.lessoner.generator

import com.proactivedevs.lessoner.domain.classsession.ClassSessionTitle
import org.instancio.Random

class ClassSessionTitleGenerator : DomainGenerator<ClassSessionTitle> {
    override fun targetClass(): Class<ClassSessionTitle> = ClassSessionTitle::class.java

    override fun generate(random: Random): ClassSessionTitle =
        ClassSessionTitle.of(random.alphanumeric(random.intRange(1, 50)))
}
