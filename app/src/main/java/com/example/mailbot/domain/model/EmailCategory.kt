package com.example.mailbot.domain.model

enum class EmailCategory(val displayName: String, val description: String) {
    PROMOTION("Promotions", "Marketing emails, deals, offers"),
    NEWSLETTER("Newsletters", "Recurring subscription emails"),
    SOCIAL("Social", "Social network notifications"),
    RECEIPT("Receipts & Bills", "Order confirmations, invoices, payment receipts"),
    UPDATE("Updates", "Account alerts, shipping, status updates"),
    PERSONAL("Personal", "Emails from known contacts"),
    WORK("Work", "Professional / business communication"),
    SPAM_LIKELY("Likely Spam", "Suspicious or unwanted emails"),
    UNKNOWN("Uncategorized", "Not yet classified");

    companion object {
        fun fromString(value: String): EmailCategory =
            entries.find { it.name == value } ?: UNKNOWN
    }
}
