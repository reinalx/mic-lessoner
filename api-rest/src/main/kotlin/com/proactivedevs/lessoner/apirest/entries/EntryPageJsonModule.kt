package com.proactivedevs.lessoner.apirest.entries

import com.fasterxml.jackson.annotation.JsonInclude
import com.fasterxml.jackson.databind.module.SimpleModule
import com.proactivedevs.lessoner.apigenerator.openapi.api.model.EntryHighlightDTO
import com.proactivedevs.lessoner.apigenerator.openapi.api.model.EntryPageDTO
import org.springframework.stereotype.Component

// The contract leaves highlights out without q; the generated DTO would serialize it as null
@Component
class EntryPageJsonModule : SimpleModule() {
    init {
        setMixInAnnotation(EntryPageDTO::class.java, EntryPageMixIn::class.java)
    }

    private abstract class EntryPageMixIn {
        @get:JsonInclude(JsonInclude.Include.NON_NULL)
        abstract val highlights: List<EntryHighlightDTO>?
    }
}
