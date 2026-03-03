# Add project specific ProGuard rules here.

# Keep R class and its inner classes entirely to allow reflection
-keep class com.leonidshutov.purga.R$* {
    public static <fields>;
}

# Keep Timber tree for logging
-keep class timber.log.Timber$Tree { *; }
-keep interface timber.log.Timber$Tree { *; }
