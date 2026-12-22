# Taka-pie (Kharachpati) — Phone-Only Firebase Setup Guide

Everything here can be done from a **phone browser** (no computer required).  
If `app/google-services.json` is **not** uploaded yet, GitHub Actions still builds the APK normally — Firebase login is simply skipped, and Biometric App Lock works offline right away.

---

## Important App Info

- **Package name / `applicationId`:** `com.aistudio.kharachpati.xzmqk`
- **Where to put Firebase config:** `app/google-services.json`
- **Build workflow:** GitHub → **Actions** → **Build APK** → **Run workflow**

> **Tip (Phone Browser):** On `console.firebase.google.com`, if any menu is cramped or hidden, tap your browser menu (`⋮`) and turn on **Desktop site** temporarily.

---

## Free vs Paid (Billing Plan)

| Feature | Plan Needed | Cost / Details |
| --- | --- | --- |
| **Biometric App Lock** (Fingerprint / Face / PIN) | None (works offline) | **Free** |
| **GitHub Actions APK builds** | GitHub Free | **Free** |
| **Firebase Project & Android App** | Spark plan | **Free** (no card needed) |
| **Google Sign-In** (Credential Manager) | Spark plan | **Free** up to 50,000 monthly active users |
| **Phone Auth with Test Phone Numbers** | Spark plan | **Free** (no SMS sent, uses your fixed 6-digit code) |
| **Phone Auth with Real SMS OTP** | **Blaze plan (pay-as-you-go)** | **Requires a billing card.** Since September 2024, Google requires Cloud Billing / Blaze for live SMS verification. SMS is charged per message depending on country (first 10 SMS/day are not billed; check current rates in Firebase Pricing). |

If you don't want to attach a billing card, you can still use **Google Sign-In for real users** and **test phone numbers for Phone OTP** completely free on the Spark plan.

---

## Step 1: Copy SHA-1 & SHA-256 from GitHub Actions

1. Open your repository on GitHub in your phone browser.
2. Tap **Actions** → **Build APK**.
3. Tap **Run workflow** → **Run workflow** and wait for it to finish.
4. Open the finished run:
   - Scroll to the **Summary** box at the bottom — you'll see **Signing Fingerprints (for Firebase)**.
   - Or open the **`apk`** job → expand **Print debug.keystore SHA-1 and SHA-256**.
5. Copy both values:
   - **SHA-1**
   - **SHA-256**

*(Keep `debug.keystore` committed in the repo so your fingerprints stay the same on every build.)*

---

## Step 2: Create a Firebase Project

1. Go to [https://console.firebase.google.com](https://console.firebase.google.com).
2. Sign in with your Google account.
3. Tap **Create a Firebase project** (or **Add project**).
4. Enter a name (for example: `taka-pie`) and tap **Continue**.
5. Google Analytics is optional — you can turn it **off** for a faster setup.
6. Tap **Create project** → wait a moment → tap **Continue**.

*(You are on the free **Spark** plan by default — no card required.)*

---

## Step 3: Add the Android App & Paste SHA-1 / SHA-256

1. On the Firebase project home page, tap the **Android icon** (`</>` is web — pick the Android robot icon).
2. Fill in the form carefully:
   - **Android package name:** `com.aistudio.kharachpati.xzmqk` *(must match exactly)*
   - **App nickname (optional):** `Kharachpati`
   - **Debug signing certificate SHA-1:** paste the **SHA-1** from Step 1
3. Tap **Register app**.
4. Tap **Download `google-services.json`**, then finish the wizard (**Next** → **Continue to console**).
5. Now add **SHA-256** too:
   - Tap the **gear icon** (top-left) → **Project settings**.
   - Scroll to **Your apps** → select your Android app (`com.aistudio.kharachpati.xzmqk`).
   - Tap **Add fingerprint**, paste your **SHA-256** from Step 1, and tap **Save**.

---

## Step 4: Enable Google Sign-In (Free)

1. Open the left menu (☰) → **Build** (or **Security**) → **Authentication** → **Get started**.
2. Open the **Sign-in method** tab.
3. Tap **Google** → toggle **Enable**.
4. Pick a **Support email** (your Gmail address).
5. Tap **Save**.

> **Important:** After enabling Google Sign-In and adding SHA-1/SHA-256, go back to **Project settings → Your apps** and **download `google-services.json` again**! That makes sure `default_web_client_id` is included inside the file (required for Google Credential Manager login).

---

## Step 5: Enable Phone Sign-In & Add Test Phone Numbers

1. Still in **Authentication → Sign-in method**, tap **Add new provider** → **Phone**.
2. Toggle **Enable**.
3. For **free testing without billing**, expand **Phone numbers for testing (optional)**:
   - Example phone number: `+8801700000001`
   - Example 6-digit verification code: `123456`
   - Tap **Add**.
4. Tap **Save**.

> **About real SMS OTP:** Real SMS messages to other phone numbers require upgrading to the **Blaze (pay-as-you-go)** plan under **Usage and billing → Modify plan**. Until then, only your test phone numbers will work for Phone login (no error on test numbers; real numbers will show a clear message telling you Blaze billing is required).

---

## Step 6: Upload `google-services.json` to `app/` on GitHub

1. Open your GitHub repository in your phone browser.
2. Tap the **`app`** folder (make sure you are **inside** `app/`, NOT the root folder!).
3. Tap **Add file** → **Upload files**.
4. Select the **newly downloaded** `google-services.json` (from Step 4).
   - Make sure the filename is **exact**: `google-services.json` (not `google-services (1).json`!).
5. Scroll down and tap **Commit changes**.

You should now see: `app/google-services.json` inside your repo.

---

## Step 7: Rebuild & Install the APK

1. Tap **Actions** → **Build APK**.
2. Tap **Run workflow** → **Run workflow**.
3. Wait for the green checkmark.
4. Open the workflow summary — verify it says:
   `Firebase config: Found (app/google-services.json)`.
5. Download the **`Kharachpati-APK`** artifact zip, unzip it on your phone, and install the APK.

---

## How Existing Local Data Is Protected

- Your money records stay stored locally in the app's existing database (`kharachpati_v4`). The data format, backup/restore, and PDF export are **unchanged**.
- On your **first sign-in**, your current local data is linked to that account without overwriting or deleting anything.
- **Sign out** never deletes your local data.
- **Biometric App Lock** can be turned on/off in **Profile → Settings → Biometric App Lock**. If your phone has no fingerprint, face, or PIN/pattern set up, the lock is automatically skipped with a message explaining why.

---

## Quick Troubleshooting

- **Google Sign-In says "missing Web Client ID":**
  Re-download `google-services.json` *after* enabling Google Sign-In in Firebase Console, then replace `app/google-services.json` on GitHub and rebuild.
- **Google Sign-In says "No account / SHA-1 not configured":**
  Double-check that both **SHA-1** and **SHA-256** from the GitHub Actions run log match what you pasted in Firebase **Project settings → Your apps**.
- **Phone OTP says "Blaze billing plan required":**
  Use a **test phone number** from Step 5 for free testing, or upgrade your Firebase project to the Blaze plan to send live SMS.
- **App Lock says no biometrics / PIN:**
  Go to Android **Settings → Security** and add a fingerprint, face unlock, or screen lock PIN/pattern.
- **Build fails with "No matching client found for package name":**
  Check that the package name in Firebase is exactly `com.aistudio.kharachpati.xzmqk` and the file is at `app/google-services.json`.
