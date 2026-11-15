package com.proactivedevs.lessoner.apirest.errors

class InvalidRequestParameterException(
    val field: String,
) : RuntimeException("The request parameter $field is not valid")
