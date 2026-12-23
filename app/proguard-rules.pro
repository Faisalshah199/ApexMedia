# ApexMedia ProGuard / R8 Rules

# Keep Kotlin Serialization & Data Models
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt

# Media3 & Jellyfin FFmpeg Decoder (loaded reflectively by DefaultRenderersFactory)
-keep class androidx.media3.decoder.ffmpeg.** { *; }
-keep class org.jellyfin.media3.ffmpeg.** { *; }
-keepclassmembers class androidx.media3.decoder.ffmpeg.FfmpegAudioRenderer {
    public <init>(android.os.Handler, androidx.media3.exoplayer.audio.AudioRendererEventListener, androidx.media3.exoplayer.audio.AudioSink);
}
-keepclassmembers class androidx.media3.exoplayer.rtsp.RtspMediaSource$Factory {
    public <init>();
}
-keepclassmembers class androidx.media3.exoplayer.hls.HlsMediaSource$Factory {
    public <init>(androidx.media3.datasource.DataSource$Factory);
}
-keepclassmembers class androidx.media3.exoplayer.dash.DashMediaSource$Factory {
    public <init>(androidx.media3.datasource.DataSource$Factory);
}

# Room & Parcelable/Serializable safety
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class *
-dontwarn androidx.room.paging.**

# Coroutines
-dontwarn kotlinx.coroutines.**
