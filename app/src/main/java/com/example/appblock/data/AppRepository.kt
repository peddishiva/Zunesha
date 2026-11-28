package com.example.appblock.data

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.util.Log
import com.example.appblock.model.InstalledApp

enum class PackageIneligibilityReason {
    BLANK,
    SELF_PACKAGE,
    DEFAULT_LAUNCHER,
    CRITICAL_SYSTEM,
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

        // Packages that should never be blocked for phone usability & system stability
        val CRITICAL_PACKAGES = setOf(
            "android",
            "com.android.systemui",
            "com.android.settings",
            "com.android.providers.settings",
            "com.android.packageinstaller",
            "com.google.android.packageinstaller",
            "com.android.permissioncontroller",
            "com.google.android.permissioncontroller",
            "com.google.android.gms",
            "com.google.android.gsf",
            "com.google.android.deskclock",
            "com.android.deskclock",
            "com.android.phone",
            "com.android.server.telecom",
            "com.android.emergency"
        )
    }

    /**
     * Queries launchable applications on the device, excluding App Block, launchers, and critical system packages.
     */
    fun getLaunchableApps(): List<InstalledApp> {
        val pm = context.packageManager
        val mainIntent = Intent(Intent.ACTION_MAIN, null).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }

        val resolveInfos = try {
            pm.queryIntentActivities(mainIntent, 0)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to query launchable activities", e)
            emptyList()
        }

        val currentPackage = context.packageName
        val defaultLauncherPackage = getDefaultLauncherPackage(pm)
        val selectedPackages = blockPreferences.getSelectedPackages()

        val appList = mutableListOf<InstalledApp>()
        val seenPackages = mutableSetOf<String>()

        for (resolveInfo in resolveInfos) {
            val pkgName = resolveInfo.activityInfo.packageName

            // Avoid duplicates across multiple launcher activities in the same package
            if (seenPackages.contains(pkgName)) continue
            seenPackages.add(pkgName)

            // Exclude self
            if (pkgName == currentPackage) continue

            // Exclude current default launcher to prevent soft-bricking user navigation
            if (pkgName == defaultLauncherPackage) continue

            // Exclude obvious critical system packages
            if (CRITICAL_PACKAGES.contains(pkgName)) continue

            val eligibility = evaluatePackage(
                packageName = pkgName,
                defaultLauncherPackage = defaultLauncherPackage
            )
            if (eligibility.reason == PackageIneligibilityReason.NOT_INSTALLED) continue

            val label = eligibility.label ?: try {
                resolveInfo.loadLabel(pm).toString()
            } catch (e: Exception) {
                pkgName
            }
            val icon = try {
                resolveInfo.loadIcon(pm)
            } catch (e: Exception) {
                null
            }

            appList.add(
                InstalledApp(
                    packageName = pkgName,
                    appName = label,
                    icon = icon,
                    isSelected = selectedPackages.contains(pkgName),
                    isSuspended = false,
                    isEligible = eligibility.isEligible
                )
            )
        }

        // Sort eligible apps first, then alphabetically by app name (tie-break by packageName)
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
     * Covers self, current default launcher, critical system packages, installation status,
     * and system-app eligibility (!isSystem || isUpdatedSystem || isCommonUserApp).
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
        } catch (e: PackageManager.NameNotFoundException) {
            return PackageEligibility(packageName, isEligible = false, reason = PackageIneligibilityReason.NOT_INSTALLED)
        } catch (e: Exception) {
            Log.w(TAG, "Could not retrieve info for package: $packageName", e)
            return PackageEligibility(packageName, isEligible = false, reason = PackageIneligibilityReason.NOT_INSTALLED)
        }

        val isSystem = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0
        val isUpdatedSystem = (appInfo.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0
        val isEligible = !isSystem || isUpdatedSystem || isCommonUserApp(packageName)
        val label = try {
            pm.getApplicationLabel(appInfo).toString().ifBlank { packageName }
        } catch (e: Exception) {
            packageName
        }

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

    /**
     * Resolves a human-readable app label for [packageName], falling back to [packageName].
     */
    fun getAppLabel(packageName: String): String {
        return try {
            val pm = context.packageManager
            val appInfo = pm.getApplicationInfo(packageName, 0)
            pm.getApplicationLabel(appInfo).toString().ifBlank { packageName }
        } catch (e: Exception) {
            packageName
        }
    }

    /**
     * Deterministically selects a primary (packageName, label) pair for a non-empty package set.
     */
    fun resolvePrimaryApp(packages: Set<String>): Pair<String, String> {
        if (packages.isEmpty()) return "" to ""
        val candidates = packages.map { pkg -> pkg to getAppLabel(pkg) }
        val primary = candidates.minWith(
            compareBy<Pair<String, String>, String>(String.CASE_INSENSITIVE_ORDER) { it.second }
                .thenBy { it.first }
        )
        return primary
    }

    /**
     * Verifies if a package is safe and eligible to block.
     */
    fun isSafeToBlock(packageName: String): Boolean {
        return evaluatePackage(packageName).isEligible
    }

    fun formatIneligibilityReason(reason: PackageIneligibilityReason): String {
        return when (reason) {
            PackageIneligibilityReason.BLANK -> "Invalid blank package name"
            PackageIneligibilityReason.SELF_PACKAGE -> "Zunesha cannot block itself"
            PackageIneligibilityReason.DEFAULT_LAUNCHER -> "Default home launcher cannot be blocked"
            PackageIneligibilityReason.CRITICAL_SYSTEM -> "Critical system app is protected"
            PackageIneligibilityReason.NOT_INSTALLED -> "App is not installed on this device"
            PackageIneligibilityReason.INELIGIBLE_SYSTEM_APP -> "Protected system app cannot be blocked"
        }
    }

    /**
     * Returns true if the package is a known user-facing app that might be installed as a system app.
     */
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

