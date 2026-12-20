package com.homecore.taskcart

import com.homecore.taskcart.ui.components.capitalizeFirstChar
import org.junit.Assert.assertEquals
import org.junit.Test

class TextCapitalizationTest {

    @Test
    fun capitalizeFirstChar_handlesEmptyAndWhitespace() {
        assertEquals("", capitalizeFirstChar(""))
        assertEquals("   ", capitalizeFirstChar("   "))
    }

    @Test
    fun capitalizeFirstChar_capitalizesSingleAndNormalWords() {
        assertEquals("G", capitalizeFirstChar("g"))
        assertEquals("Galeto", capitalizeFirstChar("galeto"))
        assertEquals("Galeto", capitalizeFirstChar("Galeto"))
    }

    @Test
    fun capitalizeFirstChar_handlesPortugueseAccentsLeadingSpacesAndDigits() {
        assertEquals("Água mineral", capitalizeFirstChar("água mineral"))
        assertEquals("Óleo", capitalizeFirstChar("óleo"))
        assertEquals("  Leite", capitalizeFirstChar("  leite"))
        assertEquals("2 caixas", capitalizeFirstChar("2 caixas"))
    }
}
