package com.example.model

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.School
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.NeonAmber
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonGreen

/**
 * First-party offline showcase catalog for Redline Soft products on Cafe Bazaar.
 * Zero ad SDKs, zero tracking, and zero network requests.
 *
 * Real assets can be dropped directly into `app/src/main/res/drawable/` using the
 * exact resource names below — cards automatically switch from the clean preview
 * slot to the bundled real images without any code changes:
 * - Icons:       ic_app_simyar / ic_app_studentsuite / ic_app_vebino / ic_app_kiseh
 * - Banners:     banner_simyar / banner_studentsuite / banner_vebino / banner_kiseh
 * - Screenshots: shot_simyar / shot_studentsuite / shot_vebino / shot_kiseh
 */
data class RedlineAppItem(
    val id: String,
    val titleFa: String,
    val headlineFa: String,
    val descriptionFa: String,
    val featuresFa: List<String>,
    val packageName: String,
    val bazaarUrl: String,
    val iconDrawableName: String,
    val bannerDrawableName: String,
    val screenshotDrawableName: String,
    val fallbackIcon: ImageVector,
    val accentColor: Color,
    val secondaryColor: Color,
    val tagFa: String
)

object RedlineApps {
    val all: List<RedlineAppItem> = listOf(
        RedlineAppItem(
            id = "studentsuite",
            titleFa = "دستیار جامع دانشجو",
            headlineFa = "تمام ابزارهای یک ترم در یک اپلیکیشن آفلاین",
            descriptionFa = "مجموعه‌ای از ابزارهای ضروری دانشجویان شامل جزوه‌نویس متنی و تصویری، برنامه‌ریز هفتگی کلاس و امتحانات، تقویم شمسی و ابزارهای مطالعه بدون نیاز به حساب کاربری.",
            featuresFa = listOf(
                "جزوه‌نویس و دفترچه‌بندی",
                "برنامه درسی و تقویم شمسی",
                "فلش‌کارت مرور فاصله‌دار",
                "ماشین‌حساب علمی و معدل",
                "پشتیبانی آفلاین و بکاپ"
            ),
            packageName = "red.line.studentsuite",
            bazaarUrl = "https://cafebazaar.ir/app/red.line.studentsuite",
            iconDrawableName = "ic_app_studentsuite",
            bannerDrawableName = "banner_studentsuite",
            screenshotDrawableName = "shot_studentsuite",
            fallbackIcon = Icons.Default.School,
            accentColor = NeonCyan,
            secondaryColor = Color(0xFF0077C2),
            tagFa = "آموزش و تحصیل"
        ),
        RedlineAppItem(
            id = "kiseh",
            titleFa = "کیسه",
            headlineFa = "حسابداری شخصی و خانواده، هوشمند و آفلاین",
            descriptionFa = "اپلیکیشن مدیریت مالی ایرانی که ثبت دخل و خرج را با دستیار صوتی فارسی، اسکنر فاکتور و رسید و تعیین سقف بودجه ماهانه ساده و سریع می‌کند.",
            featuresFa = listOf(
                "ثبت صوتی فارسی تراکنش",
                "اسکنر هوشمند فاکتور (OCR)",
                "سقف بودجه و هشدار فوری",
                "کاملاً آفلاین و بدون تبلیغ"
            ),
            packageName = "red.line.kiseh",
            bazaarUrl = "https://cafebazaar.ir/app/red.line.kiseh",
            iconDrawableName = "ic_app_kiseh",
            bannerDrawableName = "banner_kiseh",
            screenshotDrawableName = "shot_kiseh",
            fallbackIcon = Icons.Default.AccountBalanceWallet,
            accentColor = NeonGreen,
            secondaryColor = Color(0xFF00897B),
            tagFa = "امور مالی"
        ),
        RedlineAppItem(
            id = "vebino",
            titleFa = "وبینو",
            headlineFa = "وب‌سایت خود را بدون کدنویسی به اپ اندروید تبدیل کنید",
            descriptionFa = "ابزاری کاربردی برای تبدیل وب‌سایت به اپلیکیشن اندرویدی (APK) با قالب موبایلی اختصاصی و بدون نیاز به دانش برنامه‌نویسی.",
            featuresFa = listOf(
                "تبدیل وب‌سایت به اپلیکیشن",
                "بدون نیاز به کدنویسی",
                "خروجی APK اندروید"
            ),
            packageName = "red.line.vebino",
            bazaarUrl = "https://cafebazaar.ir/app/red.line.vebino",
            iconDrawableName = "ic_app_vebino",
            bannerDrawableName = "banner_vebino",
            screenshotDrawableName = "shot_vebino",
            fallbackIcon = Icons.Default.Language,
            accentColor = ElectricBlue,
            secondaryColor = Color(0xFF5E35B1),
            tagFa = "ابزار وب و توسعه"
        ),
        RedlineAppItem(
            id = "simyar",
            titleFa = "سیم‌یار",
            headlineFa = "همراه تخصصی ابزارهای برق و تأسیسات",
            descriptionFa = "محصول اختصاصی تیم ردلاین سافت البرز در حوزه برق؛ برای نمایش جزئیات کامل قابلیت‌ها و اسکرین‌شات واقعی، صفحه رسمی این برنامه را در کافه‌بازار ببینید.",
            featuresFa = listOf(
                "ویژه حوزه برق",
                "توسعه‌یافته توسط ردلاین سافت"
            ),
            packageName = "red.line.bargh",
            bazaarUrl = "https://cafebazaar.ir/app/red.line.bargh",
            iconDrawableName = "ic_app_simyar",
            bannerDrawableName = "banner_simyar",
            screenshotDrawableName = "shot_simyar",
            fallbackIcon = Icons.Default.Bolt,
            accentColor = NeonAmber,
            secondaryColor = Color(0xFFEF6C00),
            tagFa = "برق و ابزار"
        )
    )

    /**
     * Opens the exact product page in Cafe Bazaar app if installed,
     * otherwise safely falls back to the exact Cafe Bazaar web URL.
     */
    fun openInCafeBazaar(context: Context, app: RedlineAppItem) {
        val bazaarAppIntent = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("bazaar://details?id=${app.packageName}")
        ).apply {
            setPackage("com.farsitel.bazaar")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            context.startActivity(bazaarAppIntent)
            return
        } catch (_: Exception) {
            // Fall back to HTTPS URL below
        }
        val webIntent = Intent(
            Intent.ACTION_VIEW,
            Uri.parse(app.bazaarUrl)
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            context.startActivity(webIntent)
        } catch (_: Exception) {
            // Safe no-op if no browser is available
        }
    }
}
