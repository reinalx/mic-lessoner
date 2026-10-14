package com.proactivedevs.lessoner.apirest.errors

import com.fasterxml.jackson.databind.JsonMappingException
import com.fasterxml.jackson.databind.exc.MismatchedInputException
import com.fasterxml.jackson.module.kotlin.MissingKotlinParameterException
import com.proactivedevs.lessoner.domain.exceptions.FunctionalException
import jakarta.validation.ConstraintViolationException
import org.slf4j.LoggerFactory
import org.springframework.beans.TypeMismatchException
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpStatus
import org.springframework.http.HttpStatusCode
import org.springframework.http.ProblemDetail
import org.springframework.http.ResponseEntity
import org.springframework.http.converter.HttpMessageNotReadableException
import org.springframework.web.bind.MethodArgumentNotValidException
import org.springframework.web.bind.MissingRequestHeaderException
import org.springframework.web.bind.MissingServletRequestParameterException
import org.springframework.web.bind.ServletRequestBindingException
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.RequestHeader
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestControllerAdvice
import org.springframework.web.context.request.WebRequest
import org.springframework.web.method.annotation.HandlerMethodValidationException
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler

@RestControllerAdvice
class GlobalExceptionHandler : ResponseEntityExceptionHandler() {
    @ExceptionHandler(FunctionalException::class)
    fun handleFunctionalException(ex: FunctionalException): ProblemDetail =
        problem(HttpStatusCode.valueOf(ex.status), ex.message.orEmpty(), ex.code).apply {
            ex.details?.let { setProperty(DETAILS, it) }
        }

    @ExceptionHandler(ConstraintViolationException::class)
    fun handleConstraintViolation(ex: ConstraintViolationException): ProblemDetail =
        problem(HttpStatus.BAD_REQUEST, INVALID_REQUEST, VALIDATION_ERROR).apply {
            setProperty(
                ERRORS,
                ex.constraintViolations.map { FieldError(it.propertyPath.last().name, it.message) },
            )
        }

    @ExceptionHandler(InvalidRequestParameterException::class)
    fun handleInvalidRequestParameter(ex: InvalidRequestParameterException): ProblemDetail =
        problem(HttpStatus.BAD_REQUEST, INVALID_REQUEST, VALIDATION_ERROR).apply {
            setProperty(ERRORS, listOf(FieldError(ex.field, INVALID_VALUE)))
        }

    @ExceptionHandler(Exception::class)
    fun handleUnexpectedException(ex: Exception): ProblemDetail {
        log.error(ex.message, ex)
        return problem(HttpStatus.INTERNAL_SERVER_ERROR, UNEXPECTED_ERROR, INTERNAL_SERVER_ERROR)
    }

    override fun handleMethodArgumentNotValid(
        ex: MethodArgumentNotValidException,
        headers: HttpHeaders,
        status: HttpStatusCode,
        request: WebRequest,
    ): ResponseEntity<Any>? {
        val body =
            problem(status, INVALID_REQUEST, VALIDATION_ERROR).apply {
                setProperty(
                    ERRORS,
                    ex.bindingResult.fieldErrors.map { FieldError(it.field, it.defaultMessage ?: INVALID_VALUE) },
                )
            }
        return handleExceptionInternal(ex, body, headers, status, request)
    }

    override fun handleHttpMessageNotReadable(
        ex: HttpMessageNotReadableException,
        headers: HttpHeaders,
        status: HttpStatusCode,
        request: WebRequest,
    ): ResponseEntity<Any>? {
        val mismatch =
            ex.cause as? MismatchedInputException
                ?: return super.handleHttpMessageNotReadable(ex, headers, status, request)
        val error =
            invalidBodyField(mismatch)
                ?: return super.handleHttpMessageNotReadable(ex, headers, status, request)
        val body =
            problem(status, INVALID_REQUEST, VALIDATION_ERROR).apply {
                setProperty(ERRORS, listOf(error))
            }
        return handleExceptionInternal(ex, body, headers, status, request)
    }

    private fun invalidBodyField(mismatch: MismatchedInputException): FieldError? =
        when (mismatch) {
            is MissingKotlinParameterException ->
                FieldError(fieldPath(mismatch.path).ifEmpty { mismatch.parameter.name.orEmpty() }, IS_REQUIRED)
            else -> invalidValue(mismatch)
        }

    private fun invalidValue(mismatch: MismatchedInputException): FieldError? =
        mismatch.path.takeIf { it.isNotEmpty() }?.let { FieldError(fieldPath(it), INVALID_VALUE) }

    private fun fieldPath(path: List<JsonMappingException.Reference>): String =
        path.joinToString(".") { it.fieldName ?: it.index.toString() }

    override fun handleHandlerMethodValidationException(
        ex: HandlerMethodValidationException,
        headers: HttpHeaders,
        status: HttpStatusCode,
        request: WebRequest,
    ): ResponseEntity<Any>? {
        val body =
            problem(status, INVALID_REQUEST, VALIDATION_ERROR).apply {
                setProperty(
                    ERRORS,
                    ex.parameterValidationResults.flatMap { result ->
                        val field = result.methodParameter.parameterName.orEmpty()
                        result.resolvableErrors.map { FieldError(field, it.defaultMessage ?: INVALID_VALUE) }
                    },
                )
            }
        return handleExceptionInternal(ex, body, headers, status, request)
    }

    override fun handleServletRequestBindingException(
        ex: ServletRequestBindingException,
        headers: HttpHeaders,
        status: HttpStatusCode,
        request: WebRequest,
    ): ResponseEntity<Any>? {
        val header =
            (ex as? MissingRequestHeaderException)?.headerName
                ?: return super.handleServletRequestBindingException(ex, headers, status, request)
        return invalidHeader(ex, header, IS_REQUIRED, headers, status, request)
    }

    override fun handleMissingServletRequestParameter(
        ex: MissingServletRequestParameterException,
        headers: HttpHeaders,
        status: HttpStatusCode,
        request: WebRequest,
    ): ResponseEntity<Any>? = invalidHeader(ex, ex.parameterName, IS_REQUIRED, headers, status, request)

    override fun handleTypeMismatch(
        ex: TypeMismatchException,
        headers: HttpHeaders,
        status: HttpStatusCode,
        request: WebRequest,
    ): ResponseEntity<Any>? {
        val field =
            (ex as? MethodArgumentTypeMismatchException)?.let(::requestParameterName)
                ?: return super.handleTypeMismatch(ex, headers, status, request)
        return invalidHeader(ex, field, INVALID_VALUE, headers, status, request)
    }

    private fun requestParameterName(ex: MethodArgumentTypeMismatchException): String? =
        ex.parameter.getParameterAnnotation(RequestHeader::class.java)?.name
            ?: ex.parameter.getParameterAnnotation(PathVariable::class.java)?.name
            ?: ex.parameter.getParameterAnnotation(RequestParam::class.java)?.let { ex.name }

    private fun invalidHeader(
        ex: Exception,
        header: String,
        message: String,
        headers: HttpHeaders,
        status: HttpStatusCode,
        request: WebRequest,
    ): ResponseEntity<Any>? {
        val body =
            problem(status, INVALID_REQUEST, VALIDATION_ERROR).apply {
                setProperty(ERRORS, listOf(FieldError(header, message)))
            }
        return handleExceptionInternal(ex, body, headers, status, request)
    }

    private fun problem(
        status: HttpStatusCode,
        detail: String,
        code: String,
    ): ProblemDetail =
        ProblemDetail.forStatusAndDetail(status, detail).apply {
            setProperty(CODE, code)
        }

    data class FieldError(
        val field: String,
        val message: String,
    )

    companion object {
        const val VALIDATION_ERROR = "VALIDATION_ERROR"
        const val INTERNAL_SERVER_ERROR = "INTERNAL_SERVER_ERROR"

        private const val CODE = "code"
        private const val DETAILS = "details"
        private const val ERRORS = "errors"
        private const val INVALID_REQUEST = "The request is not valid"
        private const val INVALID_VALUE = "is not valid"
        private const val IS_REQUIRED = "is required"
        private const val UNEXPECTED_ERROR = "An unexpected error occurred"

        private val log = LoggerFactory.getLogger(GlobalExceptionHandler::class.java)
    }
}
