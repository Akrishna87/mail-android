package com.akrishna87.mail

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Properties
import javax.mail.Session
import javax.mail.internet.MimeMessage

class MailTextTest {
    @Test
    fun tamilNamesAreEncodedForTheHeader() {
        val parsed = parseAddresses("அரவிந்த் <a@example.com>; b@example.com")
        assertEquals(listOf("a@example.com", "b@example.com"), parsed.map { it.address })
        assertTrue(parsed[0].toString().all { it.code < 128 })
        assertEquals("அரவிந்த்", parsed[0].personal)
    }

    @Test
    fun addressesMatchWholeNotPartly() {
        assertTrue(isAddress("Ram <Ram@gmail.com>", "ram@gmail.com"))
        assertFalse(isAddress("Sriram <sriram@gmail.com>", "ram@gmail.com"))
        assertFalse(isAddress("Someone", ""))
    }

    @Test
    fun lineBreaksInASubjectCannotAddHeaders() {
        assertEquals("Re: Hi Reply-To: evil@example.com", singleLine("Re: Hi\r\nReply-To: evil@example.com"))
    }

    @Test
    fun unknownCharsetStillShowsTheText() {
        val raw = "Content-Type: text/plain; charset=no-such-charset\r\n\r\nHello"
        val message = MimeMessage(Session.getInstance(Properties()), raw.byteInputStream())
        assertEquals("Hello", textOf(message).trim())
    }
}
