// Top-level build file where you can add configuration options common to all sub-projects/modules.
plugins {
    alias(libs.plugins.android.application) apply false
    // FCM: se aplica en :app solo si existe app/google-services.json
    alias(libs.plugins.google.services) apply false
}