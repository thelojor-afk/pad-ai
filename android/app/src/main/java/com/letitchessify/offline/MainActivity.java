package com.letitchessify.offline;

import android.os.Bundle;
import com.getcapacitor.BridgeActivity;
import org.opencv.android.OpenCVLoader;

public class MainActivity extends BridgeActivity {

    @Override
    public void onCreate(Bundle savedInstanceState) {
        // Custom (non-npm) Capacitor plugins must be registered manually,
        // before super.onCreate() -- this is what wires ChessOfflinePlugin.kt
        // to the "ChessOffline" name used in chessNative.ts's registerPlugin().
        registerPlugin(ChessOfflinePlugin.class);

        super.onCreate(savedInstanceState);

        // OpenCV Android needs an explicit init call before any OpenCV Mat/
        // Imgproc/Calib3d code runs -- ModelRunner.kt, ChessboardGridDetector.kt,
        // and friends will crash on first use without this. initDebug() loads
        // the bundled native OpenCV .so; if you added OpenCV as a Gradle
        // dependency (recommended, per SETUP.md) rather than the older manual
        // SDK-folder approach, initDebug() is the correct call either way.
        if (!OpenCVLoader.initDebug()) {
            android.util.Log.e("MainActivity", "OpenCV initialization failed");
        }
    }
}