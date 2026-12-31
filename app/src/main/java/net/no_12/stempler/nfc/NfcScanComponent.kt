package net.no_12.stempler.nfc

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager

/** Decides whether Android offers scanned tags to this app while it is not in the foreground. */
object NfcScanComponent {
    /** Name of the activity-alias in the manifest that holds the NFC intent filters. */
    internal const val ALIAS = "net.no_12.stempler.NfcScan"

    fun setEnabled(context: Context, enabled: Boolean) {
        val component = ComponentName(context, ALIAS)
        val state = if (enabled) PackageManager.COMPONENT_ENABLED_STATE_ENABLED
        else PackageManager.COMPONENT_ENABLED_STATE_DISABLED
        if (context.packageManager.getComponentEnabledSetting(component) != state) {
            context.packageManager.setComponentEnabledSetting(component, state, PackageManager.DONT_KILL_APP)
        }
    }
}
