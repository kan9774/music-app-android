package com.kan9774.musicapp

import com.kan9774.musicapp.api.LikesErrorKind
import com.kan9774.musicapp.api.LikesErrors
import com.kan9774.musicapp.api.LikesException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.net.SocketTimeoutException

class LikesErrorsTest {

    @Test
    fun trackNotFoundIsMappedToClearMessage() {
        val error = LikesErrors.map(404, "track_not_found", "no existe")
        assertEquals(LikesErrorKind.TRACK_NOT_FOUND, error.kind)
        assertTrue(error.message!!.contains("no existe"))
    }

    @Test
    fun unauthorizedAndForbiddenAreMapped() {
        assertEquals(LikesErrorKind.UNAUTHORIZED, LikesErrors.map(401, "unauthorized", null).kind)
        assertEquals(LikesErrorKind.FORBIDDEN, LikesErrors.map(403, "forbidden", null).kind)
        assertEquals(LikesErrorKind.VALIDATION, LikesErrors.map(400, "validation_error", null).kind)
    }

    @Test
    fun serverErrorUsesServerMessageWhenPresent() {
        val error = LikesErrors.map(500, "internal_error", "falló algo")
        assertEquals(LikesErrorKind.SERVER, error.kind)
        assertEquals("falló algo", error.message)
    }

    @Test
    fun networkErrorsAreMapped() {
        assertEquals(LikesErrorKind.TIMEOUT, LikesErrors.network(SocketTimeoutException()).kind)
        assertEquals(LikesErrorKind.UNREACHABLE, LikesErrors.network(IOException()).kind)
    }

    @Test
    fun exceptionMessageComesFromMapping() {
        val exception = LikesException(LikesErrorKind.UNREACHABLE)
        assertEquals(LikesErrorKind.UNREACHABLE, exception.kind)
        assertTrue((exception.message ?: "").contains("PC"))
    }
}
