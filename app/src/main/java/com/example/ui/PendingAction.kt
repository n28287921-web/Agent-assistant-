package com.example.ui

import android.net.Uri

sealed interface PendingAction {
    val title: String
    val warningNote: String

    data class ConfirmWhatsApp(
        val recipientName: String,
        val phoneNumber: String,
        val message: String,
        val mediaUri: Uri? = null,
        val useCloudApi: Boolean = false
    ) : PendingAction {
        override val title: String = "Confirm WhatsApp Message"
        override val warningNote: String =
            if (useCloudApi) "Will send via Official WhatsApp Cloud API on your Netlify backend."
            else "Will open WhatsApp with your drafted message for final dispatch."
    }

    data class ConfirmPhoneCall(
        val contactName: String,
        val phoneNumber: String
    ) : PendingAction {
        override val title: String = "Confirm Phone Call"
        override val warningNote: String = "Please confirm before placing an outgoing phone call."
    }

    data class ConfirmInstagramShare(
        val caption: String,
        val imageUri: Uri? = null,
        val useGraphApi: Boolean = false,
        val imagePublicUrl: String = ""
    ) : PendingAction {
        override val title: String = "Confirm Instagram Post"
        override val warningNote: String =
            if (useGraphApi) "Will publish via Official Instagram Graph API on your Netlify backend."
            else "Will open Instagram composer with your photo and caption."
    }

    data class ConfirmAccessibilityAction(
        val actionLabel: String,
        val description: String,
        val actionType: String, // GLOBAL_BACK, GLOBAL_HOME, GLOBAL_RECENTS, CLICK_TEXT
        val targetText: String = ""
    ) : PendingAction {
        override val title: String = "Confirm UI Automation"
        override val warningNote: String =
            "Accessibility automation executes only after your explicit approval."
    }

    data class ConfirmDashboardUpload(
        val summary: String,
        val payloadPreview: String
    ) : PendingAction {
        override val title: String = "Confirm HTTPS Dashboard Sync"
        override val warningNote: String =
            "Uploads device status, task summary, and notification titles to your Netlify HTTPS endpoint."
    }
}
