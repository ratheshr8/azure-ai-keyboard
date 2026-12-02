package com.azureaikeyboard.provider

import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

internal object HttpClients {
    fun default(): OkHttpClient =
        OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(90, TimeUnit.SECONDS)
            .writeTimeout(90, TimeUnit.SECONDS)
            .build()
}
