package com.assessment.nfc_reader

import android.nfc.tech.IsoDep
import java.io.IOException

class EmvTlvParser {
    
    companion object {

        const val TAG_AID = "84"
        const val TAG_APPLICATION_LABEL = "50"
        const val TAG_AMOUNT = "9F02"
        const val TAG_CURRENCY = "5F2A"
        const val TAG_PAN = "5A" // Primary Account Number
        
        // EMV command APDUs
        private val SELECT_PPSE = byteArrayOf(
            0x00.toByte(), 0xA4.toByte(), 0x04.toByte(), 0x00.toByte(),
            0x0E.toByte(), 0x32.toByte(), 0x50.toByte(), 0x41.toByte(),
            0x59.toByte(), 0x2E.toByte(), 0x53.toByte(), 0x59.toByte(),
            0x53.toByte(), 0x2E.toByte(), 0x44.toByte(), 0x44.toByte(),
            0x46.toByte(), 0x30.toByte(), 0x31.toByte()
        )
        
        private val SELECT_AID_PREFIX = byteArrayOf(
            0x00.toByte(), 0xA4.toByte(), 0x04.toByte(), 0x00.toByte()
        )
        
        private val GET_PROCESSING_OPTIONS = byteArrayOf(
            0x80.toByte(), 0xA8.toByte(), 0x00.toByte(), 0x00.toByte(),
            0x02.toByte(), 0x83.toByte(), 0x00.toByte(), 0x00.toByte()
        )
        
        private val READ_RECORD_PREFIX = byteArrayOf(
            0x00.toByte(), 0xB2.toByte()
        )
    }
    
    data class EmvData(
        val aid: String? = null,
        val applicationLabel: String? = null,
        val amount: String? = null,
        val currency: String? = null,
        val pan: String? = null,
        val tlvBreakdown: Map<String, String> = emptyMap() // For verbose mode
    )
    
    /**
     * Reads EMV data from NFC card
     */
    fun readEmvData(isoDep: IsoDep, verboseMode: Boolean = false): EmvData {
        try {
            if (!isoDep.isConnected) {
                isoDep.connect()
            }
            
            val tlvData = mutableMapOf<String, String>()
            var aid: String? = null
            var applicationLabel: String? = null
            var amount: String? = null
            var currency: String? = null
            var pan: String? = null
            
            // Step 1: Select PPSE
            val ppseResponse = isoDep.transceive(SELECT_PPSE)
            if (ppseResponse.size < 2 || ppseResponse[ppseResponse.size - 2].toInt() != 0x61) {
                return EmvData()
            }
            
            // Step 2: Read FCI
            val fciResponse = isoDep.transceive(
                byteArrayOf(0x00.toByte(), 0xC0.toByte(), 0x00.toByte(), 0x00.toByte(), ppseResponse[ppseResponse.size - 1].toByte())
            )
            
            // Parse FCI to get AID
            val fciTlv = parseTlv(fciResponse)
            if (verboseMode) {
                tlvData.putAll(fciTlv)
            }
            
            // Find AID from FCI
            val aidFromFci = findTagInTlv(fciTlv, TAG_AID)
            if (aidFromFci != null) {
                aid = aidFromFci
            }
            
            // Step 3: Select AID if found
            if (aid != null) {
                val aidBytes = hexStringToByteArray(aid)
                val selectAidCommand = SELECT_AID_PREFIX + byteArrayOf(aidBytes.size.toByte()) + aidBytes + byteArrayOf(0x00.toByte())
                val selectAidResponse = isoDep.transceive(selectAidCommand)
                
                if (selectAidResponse.size >= 2) {
                    val selectAidTlv = parseTlv(selectAidResponse)
                    if (verboseMode) {
                        tlvData.putAll(selectAidTlv)
                    }
                    
                    // Extract Application Label
                    applicationLabel = findTagInTlv(selectAidTlv, TAG_APPLICATION_LABEL)
                    if (applicationLabel != null) {
                        applicationLabel = String(hexStringToByteArray(applicationLabel))
                    }
                    
                    // Extract PAN
                    pan = findTagInTlv(selectAidTlv, TAG_PAN)
                    
                    // Step 4: Get Processing Options
                    val gpoResponse = isoDep.transceive(GET_PROCESSING_OPTIONS)
                    if (gpoResponse.size >= 2) {
                        val gpoTlv = parseTlv(gpoResponse)
                        if (verboseMode) {
                            tlvData.putAll(gpoTlv)
                        }
                        
                        // Extract Amount and Currency from GPO or read records
                        amount = findTagInTlv(gpoTlv, TAG_AMOUNT)
                        currency = findTagInTlv(gpoTlv, TAG_CURRENCY)
                        
                        // Try reading records for additional data
                        for (recordNumber in 1..10) {
                            try {
                                val readRecordCommand = READ_RECORD_PREFIX + byteArrayOf(
                                    recordNumber.toByte(),
                                    0x0C.toByte(),
                                    0x00.toByte()
                                )
                                val recordResponse = isoDep.transceive(readRecordCommand)
                                if (recordResponse.size >= 2 && recordResponse[recordResponse.size - 2].toInt() == 0x90) {
                                    val recordTlv = parseTlv(recordResponse)
                                    if (verboseMode) {
                                        tlvData.putAll(recordTlv)
                                    }
                                    
                                    if (amount == null) {
                                        amount = findTagInTlv(recordTlv, TAG_AMOUNT)
                                    }
                                    if (currency == null) {
                                        currency = findTagInTlv(recordTlv, TAG_CURRENCY)
                                    }
                                }
                            } catch (e: Exception) {
                                // Record may not exist, continue
                                break
                            }
                        }
                    }
                }
            }
            
            return EmvData(
                aid = aid,
                applicationLabel = applicationLabel,
                amount = amount,
                currency = currency,
                pan = pan,
                tlvBreakdown = if (verboseMode) tlvData else emptyMap()
            )
        } catch (e: IOException) {
            e.printStackTrace()
            return EmvData()
        } catch (e: Exception) {
            e.printStackTrace()
            return EmvData()
        }
    }
    
    /**
     * Parses TLV data from byte array
     */
    private fun parseTlv(data: ByteArray): Map<String, String> {
        val tlvMap = mutableMapOf<String, String>()
        var offset = 0
        
        while (offset < data.size - 1) {
            // Skip status bytes at the end
            if (offset >= data.size - 2) {
                break
            }
            
            // Read tag (1 or 2 bytes)
            val tag = readTag(data, offset)
            offset += tag.first
            val tagHex = tag.second
            
            if (offset >= data.size) break
            
            // Read length
            val length = data[offset].toInt() and 0xFF
            offset++
            
            if (offset + length > data.size) break
            
            // Read value
            val value = data.sliceArray(offset until (offset + length))
            val valueHex = byteArrayToHexString(value)
            tlvMap[tagHex] = valueHex
            
            offset += length
        }
        
        return tlvMap
    }
    
    /**
     * Reads tag from byte array
     */
    private fun readTag(data: ByteArray, offset: Int): Pair<Int, String> {
        if (offset >= data.size) return Pair(0, "")
        
        val firstByte = data[offset].toInt() and 0xFF
        
        // Check if it's a 2-byte tag (first byte ends with 0x1F)
        if ((firstByte and 0x1F) == 0x1F && offset + 1 < data.size) {
            val secondByte = data[offset + 1].toInt() and 0xFF
            val tagHex = String.format("%02X%02X", firstByte, secondByte)
            return Pair(2, tagHex)
        } else {
            val tagHex = String.format("%02X", firstByte)
            return Pair(1, tagHex)
        }
    }
    
    /**
     * Finds a specific tag in TLV map
     */
    private fun findTagInTlv(tlvMap: Map<String, String>, tag: String): String? {
        return tlvMap[tag.uppercase()]
    }
    
    /**
     * Converts hex string to byte array
     */
    private fun hexStringToByteArray(hex: String): ByteArray {
        val cleanHex = hex.replace(" ", "").uppercase()
        val bytes = ByteArray(cleanHex.length / 2)
        for (i in bytes.indices) {
            val charIndex = i * 2
            bytes[i] = ((Character.digit(cleanHex[charIndex], 16) shl 4) +
                    Character.digit(cleanHex[charIndex + 1], 16)).toByte()
        }
        return bytes
    }
    
    /**
     * Converts byte array to hex string
     */
    private fun byteArrayToHexString(bytes: ByteArray): String {
        return bytes.joinToString("") { "%02X".format(it) }
    }
}

