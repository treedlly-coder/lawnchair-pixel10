package app.lawnchair.smartspace.model

data class SmartspaceTarget(
    val id: String,
    val headerAction: SmartspaceAction? = null,
    val score: Float = 0f,
    val featureType: FeatureType,
) {

    enum class FeatureType {
        FEATURE_DATE,
        FEATURE_BATTERY,
        FEATURE_TIPS,
        FEATURE_ONBOARDING,
        FEATURE_MEDIA,
        FEATURE_FLASHLIGHT,
    }
}
