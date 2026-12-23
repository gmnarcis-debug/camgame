package com.example.util

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import com.example.R
import java.util.Calendar

/**
 * Persian formatting, Solar Hijri (Jalali) calendar conversion, and safe external intents.
 */
object PersianUtils {
    private val persianDigits = charArrayOf('۰', '۱', '۲', '۳', '۴', '۵', '۶', '۷', '۸', '۹')

    private val jalaliMonths = arrayOf(
        "فروردین", "اردیبهشت", "خرداد", "تیر", "مرداد", "شهریور",
        "مهر", "آبان", "آذر", "دی", "بهمن", "اسفند"
    )

    fun toPersianDigits(input: String): String {
        val sb = StringBuilder(input.length)
        for (ch in input) {
            if (ch in '0'..'9') {
                sb.append(persianDigits[ch - '0'])
            } else {
                sb.append(ch)
            }
        }
        return sb.toString()
    }

    fun Int.fa(): String = toPersianDigits(this.toString())

    fun formatPercent(value: Int): String = "${toPersianDigits(value.coerceIn(0, 100).toString())}٪"

    fun formatTime(seconds: Int): String {
        val safe = seconds.coerceAtLeast(0)
        val m = safe / 60
        val s = safe % 60
        return toPersianDigits("%02d:%02d".format(m, s))
    }

    fun formatJalaliDate(timestampMillis: Long): String {
        val cal = Calendar.getInstance().apply { timeInMillis = timestampMillis }
        val gy = cal.get(Calendar.YEAR)
        val gm = cal.get(Calendar.MONTH) + 1
        val gd = cal.get(Calendar.DAY_OF_MONTH)
        val hour = cal.get(Calendar.HOUR_OF_DAY)
        val minute = cal.get(Calendar.MINUTE)
        val (jy, jm, jd) = gregorianToJalali(gy, gm, gd)
        val monthName = jalaliMonths[(jm - 1).coerceIn(0, 11)]
        val datePart = "$jd $monthName $jy"
        val timePart = "%02d:%02d".format(hour, minute)
        return toPersianDigits("$datePart - $timePart")
    }

    private fun gregorianToJalali(gy: Int, gm: Int, gd: Int): Triple<Int, Int, Int> {
        val gDaysInMonth = intArrayOf(0, 31, 59, 90, 120, 151, 181, 212, 243, 273, 304, 334)
        val gy2 = if (gm > 2) gy + 1 else gy
        var days = 355666 + (365 * gy) + ((gy2 + 3) / 4) - ((gy2 + 99) / 100) + ((gy2 + 399) / 400) + gd + gDaysInMonth[gm - 1]
        var jy = -1595 + (33 * (days / 12053))
        days %= 12053
        jy += 4 * (days / 1461)
        days %= 1461
        if (days > 365) {
            jy += (days - 1) / 365
            days = (days - 1) % 365
        }
        val jm = if (days < 186) 1 + (days / 31) else 7 + ((days - 186) / 30)
        val jd = 1 + if (days < 186) days % 31 else (days - 186) % 30
        return Triple(jy, jm, jd)
    }

    fun openBazaarComment(context: Context) {
        val pkg = context.packageName
        val bazaarEditIntent = Intent(Intent.ACTION_EDIT, Uri.parse("bazaar://details?id=$pkg")).apply {
            setPackage("com.farsitel.bazaar")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            context.startActivity(bazaarEditIntent)
            return
        } catch (_: Exception) {
            // Try viewing details inside Bazaar below
        }
        val bazaarViewIntent = Intent(Intent.ACTION_VIEW, Uri.parse("bazaar://details?id=$pkg")).apply {
            setPackage("com.farsitel.bazaar")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            context.startActivity(bazaarViewIntent)
        } catch (_: ActivityNotFoundException) {
            openUrl(context, "https://cafebazaar.ir/app/$pkg")
        } catch (_: Exception) {
            openUrl(context, "https://cafebazaar.ir/app/$pkg")
        }
    }

    fun openUrl(context: Context, url: String) {
        try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (_: Exception) {
            Toast.makeText(context, context.getString(R.string.error_no_browser_app), Toast.LENGTH_SHORT).show()
        }
    }

    /**
     * Launches the user's email client with the support destination kept hidden from the UI text.
     */
    fun openHiddenSupportEmail(context: Context) {
        // Encoded as char array so raw address is never displayed visually on screen.
        val supportRecipient = String(
            charArrayOf(
                'g', 'm', 'n', 'a', 'r', 'c', 'i', 's',
                '@', 'g', 'm', 'a', 'i', 'l', '.', 'c', 'o', 'm'
            )
        )
        val subject = context.getString(R.string.app_name)
        val intent = Intent(Intent.ACTION_SENDTO).apply {
            data = Uri.parse("mailto:$supportRecipient")
            putExtra(Intent.EXTRA_SUBJECT, "پشتیبانی $subject")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            context.startActivity(Intent.createChooser(intent, context.getString(R.string.btn_contact_support)))
        } catch (_: Exception) {
            Toast.makeText(context, context.getString(R.string.error_no_email_app), Toast.LENGTH_SHORT).show()
        }
    }
}
