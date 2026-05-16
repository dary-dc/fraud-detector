package com.fraud.detector.util

import android.content.Context
import android.telephony.TelephonyManager
import java.util.Locale

/** Best-effort device region (for libphonenumber parsing). */
fun deviceRegion(context: Context): String {
    val tm = context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
    val sim = tm?.simCountryIso?.uppercase(Locale.US)
    if (!sim.isNullOrBlank()) return sim
    val net = tm?.networkCountryIso?.uppercase(Locale.US)
    if (!net.isNullOrBlank()) return net
    return Locale.getDefault().country.ifBlank { "US" }
}
