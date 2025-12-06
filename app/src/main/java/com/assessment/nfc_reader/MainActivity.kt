package com.assessment.nfc_reader

import android.app.PendingIntent
import android.content.Intent
import android.content.IntentFilter
import android.nfc.NfcAdapter
import android.nfc.Tag
import android.nfc.tech.IsoDep
import android.os.Bundle
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.SwitchCompat
import androidx.core.content.FileProvider
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat

class MainActivity : AppCompatActivity() {
    
    private var nfcAdapter: NfcAdapter? = null
    private lateinit var statusTextView: TextView
    private lateinit var verboseSwitch: SwitchCompat
    private lateinit var shareLogButton: Button
    private lateinit var emvTlvParser: EmvTlvParser
    private lateinit var transactionLogManager: TransactionLogManager
    private var verboseMode: Boolean = false
    
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_main)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }
        
        initializeViews()
        initializeNfc()
        initializeComponents()
    }
    
    private fun initializeViews() {
        statusTextView = findViewById(R.id.statusTextView)
        verboseSwitch = findViewById(R.id.verboseSwitch)
        shareLogButton = findViewById(R.id.shareLogButton)
        
        verboseSwitch.setOnCheckedChangeListener { _, isChecked ->
            verboseMode = isChecked
        }
        
        shareLogButton.setOnClickListener {
            shareMostRecentLog()
        }
        
        updateStatus("Ready. Please tap an NFC card.")
    }
    
    private fun initializeNfc() {
        nfcAdapter = NfcAdapter.getDefaultAdapter(this)
        if (nfcAdapter == null) {
            updateStatus("NFC is not available on this device.")
            return
        }
        
        if (nfcAdapter != null && !nfcAdapter!!.isEnabled) {
            updateStatus("Please enable NFC in settings.")
        }
    }
    
    private fun initializeComponents() {
        emvTlvParser = EmvTlvParser()
        transactionLogManager = TransactionLogManager(this)
    }
    
    override fun onResume() {
        super.onResume()
        enableNfcForegroundDispatch()
    }
    
    override fun onPause() {
        super.onPause()
        disableNfcForegroundDispatch()
    }
    
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleNfcIntent(intent)
    }
    
    private fun enableNfcForegroundDispatch() {
        if (nfcAdapter != null && nfcAdapter!!.isEnabled) {
            val intent = Intent(this, javaClass).apply {
                addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
            }
            val pendingIntent = PendingIntent.getActivity(
                this, 0, intent,
                PendingIntent.FLAG_MUTABLE
            )
            
            val filters = arrayOf(
                IntentFilter(NfcAdapter.ACTION_TECH_DISCOVERED).apply {
                    try {
                        addDataType("*/*")
                    } catch (e: IntentFilter.MalformedMimeTypeException) {
                        e.printStackTrace()
                    }
                }
            )
            
            val techLists = arrayOf(
                arrayOf(IsoDep::class.java.name)
            )
            
            nfcAdapter!!.enableForegroundDispatch(this, pendingIntent, filters, techLists)
        }
    }
    
    private fun disableNfcForegroundDispatch() {
        nfcAdapter?.disableForegroundDispatch(this)
    }
    
    private fun handleNfcIntent(intent: Intent) {
        if (NfcAdapter.ACTION_TECH_DISCOVERED == intent.action) {
            @Suppress("DEPRECATION")
            val tag = intent.getParcelableExtra(NfcAdapter.EXTRA_TAG) as? Tag
            tag?.let {
                processNfcTag(it)
            }
        }
    }
    
    private fun processNfcTag(tag: Tag) {
        try {
            updateStatus("Reading EMV data...")
            
            val isoDep = IsoDep.get(tag)
            isoDep?.let {
                val emvData = emvTlvParser.readEmvData(it, verboseMode)
                
                if (emvData.aid != null || emvData.pan != null) {
                    val maskedPan = PanMasker.maskPan(emvData.pan)
                    val logFile = transactionLogManager.saveTransactionLog(emvData, maskedPan, verboseMode)
                    
                    val statusMessage = buildString {
                        append("Transaction logged successfully!\n\n")
                        append("AID: ${emvData.aid ?: "N/A"}\n")
                        append("Application Label: ${emvData.applicationLabel ?: "N/A"}\n")
                        append("Amount: ${emvData.amount ?: "N/A"}\n")
                        append("Currency: ${emvData.currency ?: "N/A"}\n")
                        append("Masked PAN: $maskedPan\n")
                        if (verboseMode && emvData.tlvBreakdown.isNotEmpty()) {
                            append("\nTLV Tags Found: ${emvData.tlvBreakdown.size}")
                        }
                    }
                    
                    updateStatus(statusMessage)
                    Toast.makeText(this, "Transaction logged to: ${logFile.name}", Toast.LENGTH_SHORT).show()
                } else {
                    updateStatus("No EMV data found. Please try another card.")
                }
            } ?: run {
                updateStatus("Error: Could not initialize ISO-DEP connection.")
            }
        } catch (e: Exception) {
            e.printStackTrace()
            updateStatus("Error reading NFC card: ${e.message}")
        }
    }
    
    private fun updateStatus(message: String) {
        statusTextView.text = message
    }
    
    private fun shareMostRecentLog() {
        val logFile = transactionLogManager.getMostRecentLogFile()
        if (logFile != null && logFile.exists()) {
            try {
                val uri = FileProvider.getUriForFile(
                    this,
                    "${packageName}.fileprovider",
                    logFile
                )
                
                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "application/json"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    putExtra(Intent.EXTRA_SUBJECT, "NFC Transaction Log")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                
                startActivity(Intent.createChooser(shareIntent, "Share Transaction Log"))
            } catch (e: Exception) {
                e.printStackTrace()
                Toast.makeText(this, "Error sharing log: ${e.message}", Toast.LENGTH_SHORT).show()
            }
        } else {
            Toast.makeText(this, "No transaction logs found.", Toast.LENGTH_SHORT).show()
        }
    }
}
