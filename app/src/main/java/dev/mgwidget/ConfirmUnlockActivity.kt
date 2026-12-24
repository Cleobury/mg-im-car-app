package dev.mgwidget

import android.app.Activity
import android.app.AlertDialog
import android.os.Bundle

/** Small confirmation dialog shown over the homescreen before unlocking, to avoid pocket/accidental unlocks. */
class ConfirmUnlockActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val name = Store(this).vehicleName ?: "the car"
        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle("Unlock $name?")
            .setPositiveButton("Unlock") { _, _ -> CarCommands.run(this, ACTION_UNLOCK) }
            .setNegativeButton("Cancel", null)
            .setOnDismissListener { finish() }
            .show()
    }
}
