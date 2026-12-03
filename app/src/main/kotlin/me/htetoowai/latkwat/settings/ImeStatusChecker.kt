package me.htetoowai.latkwat.settings

import android.content.Context
import android.os.Build
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import me.htetoowai.latkwat.ime.LatKwatImeService

/** Live Android IME enablement and active-selection state for LatKwat. */
data class ImeStatus(
    val isEnabled: Boolean,
    val isSelected: Boolean,
) {
    val isReady: Boolean
        get() = isEnabled && isSelected
}

/** Queries Android IME enablement and default selection status across API 26–35. */
object ImeStatusChecker {

    fun check(context: Context): ImeStatus {
        val targetPackage = context.packageName
        val targetServiceClass = LatKwatImeService::class.java.name
        val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager

        val enabledServices = imm?.enabledInputMethodList
            ?.map { it.packageName to it.serviceName }
            .orEmpty()
        val isEnabled = isServiceEnabled(
            enabledServices = enabledServices,
            targetPackage = targetPackage,
            targetServiceClass = targetServiceClass,
        )

        val currentInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            imm?.currentInputMethodInfo
        } else {
            null
        }
        val isSelected = if (currentInfo != null) {
            isMatchingService(
                packageName = currentInfo.packageName,
                serviceName = currentInfo.serviceName,
                targetPackage = targetPackage,
                targetServiceClass = targetServiceClass,
            )
        } else {
            val defaultIme = Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.DEFAULT_INPUT_METHOD,
            )
            isServiceSelected(
                defaultInputMethod = defaultIme,
                targetPackage = targetPackage,
                targetServiceClass = targetServiceClass,
            )
        }

        return ImeStatus(isEnabled = isEnabled, isSelected = isSelected)
    }

    internal fun isServiceEnabled(
        enabledServices: List<Pair<String, String>>,
        targetPackage: String,
        targetServiceClass: String,
    ): Boolean = enabledServices.any { (pkg, cls) ->
        isMatchingService(
            packageName = pkg,
            serviceName = cls,
            targetPackage = targetPackage,
            targetServiceClass = targetServiceClass,
        )
    }

    internal fun isServiceSelected(
        defaultInputMethod: String?,
        targetPackage: String,
        targetServiceClass: String,
    ): Boolean {
        val parsed = parseComponentName(defaultInputMethod) ?: return false
        return isMatchingService(
            packageName = parsed.first,
            serviceName = parsed.second,
            targetPackage = targetPackage,
            targetServiceClass = targetServiceClass,
        )
    }

    internal fun parseComponentName(flattened: String?): Pair<String, String>? {
        val trimmed = flattened?.trim().orEmpty()
        if (trimmed.isEmpty()) return null
        val slashIndex = trimmed.indexOf('/')
        if (slashIndex <= 0 || slashIndex >= trimmed.lastIndex) return null
        val pkg = trimmed.substring(0, slashIndex)
        val rawClass = trimmed.substring(slashIndex + 1)
        if (pkg.isBlank() || rawClass.isBlank() || '/' in rawClass) return null
        val normalizedClass = normalizeClassName(pkg, rawClass)
        return pkg to normalizedClass
    }

    internal fun isMatchingService(
        packageName: String,
        serviceName: String,
        targetPackage: String,
        targetServiceClass: String,
    ): Boolean {
        if (packageName.isBlank() || targetPackage.isBlank()) return false
        if (packageName != targetPackage) return false
        return normalizeClassName(packageName, serviceName) ==
            normalizeClassName(targetPackage, targetServiceClass)
    }

    private fun normalizeClassName(packageName: String, className: String): String =
        if (className.startsWith(".")) "$packageName$className" else className
}
