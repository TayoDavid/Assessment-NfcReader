package com.assessment.nfc_reader

object PanMasker {

    fun maskPan(pan: String?): String {
        if (pan.isNullOrBlank()) {
            return "N/A"
        }

        val cleanPan = pan.replace(" ", "").uppercase()

        val numericPan = if (cleanPan.all { it.isDigit() }) {
            cleanPan
        } else if (cleanPan.all { it.isDigit() || it in 'A'..'F' }) {
            if (cleanPan.all { it.isDigit() }) {
                cleanPan
            } else {
                try {
                    cleanPan.chunked(2).joinToString("") { hexPair ->
                        val byteValue = hexPair.toInt(16)
                        val highNibble = (byteValue shr 4) and 0x0F
                        val lowNibble = byteValue and 0x0F
                        if (highNibble <= 9 && lowNibble <= 9) {
                            "$highNibble$lowNibble"
                        } else {
                            String.format("%02X", byteValue)
                        }
                    }
                } catch (_: Exception) {
                    cleanPan
                }
            }
        } else {
            cleanPan
        }

        return when {
            numericPan.length <= 4 -> numericPan
            numericPan.length <= 10 -> {
                val firstPart = numericPan.take(2)
                val lastPart = numericPan.takeLast(2)
                "$firstPart**$lastPart"
            }

            else -> {
                val firstPart = numericPan.take(6)
                val lastPart = numericPan.takeLast(4)
                val maskedLength = numericPan.length - 10
                val masked = "*".repeat(maskedLength)
                "$firstPart$masked$lastPart"
            }
        }
    }
}

