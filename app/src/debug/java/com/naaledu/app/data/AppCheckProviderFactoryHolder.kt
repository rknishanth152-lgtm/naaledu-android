package com.naaledu.app.data

import com.google.firebase.appcheck.AppCheckProviderFactory
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory

/** Debug build variant uses the App Check Debug provider. */
object AppCheckProviderFactoryHolder {
    fun providerFactory(): AppCheckProviderFactory = DebugAppCheckProviderFactory.getInstance()
}
