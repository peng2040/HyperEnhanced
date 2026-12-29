package com.hyper.enhanced.superlyric;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.hchen.superlyric.provider.apple.AppleProvider;
import com.hchen.superlyric.provider.base.MusicProvider;
import com.hchen.superlyric.provider.bodian.BodianProvider;
import com.hchen.superlyric.provider.kugou.KuGouLiteProvider;
import com.hchen.superlyric.provider.kugou.KuGouProvider;
import com.hchen.superlyric.provider.kuwo.KuwoCarProvider;
import com.hchen.superlyric.provider.kuwo.KuwoProvider;
import com.hchen.superlyric.provider.miui.MiuiProvider;
import com.hchen.superlyric.provider.mobilemusic.MobileMusicProvider;
import com.hchen.superlyric.provider.netease.NeteaseProvider;
import com.hchen.superlyric.provider.poweramp.PowerampProvider;
import com.hchen.superlyric.provider.qq.QQMusicProvider;
import com.hchen.superlyric.provider.salt.SaltProvider;
import com.hchen.superlyric.provider.soda.SodaProvider;
import com.hchen.superlyric.provider.spotify.SpotifyProvider;

import java.util.Collections;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

/**
 * Explicit static registry replacing upstream @HookThis / HookMaps annotation processing.
 */
public final class SuperLyricRegistry {
    private static final Map<String, Supplier<MusicProvider>> PROVIDERS = Map.ofEntries(
        Map.entry("com.apple.android.music", AppleProvider::new),
        Map.entry("cn.wenyu.bodian", BodianProvider::new),
        Map.entry("com.kugou.android", KuGouProvider::new),
        Map.entry("com.kugou.android.lite", KuGouLiteProvider::new),
        Map.entry("cn.kuwo.player", KuwoProvider::new),
        Map.entry("cn.kuwo.kwmusiccar", KuwoCarProvider::new),
        Map.entry("cmccwm.mobilemusic", MobileMusicProvider::new),
        Map.entry("com.miui.player", MiuiProvider::new),
        Map.entry("com.netease.cloudmusic", NeteaseProvider::new),
        Map.entry("com.maxmpz.audioplayer", PowerampProvider::new),
        Map.entry("com.tencent.qqmusic", QQMusicProvider::new),
        Map.entry("com.salt.music", SaltProvider::new),
        Map.entry("com.luna.music", SodaProvider::new),
        Map.entry("com.spotify.music", SpotifyProvider::new)
    );

    private SuperLyricRegistry() {
    }

    public static boolean isSupportedMusicPackage(@Nullable String packageName) {
        return packageName != null && PROVIDERS.containsKey(packageName);
    }

    @Nullable
    public static MusicProvider createProvider(@NonNull String packageName) {
        Supplier<MusicProvider> factory = PROVIDERS.get(packageName);
        return factory != null ? factory.get() : null;
    }

    @NonNull
    public static Set<String> supportedPackages() {
        return Collections.unmodifiableSet(PROVIDERS.keySet());
    }
}
