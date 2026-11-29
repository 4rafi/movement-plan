# Debug builds are not minified. Keep this file so the release build type
# can reference the default optimize rules plus project rules.

# The WebView calls this by name.
-keepclassmembers class com.rafi.movementplan.WidgetBridge {
    @android.webkit.JavascriptInterface <methods>;
}
