package id.local.librecan

import android.app.Application
import id.local.librecan.ble.BleManager

class LibreCanApp : Application() {
    val bleManager: BleManager by lazy { BleManager(applicationContext) }

    override fun onTerminate() {
        bleManager.release()
        super.onTerminate()
    }
}
