package com.example.appblock.data

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.util.Log
import com.example.BuildConfig
import com.example.appblock.model.InstalledApp

enum class PackageIneligibilityReason {
    BLANK,
    SELF_PACKAGE,
    DEFAULT_LAUNCHER,
    CRITICAL_SYSTEM,
    PROTECTED_FINANCIAL_OR_AUTH,
    NOT_INSTALLED,
    INELIGIBLE_SYSTEM_APP
}

data class PackageEligibility(
    val packageName: String,
    val isEligible: Boolean,
    val reason: PackageIneligibilityReason? = null,
    val label: String? = null
)

data class SelectionValidationResult(
    val validPackages: Set<String>,
    val rejectedPackages: Map<String, PackageIneligibilityReason>
) {
    val isAllValid: Boolean
        get() = rejectedPackages.isEmpty() && validPackages.isNotEmpty()
}

/**
 * Repository to query and filter installed user applications for focus blocking.
 */
class AppRepository(
    private val context: Context,
    private val blockPreferences: BlockPreferences = BlockPreferences(context)
) {

    companion object {
        private const val TAG = "AppBlock"

        // Packages that should never be blocked for phone usability, OTP reception, & system stability
        val CRITICAL_PACKAGES: Set<String> = ProtectedAppsPolicy.CRITICAL_SYSTEM_PACKAGES

        // UPI, banking, payment, wallet, 2FA authenticator, password manager, and government ID packages.
        // Protected from accidental focus blocking or daily limits.
        val PROTECTED_FINANCIAL_AND_AUTH_PACKAGES: Set<String> =
            ProtectedAppsPolicy.ALL_FINANCIAL_AND_AUTH_PACKAGES

        /**
         * Returns true if [packageName] is a UPI, banking, payment, or authentication app
         * that must never be selected for focus blocking or daily app limits.
         */
        fun isProtectedFinancialOrAuthPackage(packageName: String): Boolean =
            ProtectedAppsPolicy.isProtectedFinancialOrAuthPackage(packageName)

        /**
         * Defense-in-depth check used by AccessibilityService and BlockOverlayController to guarantee
         * Zunesha itself, critical system, UPI, banking, payment, and authentication packages are never
         * blocked or overlaid.
         */
        fun isNeverBlockablePackage(packageName: String, ownPackageName: String? = null): Boolean =
            ProtectedAppsPolicy.isNeverBlockablePackage(packageName, ownPackageName)
    }

    /**
     * Queries launchable applications on the device, excluding Zunesha, default launcher,
     * and critical system packages, and marking protected financial/auth/system apps ineligible.
     */
    fun getLaunchableApps(): List<InstalledApp> {
        val pm = context.packageManager
        val mainIntent = Intent(Intent.ACTION_MAIN, null).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }

        val resolveInfos = try {
            pm.queryIntentActivities(mainIntent, 0)
        } catch (e: Exception) {
            if (BuildConfig.DEBUG) Log.e(TAG, "Failed to query launchable activities", e)
            emptyList()
        }

        val currentPackage = context.packageName
        val defaultLauncherPackage = getDefaultLauncherPackage(pm)
        val selectedPackages = blockPreferences.getSelectedPackages()

        val appList = mutableListOf<InstalledApp>()
        val seenPackages = mutableSetOf<String>()

        for (resolveInfo in resolveInfos) {
            val pkgName = resolveInfo.activityInfo.packageName

            if (seenPackages.contains(pkgName)) continue
            seenPackages.add(pkgName)

            if (pkgName == currentPackage) continue
            if (pkgName == defaultLauncherPackage) continue
            if (CRITICAL_PACKAGES.contains(pkgName)) continue

            val eligibility = evaluatePackage(
                packageName = pkgName,
                defaultLauncherPackage = defaultLauncherPackage
            )
            if (eligibility.reason == PackageIneligibilityReason.NOT_INSTALLED) continue

            val label = eligibility.label ?: try {
                resolveInfo.loadLabel(pm).toString()
            } catch (_: Exception) {
                pkgName
            }
            val icon = try {
                resolveInfo.loadIcon(pm)
            } catch (_: Exception) {
                null
            }

            appList.add(
                InstalledApp(
                    packageName = pkgName,
                    appName = label,
                    icon = icon,
                    isSelected = eligibility.isEligible && selectedPackages.contains(pkgName),
                    isSuspended = false,
                    isEligible = eligibility.isEligible
                )
            )
        }

        return appList.sortedWith(
            compareByDescending<InstalledApp> { it.isEligible }
                .thenBy(String.CASE_INSENSITIVE_ORDER) { it.appName }
                .thenBy { it.packageName }
        )
    }

    /**
     * Resolves the current default home/launcher application package.
     */
    fun getDefaultLauncherPackage(pm: PackageManager = context.packageManager): String? {
        val homeIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_HOME)
        }
        val resolveInfo = pm.resolveActivity(homeIntent, PackageManager.MATCH_DEFAULT_ONLY)
        return resolveInfo?.activityInfo?.packageName
    }

    /**
     * Authoritative policy evaluating whether [packageName] is eligible and safe to block.
     * Covers self, current default launcher, critical system packages, UPI/banking/auth apps,
     * installation status, and system-app eligibility (!isSystem || isUpdatedSystem || isCommonUserApp).
     */
    fun evaluatePackage(
        packageName: String,
        defaultLauncherPackage: String? = getDefaultLauncherPackage()
    ): PackageEligibility {
        if (packageName.isBlank()) {
            return PackageEligibility(packageName, isEligible = false, reason = PackageIneligibilityReason.BLANK)
        }
        if (packageName == context.packageName) {
            return PackageEligibility(packageName, isEligible = false, reason = PackageIneligibilityReason.SELF_PACKAGE)
        }
        if (!defaultLauncherPackage.isNullOrBlank() && packageName == defaultLauncherPackage) {
            return PackageEligibility(packageName, isEligible = false, reason = PackageIneligibilityReason.DEFAULT_LAUNCHER)
        }
        if (CRITICAL_PACKAGES.contains(packageName)) {
            return PackageEligibility(packageName, isEligible = false, reason = PackageIneligibilityReason.CRITICAL_SYSTEM)
        }

        val pm = context.packageManager
        val appInfo = try {
            pm.getApplicationInfo(packageName, 0)
        } catch (_: PackageManager.NameNotFoundException) {
            return PackageEligibility(packageName, isEligible = false, reason = PackageIneligibilityReason.NOT_INSTALLED)
        } catch (e: Exception) {
            if (BuildConfig.DEBUG) Log.w(TAG, "Could not retrieve info for package: $packageName", e)
            return PackageEligibility(packageName, isEligible = false, reason = PackageIneligibilityReason.NOT_INSTALLED)
        }

        val label = try {
            pm.getApplicationLabel(appInfo).toString().ifBlank { packageName }
        } catch (_: Exception) {
            packageName
        }

        if (isProtectedFinancialOrAuthPackage(packageName)) {
            return PackageEligibility(
                packageName = packageName,
                isEligible = false,
                reason = PackageIneligibilityReason.PROTECTED_FINANCIAL_OR_AUTH,
                label = label
            )
        }

        val isSystem = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0
        val isUpdatedSystem = (appInfo.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0
        val isEligible = !isSystem || isUpdatedSystem || isCommonUserApp(packageName)

        return PackageEligibility(
            packageName = packageName,
            isEligible = isEligible,
            reason = if (isEligible) null else PackageIneligibilityReason.INELIGIBLE_SYSTEM_APP,
            label = label
        )
    }

    /**
     * Validates a set of packages against the unified eligibility policy.
     */
    fun validatePackages(packages: Set<String>): SelectionValidationResult {
        val defaultLauncher = getDefaultLauncherPackage()
        val valid = linkedSetOf<String>()
        val rejected = linkedMapOf<String, PackageIneligibilityReason>()
        for (pkg in packages.sorted()) {
            val res = evaluatePackage(pkg, defaultLauncher)
            if (res.isEligible) {
                valid.add(pkg)
            } else {
                rejected[pkg] = res.reason ?: PackageIneligibilityReason.INELIGIBLE_SYSTEM_APP
            }
        }
        return SelectionValidationResult(validPackages = valid, rejectedPackages = rejected)
    }

    fun getAppLabel(packageName: String): String {
        return try {
            val pm = context.packageManager
            val appInfo = pm.getApplicationInfo(packageName, 0)
            pm.getApplicationLabel(appInfo).toString().ifBlank { packageName }
        } catch (_: Exception) {
            packageName
        }
    }

    fun resolvePrimaryApp(packages: Set<String>): Pair<String, String> {
        if (packages.isEmpty()) return "" to ""
        val candidates = packages.map { pkg -> pkg to getAppLabel(pkg) }
        return candidates.minWith(
            compareBy<Pair<String, String>, String>(String.CASE_INSENSITIVE_ORDER) { it.second }
                .thenBy { it.first }
        )
    }

    fun isSafeToBlock(packageName: String): Boolean {
        return evaluatePackage(packageName).isEligible
    }

    fun formatIneligibilityReason(reason: PackageIneligibilityReason): String {
        return when (reason) {
            PackageIneligibilityReason.BLANK -> "Invalid blank package name"
            PackageIneligibilityReason.SELF_PACKAGE -> "Zunesha cannot block itself"
            PackageIneligibilityReason.DEFAULT_LAUNCHER -> "Default home launcher cannot be blocked"
            PackageIneligibilityReason.CRITICAL_SYSTEM -> "Critical system app is protected"
            PackageIneligibilityReason.PROTECTED_FINANCIAL_OR_AUTH -> "Payment, banking, and authentication apps are protected and cannot be blocked"
            PackageIneligibilityReason.NOT_INSTALLED -> "App is not installed on this device"
            PackageIneligibilityReason.INELIGIBLE_SYSTEM_APP -> "Protected system app cannot be blocked"
        }
    }

    private fun isCommonUserApp(packageName: String): Boolean {
        return packageName.startsWith("com.google.android.youtube") ||
            packageName.startsWith("com.android.chrome") ||
            packageName.startsWith("com.google.android.apps.maps") ||
            packageName.startsWith("com.google.android.apps.photos") ||
            packageName.startsWith("com.instagram") ||
            packageName.startsWith("com.facebook") ||
            packageName.startsWith("com.snapchat") ||
            packageName.startsWith("com.twitter") ||
            packageName.startsWith("com.zhiliaoapp.musically")
    }
}
