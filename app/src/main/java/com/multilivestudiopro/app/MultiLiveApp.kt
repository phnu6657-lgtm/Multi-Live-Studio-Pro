package com.multilivestudiopro.app

import android.app.Application
import com.multilivestudiopro.app.core.monitor.HardwareMonitor
import com.multilivestudiopro.app.core.platforms.PlatformIntegrations
import com.multilivestudiopro.app.core.security.KeystoreManager
import com.multilivestudiopro.app.core.usb.UsbCaptureManager
import com.multilivestudiopro.app.data.preset.PresetRepository

class MultiLiveApp : Application() {
    lateinit var keystoreManager: KeystoreManager
        private set
    lateinit var usbCaptureManager: UsbCaptureManager
        private set
    lateinit var hardwareMonitor: HardwareMonitor
        private set
    lateinit var platformIntegrations: PlatformIntegrations
        private set
    lateinit var presetRepository: PresetRepository
        private set

    override fun onCreate() {
        super.onCreate()
        keystoreManager = KeystoreManager(this)
        usbCaptureManager = UsbCaptureManager(this)
        hardwareMonitor = HardwareMonitor(this)
        platformIntegrations = PlatformIntegrations(keystoreManager)
        presetRepository = PresetRepository(this)
        usbCaptureManager.register()
    }
}
