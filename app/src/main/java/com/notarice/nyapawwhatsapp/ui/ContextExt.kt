package com.notarice.nyapawwhatsapp.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.res.AssetManager
import android.content.res.Configuration
import android.content.res.Resources
import android.os.LocaleList
import com.notarice.nyapawwhatsapp.data.AppLanguage

tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/**
 * Returns a context that resolves resources in the selected app language while
 * keeping the original Activity as its base. Keeping the Activity in the
 * wrapper chain means [findActivity] and ActivityResult launchers keep working.
 */
fun Context.withAppLanguage(language: AppLanguage): Context {
    val locale = language.locale ?: return this
    val configuration = Configuration(resources.configuration).apply {
        setLocales(LocaleList(locale))
    }
    val localized = createConfigurationContext(configuration)
    return object : ContextWrapper(this) {
        override fun getResources(): Resources = localized.resources

        override fun getAssets(): AssetManager = localized.assets
    }
}
