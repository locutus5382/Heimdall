package com.locutus5382.heimdall.engine.duko

/** Declared runtime labels, not app detection or verified process identity.
 * Keep the existing persisted emulator field for backward compatibility. */
enum class GamingRuntime {
    EDEN, PEANUTS_NATIVE, ANDROID_NATIVE, ARMSX2, ARMSX3, XENDROID_PLUS, XENDROID, OTHER, UNKNOWN;

    companion object {
        private fun matches(label: String, prefix: String): Boolean =
            label.equals(prefix, ignoreCase = true) ||
                label.startsWith("$prefix ", ignoreCase = true) ||
                label.startsWith("$prefix/", ignoreCase = true)

        fun fromDeclared(label: String): GamingRuntime {
            val value = label.trim()
            return when {
                value.isEmpty() -> UNKNOWN
                matches(value, "Peanuts Native") || matches(value, "PeanutsNative") -> PEANUTS_NATIVE
                matches(value, "Eden") -> EDEN
                matches(value, "ARMSX2") -> ARMSX2
                matches(value, "ARMSX3") -> ARMSX3
                matches(value, "Xendroid Plus") || matches(value, "Xendroid-Plus") ||
                    matches(value, "Xendroid+") -> XENDROID_PLUS
                matches(value, "Xendroid") -> XENDROID
                matches(value, "Native Android") || matches(value, "Android native") -> ANDROID_NATIVE
                else -> OTHER
            }
        }

        fun differentKnownFamilies(a: String, b: String): Boolean {
            val left = fromDeclared(a)
            val right = fromDeclared(b)
            return left != right && left != UNKNOWN && right != UNKNOWN &&
                left != OTHER && right != OTHER
        }
    }
}
