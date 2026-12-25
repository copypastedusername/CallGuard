package com.spamcallsblocker

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CallNotificationTest {
    @Test
    fun readsLabelFromUnknownCaller() {
        val note = CallNotification.read("Kaspi Bank", listOf("tel:%2B77011234567"))
        assertEquals("+77011234567", note.number)
        assertEquals("Kaspi Bank", note.label)
        assertFalse(note.isContact)
    }

    @Test
    fun ignoresSavedContacts() {
        val note = CallNotification.read("Мама", listOf("content://com.android.contacts/contacts/lookup/1", "tel:+77011234567"))
        assertTrue(note.isContact)
        assertNull(note.label)
    }

    @Test
    fun findsDeclineButtonInRussianKazakhAndEnglish() {
        assertEquals(1, CallNotification.declineIndex(listOf("Ответить", "Отклонить"), emptyList()))
        assertEquals(0, CallNotification.declineIndex(listOf("Қабылдамау", "Жауап беру"), emptyList()))
        assertEquals(1, CallNotification.declineIndex(listOf("Answer", "Decline"), emptyList()))
        assertEquals(-1, CallNotification.declineIndex(listOf("Ответить", "Сообщение"), emptyList()))
    }
}
