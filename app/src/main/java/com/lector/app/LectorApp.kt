package com.lector.app

import android.app.Application
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader

class LectorApp : Application() {
    override fun onCreate() {
        super.onCreate()
        // Required by pdfbox-android for font metrics during text extraction.
        runCatching { PDFBoxResourceLoader.init(applicationContext) }
    }
}
