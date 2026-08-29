package fr.smarquis.ar_toolbox

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.google.zxing.integration.android.IntentIntegrator

class QrScanActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Launch ZXing scanner immediately
        IntentIntegrator(this)
            .setDesiredBarcodeFormats(IntentIntegrator.QR_CODE)
            .setPrompt("")
            .setBeepEnabled(false)
            .setOrientationLocked(false)
            .initiateScan()
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        val result = IntentIntegrator.parseActivityResult(requestCode, resultCode, data)
        if (result != null) {
            if (resultCode == Activity.RESULT_OK && !result.contents.isNullOrBlank()) {
                val contents = result.contents!!
                // Try to parse as URI
                runCatching { Uri.parse(contents) }
                    .onSuccess { uri ->
                        // Forward to SceneActivity with ACTION_VIEW so existing flow handles it
                        val intent = Intent(this, SceneActivity::class.java).apply {
                            action = Intent.ACTION_VIEW
                            setData(uri)
                        }
                        startActivity(intent)
                    }
                    .onFailure {
                        Toast.makeText(this, contents, Toast.LENGTH_SHORT).show()
                    }
            } else {
                // Cancelled or invalid
                Toast.makeText(this, "Scan cancelled", Toast.LENGTH_SHORT).show()
            }
            finish()
            return
        }
        super.onActivityResult(requestCode, resultCode, data)
    }
}
