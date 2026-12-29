# Avocado privacy

Avocado stores your journal and preferences in private app storage on your Android device. It has no account system, analytics, ads or hosted health database. Android cloud backup and device-transfer backup are disabled for the journal.

## What leaves the phone

- **Barcode lookup.** Camera frames are decoded locally. When looking up a product that isn't saved locally, Avocado requests that barcode from [Open Food Facts](https://world.openfoodfacts.org/privacy). This can reveal the product being looked up.
- **App updates.** Avocado checks [GitHub Releases](https://github.com/Robertg761/Avocado/releases) on launch, normally at most once a day, and when you request a check. You can turn off automatic checks under **Settings → App updates**. Downloads and installation require your action. [GitHub privacy statement](https://docs.github.com/en/site-policy/privacy-policies/github-general-privacy-statement).
- **Exports.** Only you choose an export location. A cloud storage provider selected in Android’s file picker can receive a copy. Backup and CSV files are unencrypted. Keep them private.

Network services receive normal connection details such as the device IP address, app version and requested resource. Avocado never sends the journal to GitHub or Open Food Facts.

## Optional device access

- **Camera** scans package barcodes. You can type a code without granting camera access.
- **Health Connect** allows read-only access to step counts. Avocado requests daily aggregates over the most recent 30 days while the app is visible. It stores the resulting totals locally. It never writes to Health Connect. You can revoke access in Health Connect.
- **Physical activity** enables the phone’s step sensor. An optional foreground service counts new steps until stopped. Avocado does not request location.
- **Notifications** show an optional check-in reminder and the phone sensor’s service status.
- **Home-screen widget** shows the calorie balance, daily steps and water intake in your launcher if you add it. Screen privacy hides these values. The widget reads local totals and does not fetch new health data.
- **Install unknown apps** allows Android’s package installer to handle signed updates you request from this repository.

## Nutrition profile

The optional profile stores your age, sex used for the estimate, height, weight, measurement units, usual activity level, weight goal and macro preference. The app calculates suggested goals on the device. A JSON backup includes the saved profile. A CSV export contains journal records and step totals only.

If notifications are already allowed and this device has no profile, an update can show an invitation to set one up. The invitation contains no measurements or goals.

## Your controls

Use **Settings → Nutrition profile** to edit or remove the profile while keeping your goals and journal entries.

Use **Settings → Your data** to export, back up, restore or erase your local journal. Disabling tracking leaves prior journal entries intact. Uninstalling clears app storage. Your exports and data in Health Connect are managed separately.

Use **Settings → Screen privacy** to block screenshots, obscure the app in Recents and hide widget totals. Your device’s lock protects access to the phone. Do not post your health records or backup files to public issues.
