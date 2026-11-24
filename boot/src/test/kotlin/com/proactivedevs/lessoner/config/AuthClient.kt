package com.proactivedevs.lessoner.config

import jakarta.servlet.http.Cookie
import org.springframework.http.HttpMethod
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.MvcResult
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.request

class AuthClient(
    private val mockMvc: MockMvc,
) {
    fun newCsrfCookie(): Cookie = checkNotNull(me(session = null).cookie(CSRF_COOKIE))

    fun logIn(
        username: String = TestAuth.USERNAME,
        password: String = TestAuth.PASSWORD,
        csrf: Cookie? = newCsrfCookie(),
        session: Cookie? = null,
        body: String = """{"username": "$username", "password": "$password"}""",
    ): MvcResult = postWithCsrf("/api/auth/login", csrf, session, body)

    fun logOut(
        session: Cookie?,
        csrf: Cookie? = newCsrfCookie(),
    ): MvcResult = postWithCsrf("/api/auth/logout", csrf, session, null)

    fun me(session: Cookie?): MvcResult =
        this.mockMvc
            .get("/api/auth/me") { session?.let { cookie(it) } }
            .andReturn()

    fun get(
        path: String,
        session: Cookie?,
    ): MvcResult =
        this.mockMvc
            .get(path) { session?.let { cookie(it) } }
            .andReturn()

    fun post(
        path: String,
        session: Cookie?,
        body: String,
        headers: Map<String, String> = emptyMap(),
        csrf: Cookie? = newCsrfCookie(),
    ): MvcResult = postWithCsrf(path, csrf, session, body, headers)

    fun patch(
        path: String,
        session: Cookie?,
        body: String,
        csrf: Cookie? = newCsrfCookie(),
    ): MvcResult = sendWithCsrf(HttpMethod.PATCH, path, csrf, session, body)

    fun delete(
        path: String,
        session: Cookie?,
        csrf: Cookie? = newCsrfCookie(),
    ): MvcResult = sendWithCsrf(HttpMethod.DELETE, path, csrf, session, null)

    fun newSession(): Cookie {
        val result = logIn()
        check(result.response.status == 204) { "Login failed with ${result.response.status}" }
        return checkNotNull(result.cookie(SESSION_COOKIE))
    }

    private fun postWithCsrf(
        path: String,
        csrf: Cookie?,
        session: Cookie?,
        body: String?,
        headers: Map<String, String> = emptyMap(),
    ): MvcResult = sendWithCsrf(HttpMethod.POST, path, csrf, session, body, headers)

    private fun sendWithCsrf(
        method: HttpMethod,
        path: String,
        csrf: Cookie?,
        session: Cookie?,
        body: String?,
        headers: Map<String, String> = emptyMap(),
    ): MvcResult =
        this.mockMvc
            .request(method, path) {
                contentType = MediaType.APPLICATION_JSON
                body?.let { content = it }
                csrf?.let {
                    cookie(it)
                    header(CSRF_HEADER, it.value)
                }
                session?.let { cookie(it) }
                headers.forEach { (name, value) -> header(name, value) }
            }.andReturn()

    companion object {
        const val SESSION_COOKIE = "SESSION"
        const val CSRF_COOKIE = "XSRF-TOKEN"
        const val CSRF_HEADER = "X-XSRF-TOKEN"
    }
}

fun MvcResult.cookie(name: String): Cookie? = this.response.cookies.lastOrNull { it.name == name }
