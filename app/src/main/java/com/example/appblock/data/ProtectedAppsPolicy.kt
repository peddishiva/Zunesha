package com.example.appblock.data

import java.util.Locale

enum class ProtectedAppCategory {
    NONE,
    CRITICAL_SYSTEM,
    UPI_PAYMENT,
    BANKING_WALLET,
    AUTHENTICATION_IDENTITY
}

/**
 * Maintainable, offline-only protection registry ensuring UPI, banking, digital wallet,
 * 2FA authenticator, password manager, digital ID, and critical system/OTP apps
 * can never be selected as blocking targets or overlaid by Zunesha.
 *
 * Note: Excluding payment/banking packages prevents Zunesha from ever blocking, inspecting,
 * or drawing overlays over them, but cannot override OS-level RASP checks that banking apps
 * may run against any enabled AccessibilityService.
 */
object ProtectedAppsPolicy {

    /**
     * Critical Android system, telephony, emergency, settings, installer, and SMS/OTP packages.
     */
    val CRITICAL_SYSTEM_PACKAGES: Set<String> = setOf(
        "android",
        "com.android.systemui",
        "com.android.settings",
        "com.google.android.settings",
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
        "com.android.emergency",
        "com.android.dialer",
        "com.google.android.dialer",
        "com.samsung.android.dialer",
        "com.android.contacts",
        "com.google.android.contacts",
        "com.android.mms",
        "com.google.android.apps.messaging",
        "com.samsung.android.messaging"
    )

    /**
     * Dedicated Indian & global UPI / payment applications.
     */
    val UPI_AND_PAYMENT_PACKAGES: Set<String> = setOf(
        "com.google.android.apps.nbu.paisa.user", // Google Pay
        "com.phonepe.app",                        // PhonePe
        "com.phonepe.app.business",               // PhonePe Business
        "net.one97.paytm",                        // Paytm
        "com.paytm.business",                     // Paytm for Business
        "in.org.npci.upiapp",                     // BHIM
        "in.amazon.mShop.android.shopping",       // Amazon India (Amazon Pay UPI)
        "com.amazon.mShop.android.shopping",      // Amazon Shopping / Amazon Pay
        "com.dreamplug.androidapp",               // CRED
        "com.mobikwik_new",                       // MobiKwik
        "com.freecharge.android",                 // Freecharge
        "com.bharatpe.app",                       // BharatPe
        "com.hdfcbank.payzapp",                   // PayZapp (HDFC)
        "com.enstage.wibmo.hdfc",                 // PayZapp legacy / HDFC cards
        "com.sbi.upi",                            // BHIM SBI Pay
        "com.icicibank.pockets",                  // Pockets by ICICI
        "com.naviapp",                            // Navi UPI
        "money.super.payments",                   // super.money UPI
        "indwin.c3.shareapp",                     // slice UPI
        "com.myairtelapp",                        // Airtel Thanks (Airtel Payments Bank / UPI)
        "money.jupiter",                          // Jupiter Money
        "com.epifi.paisa"                         // Fi Money
    )

    /**
     * Major Indian and international banking & digital wallet applications.
     */
    val BANKING_AND_WALLET_PACKAGES: Set<String> = setOf(
        "com.csam.icici.bank.imobile",            // iMobile Pay (ICICI)
        "com.sbi.lotusintouch",                   // YONO SBI
        "com.sbi.SBIFreedomPlus",                 // YONO Lite SBI
        "com.snapwork.hdfc",                      // HDFC Bank MobileBanking
        "com.hdfcbank.android.now",               // HDFC Bank (new app)
        "com.axis.mobile",                        // Axis Mobile
        "com.msf.kbank.mobile",                   // Kotak Mobile Banking
        "com.kotak811mobilebankingapp.instantsavings", // Kotak811
        "com.fss.pnbpsp",                         // PNB ONE
        "com.bankofbaroda.mconnect",              // bob World
        "com.canarabank.mobility",                // Canara ai1
        "com.idfcfirstbank.optimus",              // IDFC FIRST Bank
        "com.rblbank.mobank",                     // RBL MoBank
        "com.indusind.indusmobile",               // IndusMobile
        "com.unionbank.ecommerce.mobile.android", // Vyom (Union Bank)
        "com.fedmobile.fmp",                      // FedMobile (Federal Bank)
        "com.federalbank.fedmobile",              // FedMobile alt
        "com.YesBank",                            // IRIS by YES BANK
        "com.ausmallfinancebank.amb",             // AU 0101 (AU Small Finance Bank)
        "com.boi.ua.android",                     // BOI Mobile
        "in.co.bankofmaharashtra.mahamobile",     // MahaMobile Plus
        "com.iob.iobmobile",                      // IOB Mobile
        "com.indianbank.indsmart",                // IndSMART
        "com.infrasofttech.CentralBank",          // Cent Mobile
        "com.google.android.apps.walletnfcrel",   // Google Wallet
        "com.samsung.android.spay",               // Samsung Wallet
        "com.paypal.android.p2pmobile",           // PayPal
        "com.venmo",                              // Venmo
        "com.squareup.cash",                      // Cash App
        "com.revolut.revolut",                    // Revolut
        "com.chase.sig.android",                  // Chase
        "com.infonow.bofa",                       // Bank of America
        "com.wf.wellsfargomobile",                // Wells Fargo
        "com.citi.citimobile"                     // Citi Mobile
    )

    /**
     * 2FA authenticators, password managers, and government digital identity apps.
     */
    val AUTH_AND_IDENTITY_PACKAGES: Set<String> = setOf(
        "com.google.android.apps.authenticator2", // Google Authenticator
        "com.azure.authenticator",                // Microsoft Authenticator
        "com.authy.authy",                        // Twilio Authy
        "com.duosecurity.duomobile",              // Duo Mobile
        "com.okta.android.auth",                  // Okta Verify
        "com.beemdevelopment.aegis",              // Aegis Authenticator
        "com.bitwarden.authenticator",            // Bitwarden Authenticator
        "com.x8bit.bitwarden",                    // Bitwarden
        "com.onepassword.android",                // 1Password
        "com.agilebits.onepassword",              // 1Password legacy
        "com.lastpass.lpandroid",                 // LastPass
        "keepass2android.keepass2android",        // Keepass2Android
        "com.digilocker.android",                 // DigiLocker
        "in.gov.uidai.mAadhaarPlus"               // mAadhaar
    )

    val ALL_FINANCIAL_AND_AUTH_PACKAGES: Set<String> =
        UPI_AND_PAYMENT_PACKAGES + BANKING_AND_WALLET_PACKAGES + AUTH_AND_IDENTITY_PACKAGES

    private val UPI_PAYMENT_MARKERS = listOf(
        ".upiapp",
        ".upi.",
        "payzapp"
    )

    private val BANKING_MARKERS = listOf(
        "mobilebanking",
        "netbanking",
        ".imobile",
        ".mobank"
    )

    private val AUTH_MARKERS = listOf(
        "authenticator",
        "digilocker",
        "maadhaar"
    )

    fun classifyPackage(packageName: String): ProtectedAppCategory {
        if (packageName.isBlank()) return ProtectedAppCategory.NONE
        if (CRITICAL_SYSTEM_PACKAGES.contains(packageName)) return ProtectedAppCategory.CRITICAL_SYSTEM
        if (UPI_AND_PAYMENT_PACKAGES.contains(packageName)) return ProtectedAppCategory.UPI_PAYMENT
        if (BANKING_AND_WALLET_PACKAGES.contains(packageName)) return ProtectedAppCategory.BANKING_WALLET
        if (AUTH_AND_IDENTITY_PACKAGES.contains(packageName)) return ProtectedAppCategory.AUTHENTICATION_IDENTITY

        val normalized = packageName.lowercase(Locale.US)
        if (UPI_PAYMENT_MARKERS.any { normalized.contains(it) }) return ProtectedAppCategory.UPI_PAYMENT
        if (BANKING_MARKERS.any { normalized.contains(it) }) return ProtectedAppCategory.BANKING_WALLET
        if (AUTH_MARKERS.any { normalized.contains(it) }) return ProtectedAppCategory.AUTHENTICATION_IDENTITY
        return ProtectedAppCategory.NONE
    }

    fun isProtectedFinancialOrAuthPackage(packageName: String): Boolean {
        return when (classifyPackage(packageName)) {
            ProtectedAppCategory.UPI_PAYMENT,
            ProtectedAppCategory.BANKING_WALLET,
            ProtectedAppCategory.AUTHENTICATION_IDENTITY -> true
            else -> false
        }
    }

    fun isNeverBlockablePackage(packageName: String, ownPackageName: String? = null): Boolean {
        if (packageName.isBlank()) return true
        if (!ownPackageName.isNullOrBlank() && packageName == ownPackageName) return true
        return classifyPackage(packageName) != ProtectedAppCategory.NONE
    }
}
