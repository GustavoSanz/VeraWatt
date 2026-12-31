package com.vera_watt

import android.content.pm.ActivityInfo
import android.os.Bundle
import androidx.fragment.app.FragmentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import com.vera_watt.ui.VeraWattApp
import com.vera_watt.ui.theme.VeraWattTheme
import com.vera_watt.viewmodel.VeraWattViewModel

class MainActivity : FragmentActivity() {
    private val vm: VeraWattViewModel by viewModels()
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        setContent { 
            VeraWattTheme(darkTheme = vm.isDarkMode) { 
                VeraWattApp(vm) 
            } 
        }
    }

    override fun onResume() {
        super.onResume()
        vm.setAppInForeground(true)
    }

    override fun onPause() {
        vm.setAppInForeground(false)
        super.onPause()
    }
}
