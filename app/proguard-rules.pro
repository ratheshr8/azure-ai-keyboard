# Keep Azure client models if minify is enabled later.
-keepclassmembers class * {
    @com.google.gson.annotations.SerializedName <fields>;
}
