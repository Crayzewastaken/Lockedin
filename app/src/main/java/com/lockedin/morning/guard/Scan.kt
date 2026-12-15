package com.lockedin.morning.guard

import android.app.Activity
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import com.lockedin.morning.core.Time

/** Scans one barcode with the scanner of Google Play services. The app never gets the camera or the picture. */
object Scan {
    /** [onResult] gets the code, or null and a message. A cancel gives null and null. */
    fun start(a: Activity, onResult: (String?, String?) -> Unit) {
        Morning.scanUntil = Time.now() + 60_000L
        fun end(code: String?, msg: String?) { Morning.scanUntil = 0L; onResult(code, msg) }
        try {
            GmsBarcodeScanning.getClient(a).startScan()
                .addOnSuccessListener { b -> b.rawValue.let { if (it.isNullOrBlank()) end(null, "That code is empty. Try a different one.") else end(it, null) } }
                .addOnCanceledListener { end(null, null) }
                .addOnFailureListener { e ->
                    android.util.Log.w("LockedIn", "scanner: ${e.message}")
                    // The first time, Google Play services downloads the scanner.
                    end(null, if ("download" in (e.message ?: "")) "The scanner is downloading. Try again in a minute." else "The scanner did not start.")
                }
        } catch (_: Exception) { end(null, "This phone has no scanner.") }
    }
}
