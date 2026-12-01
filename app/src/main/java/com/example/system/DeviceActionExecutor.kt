package com.example.system

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import java.io.File
import java.net.URLEncoder

private const val TAG = "DeviceActionExecutor"

data class ContactMatch(
    val name: String,
    val phoneNumber: String
)

data class InstalledAppInfo(
    val label: String,
    val packageName: String
)

object DeviceActionExecutor {

    private val wellKnownPackages = mapOf(
        "whatsapp" to "com.whatsapp",
        "whatsapp business" to "com.whatsapp.w4b",
        "instagram" to "com.instagram.android",
        "insta" to "com.instagram.android",
        "youtube" to "com.google.android.youtube",
        "maps" to "com.google.android.apps.maps",
        "google maps" to "com.google.android.apps.maps",
        "chrome" to "com.android.chrome",
        "gmail" to "com.google.android.gm",
        "calendar" to "com.google.android.calendar",
        "clock" to "com.google.android.deskclock",
        "spotify" to "com.spotify.music"
    )

    fun createCameraPhotoUri(context: Context): Uri {
        val photoFile = File(context.cacheDir, "agent_capture_${System.currentTimeMillis()}.jpg")
        return FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            photoFile
        )
    }

    fun getLaunchableApps(context: Context): List<InstalledAppInfo> {
        val pm = context.packageManager
        val mainIntent = Intent(Intent.ACTION_MAIN, null).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val resolveInfos = pm.queryIntentActivities(mainIntent, 0)
        return resolveInfos
            .map { info ->
                InstalledAppInfo(
                    label = info.loadLabel(pm).toString(),
                    packageName = info.activityInfo.packageName
                )
            }
            .distinctBy { it.packageName }
            .sortedBy { it.label.lowercase() }
    }

    fun launchAppByName(context: Context, appQuery: String): Result<String> {
        val cleanQuery = appQuery.trim().lowercase()
        if (cleanQuery.isEmpty()) {
            return Result.failure(IllegalArgumentException("No app name specified."))
        }
        val pm = context.packageManager

        // 1. Check well-known alias map first
        wellKnownPackages[cleanQuery]?.let { pkg ->
            pm.getLaunchIntentForPackage(pkg)?.let { launchIntent ->
                launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(launchIntent)
                return Result.success("Launched $appQuery ($pkg)")
            }
        }

        // 2. Fuzzy match across queryable launcher apps
        val apps = getLaunchableApps(context)
        val matched = apps.firstOrNull { it.label.lowercase() == cleanQuery }
            ?: apps.firstOrNull { it.label.lowercase().contains(cleanQuery) }
            ?: apps.firstOrNull { it.packageName.lowercase().contains(cleanQuery) }

        if (matched != null) {
            val intent = pm.getLaunchIntentForPackage(matched.packageName)
            if (intent != null) {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(intent)
                return Result.success("Launched ${matched.label}")
            }
        }

        return Result.failure(IllegalStateException("App \"$appQuery\" is not installed or unavailable."))
    }

    fun searchContacts(context: Context, query: String): List<ContactMatch> {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            return emptyList()
        }

        val matches = mutableListOf<ContactMatch>()
        val cleanQuery = query.trim()
        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
            ContactsContract.CommonDataKinds.Phone.NUMBER
        )

        val selection = if (cleanQuery.isNotBlank()) {
            "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} LIKE ?"
        } else null
        val selectionArgs = if (cleanQuery.isNotBlank()) arrayOf("%$cleanQuery%") else null

        runCatching {
            context.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                projection,
                selection,
                selectionArgs,
                "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} ASC"
            )?.use { cursor ->
                val nameIdx = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                val numIdx = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.NUMBER)
                while (cursor.moveToNext() && matches.size < 25) {
                    val name = cursor.getString(nameIdx).orEmpty().trim()
                    val num = cursor.getString(numIdx).orEmpty().trim()
                    if (name.isNotBlank() && num.isNotBlank()) {
                        matches.add(ContactMatch(name, num))
                    }
                }
            }
        }.onFailure { Log.e(TAG, "Contacts query failed", it) }

        return matches.distinctBy { "${it.name}|${it.phoneNumber.filter { c -> c.isDigit() }}" }
    }

    fun placeConfirmedPhoneCall(context: Context, phoneNumber: String): Result<String> {
        val cleanNumber = phoneNumber.filter { it.isDigit() || it == '+' }
        if (cleanNumber.isBlank()) {
            return Result.failure(IllegalArgumentException("Invalid phone number."))
        }
        val hasCallPerm = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CALL_PHONE
        ) == PackageManager.PERMISSION_GRANTED

        val action = if (hasCallPerm) Intent.ACTION_CALL else Intent.ACTION_DIAL
        val intent = Intent(action, Uri.parse("tel:$cleanNumber")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(intent)
            if (hasCallPerm) "Calling $cleanNumber" else "Opened dialer for $cleanNumber"
        }
    }

    fun launchWhatsAppConfirmed(
        context: Context,
        phoneNumber: String,
        message: String,
        mediaUri: Uri? = null
    ): Result<String> {
        return runCatching {
            if (mediaUri != null) {
                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "image/*"
                    putExtra(Intent.EXTRA_STREAM, mediaUri)
                    putExtra(Intent.EXTRA_TEXT, message)
                    setPackage("com.whatsapp")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(sendIntent)
                "Opened WhatsApp share with photo"
            } else {
                val digits = phoneNumber.filter { it.isDigit() }
                val encodedText = URLEncoder.encode(message, "UTF-8")
                val url = if (digits.isNotBlank()) {
                    "https://wa.me/$digits?text=$encodedText"
                } else {
                    "https://wa.me/?text=$encodedText"
                }
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
                "Opened official WhatsApp link"
            }
        }
    }

    fun launchInstagramShareConfirmed(
        context: Context,
        caption: String,
        imageUri: Uri?
    ): Result<String> {
        return runCatching {
            if (imageUri != null) {
                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "image/*"
                    putExtra(Intent.EXTRA_STREAM, imageUri)
                    putExtra(Intent.EXTRA_TEXT, caption)
                    setPackage("com.instagram.android")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                if (shareIntent.resolveActivity(context.packageManager) != null) {
                    context.startActivity(shareIntent)
                    "Opened Instagram share composer"
                } else {
                    val chooser = Intent.createChooser(
                        Intent(Intent.ACTION_SEND).apply {
                            type = "image/*"
                            putExtra(Intent.EXTRA_STREAM, imageUri)
                            putExtra(Intent.EXTRA_TEXT, caption)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        },
                        "Share photo"
                    ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
                    context.startActivity(chooser)
                    "Opened system share sheet (Instagram not installed)"
                }
            } else {
                val igIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.instagram.com/")).apply {
                    setPackage("com.instagram.android")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                if (igIntent.resolveActivity(context.packageManager) != null) {
                    context.startActivity(igIntent)
                } else {
                    context.startActivity(
                        Intent(Intent.ACTION_VIEW, Uri.parse("https://www.instagram.com/")).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                    )
                }
                "Opened Instagram"
            }
        }
    }
}
