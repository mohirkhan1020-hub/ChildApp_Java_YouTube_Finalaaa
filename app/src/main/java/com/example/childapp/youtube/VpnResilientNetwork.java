package com.example.childapp.utils;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.bumptech.glide.Glide;
import com.bumptech.glide.integration.okhttp3.OkHttpUrlLoader;
import com.bumptech.glide.load.model.GlideUrl;

import java.io.File;
import java.io.InputStream;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.Arrays;
import java.util.Collections;
import java.util.concurrent.TimeUnit;

import okhttp3.Cache;
import okhttp3.Dns;
import okhttp3.OkHttpClient;

public final class VpnResilientNetwork {

    private static volatile OkHttpClient sharedClient;
    private static volatile boolean glideInitialized = false;

    private VpnResilientNetwork() {}

    public static synchronized OkHttpClient getSharedClient() {
        return getSharedClient(null);
    }

    public static synchronized OkHttpClient getSharedClient(@Nullable Context context) {
        if (sharedClient != null) return sharedClient;

        Dns resilientDns = hostname -> {
            try {
                return Dns.SYSTEM.lookup(hostname);
            } catch (UnknownHostException primaryEx) {
                try {
                    return Arrays.asList(InetAddress.getAllByName(hostname));
                } catch (Throwable secondaryEx) {
                    if ("www.youtube.com".equalsIgnoreCase(hostname)
                            || "m.youtube.com".equalsIgnoreCase(hostname)
                            || "youtubei.googleapis.com".equalsIgnoreCase(hostname)) {
                        return Collections.singletonList(InetAddress.getByName("142.250.190.78"));
                    }
                    throw primaryEx;
                }
            }
        };

        OkHttpClient.Builder builder = new OkHttpClient.Builder()
                .dns(resilientDns)
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(25, TimeUnit.SECONDS)
                .writeTimeout(15, TimeUnit.SECONDS)
                .retryOnConnectionFailure(true);

        try {
            if (context != null) {
                File cacheDir = new File(context.getApplicationContext().getCacheDir(), "vpn_resilient_cache");
                if (!cacheDir.exists()) cacheDir.mkdirs();
                builder.cache(new Cache(cacheDir, 25L * 1024L * 1024L));
            }
        } catch (Throwable ignored) {}

        sharedClient = builder.build();
        return sharedClient;
    }

    public static synchronized void initGlide(@NonNull Context context) {
        if (glideInitialized) return;
        try {
            OkHttpClient client = getSharedClient(context);
            Glide.get(context.getApplicationContext())
                    .getRegistry()
                    .replace(GlideUrl.class, InputStream.class, new OkHttpUrlLoader.Factory(client));
            glideInitialized = true;
        } catch (Throwable ignored) {}
    }
}