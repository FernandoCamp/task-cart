package com.homecore.taskcart

import com.homecore.taskcart.ui.components.adjustQuantityString
import com.homecore.taskcart.ui.components.canDecrementQuantity
import com.homecore.taskcart.ui.components.canIncrementQuantity
import com.homecore.taskcart.ui.components.isTimerMinutesInputValid
import com.homecore.taskcart.ui.components.parseTimerMinutesInput
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FormControlsTest {

    @Test
    fun adjustQuantityString_handlesBlankIntegersUnitsAndFreeText() {
        assertEquals("1", adjustQuantityString("", 1))
        assertEquals("", adjustQuantityString("", -1))
        assertEquals("2", adjustQuantityString("1", 1))
        assertEquals("1", adjustQuantityString("2", -1))
        assertEquals("1", adjustQuantityString("1", -1))
        assertEquals("3 un", adjustQuantityString("2 un", 1))
        assertEquals("1 caixas", adjustQuantityString("2 caixas", -1))
        assertEquals("501 g", adjustQuantityString("500 g", 1))
        assertEquals("Meia dúzia", adjustQuantityString("Meia dúzia", 1))
    }

    @Test
    fun canIncrementAndDecrementQuantity_validatesBounds() {
        assertFalse(canDecrementQuantity(""))
        assertFalse(canDecrementQuantity("1"))
        assertFalse(canDecrementQuantity("1 un"))
        assertTrue(canDecrementQuantity("2"))
        assertTrue(canDecrementQuantity("2 caixas"))
        assertFalse(canDecrementQuantity("Meia dúzia"))

        assertTrue(canIncrementQuantity(""))
        assertTrue(canIncrementQuantity("1"))
        assertTrue(canIncrementQuantity("500 g"))
        assertFalse(canIncrementQuantity("9999"))
        assertFalse(canIncrementQuantity("Meia dúzia"))
    }

    @Test
    fun timerMinutesInput_parsesAndValidatesRange() {
        assertNull(parseTimerMinutesInput(""))
        assertNull(parseTimerMinutesInput("   "))
        assertEquals(1, parseTimerMinutesInput("1"))
        assertEquals(30, parseTimerMinutesInput("30"))
        assertEquals(10_080, parseTimerMinutesInput("10080"))
        assertNull(parseTimerMinutesInput("0"))
        assertNull(parseTimerMinutesInput("10081"))
        assertNull(parseTimerMinutesInput("abc"))

        assertTrue(isTimerMinutesInputValid(""))
        assertTrue(isTimerMinutesInputValid("15"))
        assertTrue(isTimerMinutesInputValid("10080"))
        assertFalse(isTimerMinutesInputValid("0"))
        assertFalse(isTimerMinutesInputValid("10081"))
        assertFalse(isTimerMinutesInputValid("abc"))
    }
}
