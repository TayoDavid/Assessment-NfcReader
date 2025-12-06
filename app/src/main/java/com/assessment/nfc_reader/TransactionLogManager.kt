package com.assessment.nfc_reader

import android.content.Context
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Manages transaction log storage and retrieval
 */
class TransactionLogManager(private val context: Context) {
    
    companion object {
        private const val LOG_DIR_NAME = "nfc_transaction_logs"
        private const val DATE_FORMAT = "yyyy-MM-dd_HH-mm-ss"
    }
    
    private val logDir: File by lazy {
        File(context.filesDir, LOG_DIR_NAME).apply {
            if (!exists()) {
                mkdirs()
            }
        }
    }

    fun saveTransactionLog(emvData: EmvTlvParser.EmvData, maskedPan: String, verboseMode: Boolean): File {
        val timestamp = SimpleDateFormat(DATE_FORMAT, Locale.US).format(Date())
        val fileName = "transaction_$timestamp.json"
        val logFile = File(logDir, fileName)
        
        val json = JSONObject().apply {
            put("timestamp", timestamp)
            put("aid", emvData.aid ?: "N/A")
            put("applicationLabel", emvData.applicationLabel ?: "N/A")
            put("amount", emvData.amount ?: "N/A")
            put("currency", emvData.currency ?: "N/A")
            put("maskedPan", maskedPan)
            
            if (verboseMode && emvData.tlvBreakdown.isNotEmpty()) {
                val tlvJson = JSONObject()
                emvData.tlvBreakdown.forEach { (tag, value) ->
                    tlvJson.put(tag, value)
                }
                put("tlvBreakdown", tlvJson)
            }
        }
        
        logFile.writeText(json.toString(2))
        return logFile
    }

    fun getAllLogFiles(): List<File> {
        return logDir.listFiles()?.filter { it.isFile && it.name.endsWith(".json") }
            ?.sortedByDescending { it.lastModified() } ?: emptyList()
    }

    fun getMostRecentLogFile(): File? {
        return getAllLogFiles().firstOrNull()
    }

    fun deleteAllLogs(): Boolean {
        return getAllLogFiles().all { it.delete() }
    }
}

