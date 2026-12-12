package com.naaledu.app.data

import com.google.firebase.appcheck.AppCheckProviderFactory
import com.google.firebase.appcheck.playintegrity.PlayIntegrityAppCheckProviderFactory

/** Release build variant uses the Play Integrity App Check provider. */
object AppCheckProviderFactoryHolder {
    fun providerFactory(): AppCheckProviderFactory = PlayIntegrityAppCheckProviderFactory.getInstance()
}
