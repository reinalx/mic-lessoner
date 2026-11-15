package com.proactivedevs.lessoner.generator

import com.proactivedevs.lessoner.domain.classsession.ClassSessionNote
import org.instancio.Random

class ClassSessionNoteGenerator : DomainGenerator<ClassSessionNote> {
    override fun targetClass(): Class<ClassSessionNote> = ClassSessionNote::class.java

    override fun generate(random: Random): ClassSessionNote =
        ClassSessionNote.of(random.alphanumeric(random.intRange(1, 50)))
}
