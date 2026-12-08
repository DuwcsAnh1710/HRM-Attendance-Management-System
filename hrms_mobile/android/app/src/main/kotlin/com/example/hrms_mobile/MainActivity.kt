package com.example.hrms_mobile

import io.flutter.embedding.android.FlutterActivity
import io.flutter.embedding.engine.FlutterEngine
import io.flutter.plugin.common.MethodChannel

class MainActivity : FlutterActivity() {
    private var nfcChannel: MethodChannel? = null
    private var reader: CccdNfcReader? = null

    override fun configureFlutterEngine(flutterEngine: FlutterEngine) {
        super.configureFlutterEngine(flutterEngine)
        val channel = MethodChannel(flutterEngine.dartExecutor.binaryMessenger, "com.hrms.mobile/nfc_cccd")
        val nfcReader = CccdNfcReader(this) { channel.invokeMethod("onNfcReading", null) }
        nfcChannel = channel
        reader = nfcReader
        channel.setMethodCallHandler { call, result ->
            when (call.method) {
                "isNfcAvailable" -> result.success(nfcReader.availability())
                "startNfcRead" -> nfcReader.start(
                    call.argument<String>("documentNumber"),
                    call.argument<String>("dateOfBirth"),
                    call.argument<String>("dateOfExpiry"),
                    result,
                )
                "cancelNfcRead" -> {
                    nfcReader.cancel()
                    result.success(null)
                }
                else -> result.notImplemented()
            }
        }
    }

    override fun onPause() {
        reader?.cancel()
        super.onPause()
    }

    override fun cleanUpFlutterEngine(flutterEngine: FlutterEngine) {
        nfcChannel?.setMethodCallHandler(null)
        reader?.dispose()
        nfcChannel = null
        reader = null
        super.cleanUpFlutterEngine(flutterEngine)
    }
}
