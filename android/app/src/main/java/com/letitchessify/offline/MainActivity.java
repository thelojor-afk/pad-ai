package com.letitchessify.offline;

import android.os.Bundle;
import com.getcapacitor.BridgeActivity;
import org.opencv.android.OpenCVLoader;

public class MainActivity extends BridgeActivity {
    @Override
    public void onCreate(Bundle savedInstanceState) {
        registerPlugin(ChessOfflinePlugin.class);
        registerPlugin(ChessAutomationPlugin.class);
        super.onCreate(savedInstanceState);
        if (!OpenCVLoader.initDebug()) {
            android.util.Log.e("MainActivity", "OpenCV initialization failed");
        }
    }
}