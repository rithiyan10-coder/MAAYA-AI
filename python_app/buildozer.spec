[app]

title = MAAYA MARK.2
package.name = maaya
package.domain = com.maaya
source.dir = .
source.include_exts = py,png,jpg,jpeg,kv,atlas,ttf,json,txt
version = 0.1.0
requirements = python3,kivy,pyjnius
orientation = portrait
fullscreen = 0

# Android permissions required for the app's network-based AI chat.
# Android speech recognition and TTS use the platform voice services.
android.permissions = INTERNET,RECORD_AUDIO
android.api = 34
android.minapi = 23
android.archs = arm64-v8a, armeabi-v7a
android.accept_sdk_license = True

[buildozer]
log_level = 2
warn_on_root = 1
