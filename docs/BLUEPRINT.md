# MailBot — Email Cleanup Assistant: Complete Blueprint

---

## 1. Product Specification

### Vision
A privacy-first Android app that connects to your email, shows you exactly what's
cluttering your inbox, and helps you clean up safely — no surprises, no permanent
deletions without explicit consent.

### Target Users
- Anyone with 1,000+ emails feeling overwhelmed
- Users who subscribe to too many newsletters
- People who want to reclaim storage from large attachments
- Professionals who miss important emails buried under promotions

### Core Value Proposition
"See the mess. Clean it safely. Never lose anything."

### Assumptions Made
- Gmail is the primary provider (80%+ of Android users)
- Users prefer on-device processing; cloud LLM is opt-in for advanced features
- No existing backend infrastructure — we start client-side
- Users want guidance, not automation — every action requires explicit approval

### MVP Feature Set

| Feature | Description | Priority |
|---------|-------------|----------|
| Gmail OAuth | Connect Gmail account with minimal scopes | P0 |
| Email metadata sync | Fetch headers + metadata, not full bodies | P0 |
| Category tiles | Show counts for Promotions, Newsletters, Large, Receipts, etc. | P0 |
| Promotion cleanup | Bulk archive/trash promotions older than N days | P0 |
| Unsubscribe detection | Find List-Unsubscribe headers, suggest unsubscribe | P0 |
| Large attachment finder | Surface emails > 5MB | P0 |
| Review queue | Preview + confirm before any bulk action | P0 |
| Action log + undo | Every action is logged and reversible | P0 |
| Settings + disconnect | Clear toggles, disconnect account, clear data | P0 |
| Natural language search | "Newsletters from last year" → Gmail query | P1 |
| Draft reply suggestions | LLM-powered short reply drafts (opt-in) | P2 |
| Outlook support | Microsoft Graph integration | P2 |

---

## 2. Technical Design Document

### A. High-Level System Architecture

```
┌─────────────────────────────────────────────────────────┐
│                    ANDROID APP                          │
│                                                         │
│  ┌──────────┐  ┌──────────────┐  ┌──────────────────┐  │
│  │ Compose  │  │  ViewModels  │  │   WorkManager    │  │
│  │   UI     │←→│  + UseCases  │←→│  (Background     │  │
│  │ Screens  │  │              │  │   Sync Workers)  │  │
│  └──────────┘  └──────┬───────┘  └────────┬─────────┘  │
│                       │                    │            │
│  ┌────────────────────┴────────────────────┴─────────┐  │
│  │              Repository Layer                      │  │
│  │  EmailRepository | AuthRepository | ActionRepo    │  │
│  └───────┬────────────────┬──────────────────┬───────┘  │
│          │                │                  │          │
│  ┌───────┴───────┐ ┌─────┴──────┐ ┌────────┴────────┐ │
│  │  Room DB      │ │  Gmail API │ │ Rule-Based      │ │
│  │  (Metadata    │ │  (Retrofit)│ │ Classifier      │ │
│  │   + Actions)  │ │            │ │ (On-Device)     │ │
│  └───────────────┘ └─────┬──────┘ └─────────────────┘ │
│                          │                              │
│  ┌───────────────────────┴──────────────────────────┐  │
│  │  Secure Storage: EncryptedSharedPrefs + Keystore │  │
│  └──────────────────────────────────────────────────┘  │
└─────────────────────────┬───────────────────────────────┘
                          │ HTTPS
                          ▼
              ┌───────────────────────┐
              │   Gmail API Servers   │
              │   (googleapis.com)    │
              └───────────────────────┘

              ┌───────────────────────┐
              │  LLM Gateway (V2)    │  ← Added later
              │  Cloud Run / Firebase │
              │  Functions            │
              └───────────────────────┘
```

### B. Backend Strategy — Options & Recommendation

**Option A: Fully Client-Side (Recommended for MVP)**
- App talks directly to Gmail API using OAuth tokens
- Classification is 100% rule-based on-device
- No backend at all — zero server cost
- LLM features disabled until backend exists
- Tradeoff: Can't do LLM features, but MVP doesn't need them

**Option B: Minimal Backend — LLM Gateway Only (Recommended for V1)**
- App still talks directly to Gmail API
- A thin Cloud Run service acts as LLM proxy:
  - Receives redacted email snippets from app
  - Forwards to Claude API with system prompt
  - Returns classification / draft reply
  - Handles API key securely server-side
- Cost: ~$5-20/month on Cloud Run (scales to zero)
- Tradeoff: Best balance of privacy + functionality

**Option C: Full Backend (Not Recommended)**
- All email access goes through your server
- Server stores email metadata, runs classification
- More control but: higher cost, more privacy risk, more complexity
- Only needed if you want multi-device sync or a web app

**Recommendation:** Start with **Option A** for MVP. Add **Option B** when
implementing draft replies (P2 feature). Never go to Option C unless building
a web dashboard.

### C. Tech Stack

#### Android (Primary)
| Layer | Technology | Rationale |
|-------|-----------|-----------|
| UI | Jetpack Compose + Material 3 | Modern declarative UI, good theming |
| Navigation | Navigation Compose | Type-safe, single-activity |
| DI | Hilt | Standard for Android, lifecycle-aware |
| Database | Room | SQLite wrapper, compile-time query checks |
| Networking | Retrofit + OkHttp | Mature, interceptors for auth |
| Background | WorkManager | Reliable, respects battery |
| Auth | Google Identity Services | Official OAuth library |
| Security | EncryptedSharedPreferences | Wraps Android Keystore |
| Preferences | DataStore | Modern SharedPreferences replacement |
| Serialization | Kotlinx Serialization | Multiplatform-ready, compile-safe |
| Testing | JUnit5 + Turbine + Compose Test | Flows + Compose UI testing |

#### Future iOS (V2)
- SwiftUI for UI (maps well to Compose patterns)
- Swift Concurrency (async/await)
- Core Data or SwiftData for local storage
- Shared business logic via Kotlin Multiplatform (optional) or native Swift

#### Future Web (V2)
- React + TypeScript frontend
- Shared backend (Option B gateway) expanded to serve web
- OAuth handled server-side for web (authorization code flow)

### D. Data Flow Diagrams

#### OAuth Flow
```
User taps "Connect Gmail"
        │
        ▼
App launches Google Sign-In Intent
(scopes: gmail.modify, email, profile)
        │
        ▼
Google shows consent screen
"MailBot wants to: Read/modify your email"
        │
        ▼
User approves → Google returns authorization code
        │
        ▼
App exchanges code for access_token + refresh_token
(via Google's token endpoint)
        │
        ▼
Tokens encrypted and stored in EncryptedSharedPreferences
(backed by Android Keystore)
        │
        ▼
App fetches user profile (email, name)
Stores in AccountEntity → navigates to Home
```

#### Email Sync Flow
```
WorkManager triggers EmailSyncWorker
(periodic: every 15 min on WiFi, or manual trigger)
        │
        ▼
Worker reads last sync timestamp from DB
        │
        ▼
Calls GET /gmail/v1/users/me/messages
  ?q=after:{lastSyncEpoch}
  &maxResults=100
  &fields=messages(id)
        │
        ▼
For each batch of message IDs:
  Calls GET /gmail/v1/users/me/messages/{id}
    ?format=metadata
    &metadataHeaders=From,To,Subject,Date,
      List-Unsubscribe,Content-Type
    &fields=id,threadId,labelIds,sizeEstimate,
      snippet,payload(headers)
        │
        ▼
Parse headers → create EmailMetadataEntity
        │
        ▼
Run RuleBasedClassifier on each entity
  → assigns category + confidence
        │
        ▼
Upsert into Room DB
        │
        ▼
Update lastSyncAt timestamp
Worker completes → UI observes Room Flows
```

#### Classification Flow (On-Device vs Cloud)
```
New email metadata arrives
        │
        ▼
┌─── RuleBasedClassifier (always runs first) ───┐
│                                                 │
│  1. Has List-Unsubscribe header?                │
│     → NEWSLETTER (confidence: 0.95)             │
│                                                 │
│  2. Sender domain in known promotions list?     │
│     → PROMOTION (confidence: 0.90)              │
│                                                 │
│  3. Subject matches receipt patterns?            │
│     ("order confirmed", "receipt", "invoice")   │
│     → RECEIPT (confidence: 0.85)                │
│                                                 │
│  4. Gmail label is CATEGORY_SOCIAL?             │
│     → SOCIAL (confidence: 0.80)                 │
│                                                 │
│  5. Gmail label is CATEGORY_PROMOTIONS?         │
│     → PROMOTION (confidence: 0.80)              │
│                                                 │
│  6. From address in user's contacts?            │
│     → PERSONAL (confidence: 0.70)               │
│                                                 │
│  7. None matched → UNKNOWN (confidence: 0.0)    │
└─────────────────────┬───────────────────────────┘
                      │
            confidence >= 0.7?
           ╱                  ╲
         YES                   NO
          │                     │
    Use rule result      [V1+] Send to LLM:
    Store in DB          - Redact PII from subject
                         - Send snippet (first 100 chars)
                         - Prompt: "Classify this email"
                         - Store result + "classifiedBy=llm"
```

#### Bulk Action Flow (Dry-Run + Commit)
```
User taps "Promotions" tile → sees list
        │
        ▼
User taps "Clean up promotions older than 30 days"
        │
        ▼
App queries Room: SELECT * FROM emails
  WHERE category = 'PROMOTION'
  AND receivedAt < (now - 30 days)
  AND isStarred = false
        │
        ▼
DRY-RUN screen shows:
  "142 emails will be moved to trash"
  "Estimated space freed: 45 MB"
  [List of senders with counts]
  [Each email selectable/deselectable]
        │
        ▼
User reviews, deselects 3 senders
        │
        ▼
User taps "Move to Trash" (never "Delete")
        │
        ▼
App creates ActionLogEntity:
  type=TRASH, messageIds=[...], timestamp=now
        │
        ▼
For each message (batched, rate-limited):
  POST /gmail/v1/users/me/messages/{id}/trash
        │
        ▼
Update EmailMetadataEntity labels (add TRASH)
Show success: "139 emails moved to trash"
  [Undo button visible for 30 seconds]
  [Also available in Activity Log]
```

### E. Storage Plan

#### Stored Locally (Room DB)
- Email metadata: sender, subject, date, size, labels, snippet (first 200 chars)
- Category assignments and confidence scores
- Account info: email address, display name, provider
- Action log: what was done, when, to which message IDs
- User preferences: cleanup thresholds, enabled features

#### Stored Securely (EncryptedSharedPreferences)
- OAuth access token (short-lived)
- OAuth refresh token (long-lived)

#### NEVER Stored
- Full email bodies
- Attachment contents
- Raw email HTML
- Email body text in logs or analytics
- Tokens in plain SharedPreferences or Room DB

#### Token Storage Details
```
Android Keystore
    └── Master key (AES-256-GCM)
         └── Encrypts EncryptedSharedPreferences file
              ├── gmail_access_token = "ya29.xxx..."
              ├── gmail_refresh_token = "1//xxx..."
              ├── gmail_token_expiry = 1709123456
              └── outlook_access_token = "..." (V1)
```

### F. LLM Strategy

#### When to Use Rules vs LLM
| Scenario | Method | Rationale |
|----------|--------|-----------|
| Newsletter detection | Rules | List-Unsubscribe header is definitive |
| Promotion detection | Rules | Gmail labels + sender patterns are sufficient |
| Receipt detection | Rules | Subject keyword matching is 85%+ accurate |
| "Action required" detection | LLM | Requires understanding intent |
| Natural language search | LLM | Translating user query to Gmail search syntax |
| Draft reply suggestion | LLM | Creative text generation |
| Unknown classification | LLM | Fallback when rules have low confidence |

#### Prompting Patterns

**Classification prompt:**
```
You are an email classifier. Given the following email metadata,
classify it into exactly one category and explain why.

Subject: {redacted_subject}
From: {sender_domain_only}
Snippet: {first_100_chars_with_pii_redacted}
Has unsubscribe header: {yes/no}

Categories: PROMOTION, NEWSLETTER, RECEIPT, SOCIAL, WORK, PERSONAL, UPDATE, SPAM_LIKELY

Respond as JSON: {"category": "...", "confidence": 0.0-1.0, "reason": "..."}
```

**Draft reply prompt:**
```
Suggest a brief, polite reply to this email. Keep it under 3 sentences.
Do not include any personal information. The user will review and edit
before sending.

Subject: {subject}
From: {sender_name}
Summary: {user_provided_context}

Reply:
```

#### Redaction Approach
Before sending ANY data to the LLM:
1. Strip all email addresses → replace with `[email]`
2. Strip phone numbers → `[phone]`
3. Strip URLs → `[link]`
4. Strip names from subject (NER) → `[name]`
5. Only send sender DOMAIN, not full address
6. Only send first 100 chars of snippet, post-redaction
7. Show user exactly what will be sent ("Transparency modal")
8. Log what was sent in a "Sent to AI" section in Settings

#### Cost Control
- Cache LLM responses for identical sender+pattern combinations
- Batch classify: send up to 10 emails in one prompt
- User daily limit: 50 LLM classifications / 10 draft replies (free tier)
- On-device rules handle 80%+ of emails — LLM is only for edge cases

### G. Safety Rules

1. **Never permanently delete by default**
   - All "delete" actions move to Gmail Trash (auto-purges after 30 days)
   - Permanent deletion requires: Settings toggle ON + extra confirmation dialog
2. **Never touch starred or important emails**
   - Starred emails excluded from all bulk operations
   - Emails labeled IMPORTANT excluded unless user explicitly overrides
3. **Confirmation steps for destructive actions**
   - Dry-run preview → Review list → Confirm button → Execute
   - Every confirmation shows exact count and action
4. **Sender allowlist / denylist**
   - User can mark senders as "Never clean up" (allowlist)
   - User can mark senders as "Always suggest cleanup" (denylist)
5. **Undo everything**
   - All actions logged with message IDs
   - "Undo" button calls `untrash` or `modify` to restore
   - Activity Log shows full history
6. **No auto-send**
   - Draft replies are NEVER sent automatically
   - User must review, edit, and explicitly tap "Send" (which opens Gmail)
7. **Disconnect at any time**
   - Settings → "Disconnect Account" → revokes token + clears all local data
   - Clear confirmation: "This will remove all local data. Your emails on Gmail are untouched."

---

## 3. API Integration

### Gmail API

#### Required Scopes
```
https://www.googleapis.com/auth/gmail.modify    # Read + modify labels/trash
https://www.googleapis.com/auth/gmail.readonly   # Fallback if user denies modify
https://www.googleapis.com/auth/userinfo.email   # Get user email address
https://www.googleapis.com/auth/userinfo.profile # Get display name
```
Why `gmail.modify` instead of `gmail.full`?
- `modify` allows: read, label, archive, trash, untrash
- `modify` does NOT allow: permanent delete, send on behalf
- This is the principle of least privilege

#### Key Endpoints

**List messages:**
```
GET https://gmail.googleapis.com/gmail/v1/users/me/messages
  ?q=after:2024/01/01
  &maxResults=100
  &pageToken={nextPageToken}
Headers: Authorization: Bearer {access_token}
```

**Get message metadata:**
```
GET https://gmail.googleapis.com/gmail/v1/users/me/messages/{id}
  ?format=metadata
  &metadataHeaders=From&metadataHeaders=To
  &metadataHeaders=Subject&metadataHeaders=Date
  &metadataHeaders=List-Unsubscribe&metadataHeaders=Content-Type
```

**Modify labels (archive = remove INBOX):**
```
POST https://gmail.googleapis.com/gmail/v1/users/me/messages/{id}/modify
Body: { "removeLabelIds": ["INBOX"] }
```

**Move to trash:**
```
POST https://gmail.googleapis.com/gmail/v1/users/me/messages/{id}/trash
```

**Restore from trash:**
```
POST https://gmail.googleapis.com/gmail/v1/users/me/messages/{id}/untrash
```

**Batch modify (up to 1000 IDs):**
```
POST https://gmail.googleapis.com/gmail/v1/users/me/messages/batchModify
Body: {
  "ids": ["msg1", "msg2", ...],
  "addLabelIds": [],
  "removeLabelIds": ["INBOX"]
}
```

#### Rate Limits
- Per-user: 250 quota units per second
- messages.list = 5 units, messages.get = 5 units, messages.modify = 5 units
- Strategy: Use exponential backoff on 429 responses
- Batch operations where possible (batchModify)

#### Error Handling
| HTTP Status | Meaning | App Behavior |
|-------------|---------|--------------|
| 401 | Token expired | Refresh token, retry once |
| 403 | Scope insufficient | Prompt user to re-auth |
| 429 | Rate limited | Exponential backoff (1s, 2s, 4s, max 32s) |
| 500/503 | Server error | Retry with backoff, max 3 attempts |

### Microsoft Graph API (Placeholder for V1)

#### Scopes
```
Mail.ReadWrite
User.Read
```

#### Key Endpoints
```
GET https://graph.microsoft.com/v1.0/me/messages
GET https://graph.microsoft.com/v1.0/me/messages/{id}
PATCH https://graph.microsoft.com/v1.0/me/messages/{id}
POST https://graph.microsoft.com/v1.0/me/messages/{id}/move
  Body: { "destinationId": "deleteditems" }
```

Implementation deferred to V1. The Repository pattern abstracts the provider,
so adding Graph is a matter of implementing a new data source behind the same
interface.

---

## 4. Database Schema (Room Entities)

### EmailMetadataEntity
```kotlin
@Entity(
    tableName = "email_metadata",
    indices = [
        Index("accountId"),
        Index("category"),
        Index("receivedAt"),
        Index("from"),
        Index("sizeBytes")
    ]
)
data class EmailMetadataEntity(
    @PrimaryKey val id: String,           // Gmail message ID
    val accountId: String,                // FK to accounts
    val threadId: String,
    val from: String,                     // sender@example.com
    val fromName: String,                 // "John Doe"
    val to: String,
    val subject: String,
    val snippet: String,                  // first 200 chars
    val receivedAt: Long,                 // epoch millis
    val sizeBytes: Long,
    val hasAttachments: Boolean,
    val labelIds: String,                 // JSON: ["INBOX","UNREAD"]
    val isRead: Boolean,
    val isStarred: Boolean,
    val category: String,                 // "PROMOTION", "NEWSLETTER", etc.
    val categoryConfidence: Float,
    val classifiedBy: String,             // "rules" or "llm"
    val listUnsubscribe: String?,         // List-Unsubscribe header value
    val isProtected: Boolean = false,     // user marked "never touch"
    val lastSyncedAt: Long
)
```

### AccountEntity
```kotlin
@Entity(tableName = "accounts")
data class AccountEntity(
    @PrimaryKey val id: String,
    val email: String,
    val provider: String,                 // "gmail" or "outlook"
    val displayName: String,
    val addedAt: Long,
    val lastSyncAt: Long
)
```

### ActionLogEntity
```kotlin
@Entity(
    tableName = "action_log",
    indices = [Index("accountId"), Index("performedAt")]
)
data class ActionLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val accountId: String,
    val actionType: String,               // "TRASH","ARCHIVE","LABEL_ADD","UNSUBSCRIBE"
    val messageIds: String,               // JSON array of message IDs
    val messageCount: Int,
    val description: String,              // "Trashed 142 promotions"
    val performedAt: Long,
    val isReverted: Boolean = false,
    val revertedAt: Long? = null
)
```

### Queries (EmailDao)
```sql
-- Category counts for home screen tiles
SELECT category, COUNT(*) as count, SUM(sizeBytes) as totalSize
FROM email_metadata
WHERE accountId = :accountId AND isProtected = 0
GROUP BY category

-- Promotions older than N days
SELECT * FROM email_metadata
WHERE category = 'PROMOTION'
  AND receivedAt < :cutoffMillis
  AND isStarred = 0
  AND isProtected = 0
ORDER BY receivedAt ASC

-- Large emails
SELECT * FROM email_metadata
WHERE sizeBytes > :minBytes
  AND isStarred = 0
  AND isProtected = 0
ORDER BY sizeBytes DESC

-- Top senders
SELECT `from`, COUNT(*) as count
FROM email_metadata
WHERE accountId = :accountId
GROUP BY `from`
ORDER BY count DESC
LIMIT 20

-- Recent action log
SELECT * FROM action_log
WHERE accountId = :accountId
ORDER BY performedAt DESC
LIMIT 50
```

---

## 5. Code Skeleton

See the source files in `app/src/main/java/com/example/mailbot/`.
Key files and their purposes:

| File | Purpose |
|------|---------|
| `MailBotApp.kt` | Application class with Hilt setup |
| `MainActivity.kt` | Single activity, hosts Compose navigation |
| `auth/GoogleAuthManager.kt` | OAuth sign-in + token management |
| `classification/RuleBasedClassifier.kt` | On-device email categorization |
| `data/local/entity/*.kt` | Room entities (3 tables) |
| `data/local/dao/*.kt` | Room DAOs with Flow queries |
| `data/local/MailBotDatabase.kt` | Room database definition |
| `data/remote/gmail/GmailApi.kt` | Retrofit interface for Gmail API |
| `data/repository/EmailRepository.kt` | Single source of truth for email data |
| `data/repository/AuthRepository.kt` | Auth state management |
| `di/AppModule.kt` | Hilt module for singletons |
| `di/DatabaseModule.kt` | Hilt module for Room + DAOs |
| `domain/model/EmailCategory.kt` | Category enum |
| `domain/model/CleanupAction.kt` | Action sealed class |
| `worker/EmailSyncWorker.kt` | WorkManager periodic sync |
| `ui/navigation/MailBotNavGraph.kt` | Navigation graph |
| `ui/screens/onboarding/OnboardingScreen.kt` | Welcome + connect account |
| `ui/screens/home/HomeScreen.kt` | Dashboard with category tiles |
| `ui/screens/home/HomeViewModel.kt` | Home screen state management |
| `ui/screens/review/ReviewQueueScreen.kt` | Dry-run preview + confirm |
| `ui/screens/review/ReviewQueueViewModel.kt` | Review queue logic |
| `ui/screens/settings/SettingsScreen.kt` | Preferences + disconnect |

---

## 6. Phased Roadmap

### Phase 0 — Foundation (Week 1-2)
- [x] Android Studio project setup (Compose + Material 3)
- [ ] Add Hilt, Room, WorkManager, Retrofit, Navigation dependencies
- [ ] Set up Hilt application + modules
- [ ] Create Room database with 3 entities
- [ ] Implement Google OAuth sign-in
- [ ] Basic navigation: Onboarding → Home → Settings
- [ ] EncryptedSharedPreferences for token storage

### Phase 1 — MVP: Android + Gmail (Week 3-6)
- [ ] EmailSyncWorker: periodic metadata fetch from Gmail API
- [ ] RuleBasedClassifier: newsletter, promotion, receipt, social detection
- [ ] Home screen: category tiles with counts + total size
- [ ] "Promotions" cleanup flow: filter → dry-run → confirm → execute
- [ ] "Newsletters" cleanup flow with unsubscribe detection
- [ ] "Large emails" finder (> 5MB, > 10MB thresholds)
- [ ] Review Queue screen: preview actions, select/deselect emails
- [ ] Action Log: timeline of all actions taken
- [ ] Undo: restore trashed emails
- [ ] Settings: sync frequency, cleanup thresholds, disconnect account
- [ ] Error handling: token refresh, rate limiting, offline queue
- [ ] Basic unit tests for classifier + repository

### Phase 2 — V1: Polish + Outlook (Week 7-10)
- [ ] Microsoft Graph API integration (OAuth + message fetch)
- [ ] Provider abstraction: EmailProvider interface
- [ ] Improved classification: sender database, pattern learning
- [ ] "Unanswered important" detection (sent-to analysis)
- [ ] "People you talk to most" analytics tile
- [ ] Natural language search → Gmail query translation (local rules)
- [ ] Sender allowlist / denylist management UI
- [ ] Onboarding improvements: scope explanations, animated walkthrough
- [ ] Integration tests: API error scenarios, token refresh

### Phase 3 — V2: LLM + Multi-platform (Week 11-16)
- [ ] Deploy LLM gateway on Cloud Run (Kotlin/Ktor or Node.js)
- [ ] PII redaction pipeline (client-side)
- [ ] "What was sent to AI" transparency screen
- [ ] LLM-enhanced classification for low-confidence emails
- [ ] Draft reply suggestions (opt-in, behind toggle)
- [ ] iOS app (SwiftUI) — either native or KMP shared logic
- [ ] Web dashboard (React) — read-only view of cleanup stats
- [ ] Shared backend for multi-device sync (optional)

---

## 7. Testing Plan

### Unit Tests
| Test Suite | What It Covers | Key Cases |
|-----------|----------------|-----------|
| `RuleBasedClassifierTest` | Email categorization | Newsletter with List-Unsubscribe; promotion sender patterns; receipt subject patterns; unknown emails return UNKNOWN |
| `EmailRepositoryTest` | Sync + storage logic | Upsert deduplication; category updates; protected email exclusion |
| `QueryBuilderTest` | NL search → Gmail query | "newsletters from last year" → `category:promotions after:2025/01/01 before:2026/01/01`; "large emails" → `larger:5M` |
| `RedactionUtilTest` | PII stripping | Email addresses redacted; phone numbers stripped; URLs removed; names replaced |
| `ActionLogTest` | Logging + revert | Actions logged with correct IDs; revert marks isReverted=true |

### Integration Tests
| Test | What It Covers |
|------|----------------|
| OAuth token refresh | Mock 401 → verify refresh → verify retry succeeds |
| Gmail rate limiting | Mock 429 → verify exponential backoff → verify eventual success |
| WorkManager scheduling | Verify worker runs on schedule, handles failures |
| Room migrations | Verify schema upgrades preserve data |
| Full sync cycle | Mock Gmail API → sync → verify Room data → verify UI state |

### UI Tests (Compose)
| Test | What It Covers |
|------|----------------|
| Onboarding flow | Connect button visible → tap → auth launched |
| Home screen tiles | Tiles show correct counts from mock data |
| Review queue | Dry-run list renders → deselect works → confirm triggers action |
| Undo action | After bulk trash → undo button → emails restored |
| Settings | Toggle states persist; disconnect clears data |

### Manual QA Checklist
- [ ] Fresh install → onboarding → connect Gmail → home populated
- [ ] Bulk archive 10 promotions → verify in Gmail web → undo → verify restored
- [ ] Disconnect account → verify all local data cleared
- [ ] Airplane mode → app shows cached data → queue actions → reconnect → actions execute
- [ ] Revoke access in Google Account settings → app handles gracefully

---

## Appendix: UX/UI Plan

### Screen List

#### 1. Onboarding Screen
```
┌──────────────────────────────┐
│                              │
│       [MailBot Logo]         │
│                              │
│   Clean up your inbox,       │
│   safely and privately.      │
│                              │
│   ┌────────────────────────┐ │
│   │  Connect Gmail         │ │
│   │  (recommended)         │ │
│   └────────────────────────┘ │
│                              │
│   ┌────────────────────────┐ │
│   │  Connect Outlook       │ │
│   │  (coming soon)         │ │
│   └────────────────────────┘ │
│                              │
│   What we can access:        │
│   ✓ Read email headers       │
│   ✓ Move to trash/archive    │
│   ✗ Send emails as you       │
│   ✗ Permanently delete       │
│                              │
│   Your emails stay on your   │
│   device. We never upload    │
│   email content to our       │
│   servers.                   │
│                              │
└──────────────────────────────┘
```

#### 2. Home Screen (Dashboard)
```
┌──────────────────────────────┐
│ MailBot        [user@g.co ▼] │
│──────────────────────────────│
│ Last synced: 2 min ago   [↻] │
│                              │
│ ┌────────────┐┌────────────┐ │
│ │ Promotions ││ Newsletters│ │
│ │   1,247    ││    342     │ │
│ │  2.1 GB    ││  180 MB    │ │
│ │ [Clean up] ││ [Clean up] │ │
│ └────────────┘└────────────┘ │
│ ┌────────────┐┌────────────┐ │
│ │ Large      ││ Receipts   │ │
│ │ Emails     ││ & Bills    │ │
│ │    89      ││    156     │ │
│ │  4.3 GB    ││   45 MB    │ │
│ │ [Review]   ││ [Review]   │ │
│ └────────────┘└────────────┘ │
│ ┌────────────┐┌────────────┐ │
│ │ Unanswered ││ Top        │ │
│ │ Important  ││ Contacts   │ │
│ │    12      ││   [View]   │ │
│ │ [Review]   ││            │ │
│ └────────────┘└────────────┘ │
│                              │
│ ──────────────────────────── │
│ [🏠 Home] [📋 Log] [⚙ Set] │
└──────────────────────────────┘
```

#### 3. Review Queue Screen
```
┌──────────────────────────────┐
│ ← Clean Up Promotions       │
│──────────────────────────────│
│ 142 emails older than 30 days│
│ ~45 MB will be freed         │
│                              │
│ Action: Move to Trash        │
│ (recoverable for 30 days)    │
│                              │
│ ┌──────────────────────────┐ │
│ │ ☑ Amazon (34 emails)     │ │
│ │ ☑ LinkedIn (28 emails)   │ │
│ │ ☑ Uber (19 emails)       │ │
│ │ ☐ BankAlerts (8 emails)  │ │
│ │   ↑ user deselected this │ │
│ │ ☑ RetailStore (53 emails)│ │
│ └──────────────────────────┘ │
│                              │
│ Selected: 134 / 142 emails   │
│                              │
│ ┌────────────────────────┐   │
│ │   Move 134 to Trash    │   │
│ └────────────────────────┘   │
│                              │
│ You can undo this from the   │
│ Activity Log anytime.        │
└──────────────────────────────┘
```

#### 4. Activity Log Screen
```
┌──────────────────────────────┐
│ ← Activity Log               │
│──────────────────────────────│
│                              │
│ Today                        │
│ ┌──────────────────────────┐ │
│ │ Trashed 134 promotions   │ │
│ │ 2:30 PM          [Undo]  │ │
│ └──────────────────────────┘ │
│ ┌──────────────────────────┐ │
│ │ Archived 28 newsletters  │ │
│ │ 1:15 PM          [Undo]  │ │
│ └──────────────────────────┘ │
│                              │
│ Yesterday                    │
│ ┌──────────────────────────┐ │
│ │ Trashed 89 promotions    │ │
│ │ 4:00 PM        [Reverted]│ │
│ └──────────────────────────┘ │
│                              │
└──────────────────────────────┘
```

#### 5. Settings Screen
```
┌──────────────────────────────┐
│ ← Settings                   │
│──────────────────────────────│
│                              │
│ ACCOUNT                      │
│ user@gmail.com    [Disconnect│
│                              │
│ SYNC                         │
│ Auto-sync         [  ON  ]   │
│ Sync frequency    [15 min ▼] │
│ Wi-Fi only        [  ON  ]   │
│                              │
│ CLEANUP DEFAULTS             │
│ Promotion age     [30 days▼] │
│ Large email size  [5 MB   ▼] │
│                              │
│ SAFETY                       │
│ Protect starred   [  ON  ]   │
│ Protect important [  ON  ]   │
│ Allow permanent   [  OFF ]   │
│   delete                     │
│                              │
│ AI FEATURES                  │
│ Draft suggestions [  OFF ]   │
│ AI classification [  OFF ]   │
│ [View what was sent to AI]   │
│                              │
│ ABOUT                        │
│ Privacy Policy               │
│ Version 1.0.0                │
│                              │
└──────────────────────────────┘
```

### Copy Text for Permissions & Confirmations

**Scope explanation (Onboarding):**
> "MailBot needs permission to read your email headers (who sent it, the
> subject, and when) and to move emails to trash or archive. We **cannot**
> send emails as you or permanently delete anything."

**Before cleanup:**
> "Ready to clean up? Here's exactly what will happen:
> **134 promotional emails** will be moved to your Gmail Trash.
> They'll stay in Trash for 30 days before Gmail removes them.
> You can undo this anytime from the Activity Log."

**After cleanup:**
> "Done! 134 emails moved to trash.
> [Undo] — restore all 134 emails to your inbox"

**Disconnect confirmation:**
> "Disconnect your Gmail account?
> This will: Remove all local email data from this app.
> This will NOT: Delete any emails from your Gmail account.
> Your Gmail is completely untouched."

**AI feature opt-in:**
> "Turn on AI suggestions?
> When enabled, we'll send **only** email subjects and short snippets
> (with personal info removed) to our AI service to suggest replies.
> You can see exactly what was sent in Settings → 'View what was sent to AI'.
> We never send full email contents."
