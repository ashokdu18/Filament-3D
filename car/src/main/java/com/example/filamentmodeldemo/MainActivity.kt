package com.example.filamentmodeldemo

import android.app.Activity
import android.os.Bundle


class MainActivity : Activity() {

    companion object {
        init {
            System.loadLibrary("filament-jni")
            System.loadLibrary("gltfio-jni")
        }
    }

    override fun onCreate(savedInstanceState: Bundle?)
    {
        super.onCreate(savedInstanceState)
        val filamentView = FilamentSurfaceView(this)
        setContentView(filamentView)

    }

}