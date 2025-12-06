package com.assessment.nfc_reader

import org.junit.Test
import org.junit.Assert.*

/**
 * Unit test for PAN masking logic
 */
class PanMaskerTest {
    
    @Test
    fun testMaskPan_Standard16Digit() {
        val pan = "4111111111111111"
        val masked = PanMasker.maskPan(pan)
        assertEquals("411111******1111", masked)
    }
    
    @Test
    fun testMaskPan_ShortPan() {
        val pan = "1234"
        val masked = PanMasker.maskPan(pan)
        assertEquals("1234", masked)
    }
    
    @Test
    fun testMaskPan_MediumPan() {
        val pan = "1234567890"
        val masked = PanMasker.maskPan(pan)
        assertEquals("12**90", masked)
    }
    
    @Test
    fun testMaskPan_LongPan() {
        val pan = "4111111111111111111"
        val masked = PanMasker.maskPan(pan)
        assertEquals("411111*******1111", masked)
    }
    
    @Test
    fun testMaskPan_WithSpaces() {
        val pan = "4111 1111 1111 1111"
        val masked = PanMasker.maskPan(pan)
        assertEquals("411111******1111", masked)
    }
    
    @Test
    fun testMaskPan_HexString() {
        val pan = "4A1B2C3D"
        val masked = PanMasker.maskPan(pan)
        // Hex "4A1B2C3D" converts to decimal digits
        assertTrue(masked.contains("**"))
    }
    
    @Test
    fun testMaskPan_NullInput() {
        val masked = PanMasker.maskPan(null)
        assertEquals("N/A", masked)
    }
    
    @Test
    fun testMaskPan_EmptyString() {
        val masked = PanMasker.maskPan("")
        assertEquals("N/A", masked)
    }
    
    @Test
    fun testMaskPan_BlankString() {
        val masked = PanMasker.maskPan("   ")
        assertEquals("N/A", masked)
    }
    
    @Test
    fun testMaskPan_UppercaseHex() {
        val pan = "ABCD1234"
        val masked = PanMasker.maskPan(pan)
        assertTrue(masked.contains("**"))
    }
    
    @Test
    fun testMaskPan_LowercaseHex() {
        val pan = "abcd1234"
        val masked = PanMasker.maskPan(pan)
        assertTrue(masked.contains("**"))
    }
}

