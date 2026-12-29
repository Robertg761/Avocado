# Avocado

A personal food and fitness journal for Android. Check your day at a glance, scan a barcode, and look back at your trends. Your journal lives on your phone. No account, ads or analytics.

[**Download for Android**](https://github.com/Robertg761/Avocado/releases) · [What’s new](CHANGELOG.md) · [Privacy](PRIVACY.md)

<p>
  <img src="docs/screenshots/today.png" width="32%" alt="Light dashboard with food, water, steps and a painted sunset">
  <img src="docs/screenshots/night.png" width="32%" alt="Dark dashboard with a moonlit landscape">
  <img src="docs/screenshots/appearance.png" width="32%" alt="Six color palettes and a custom color picker">
</p>

## Install the alpha

On Android 8.0 or newer, download the APK from the newest [release](https://github.com/Robertg761/Avocado/releases) and open it. If prompted, grant the app that opened the download permission to install it. No sign-in is required.

**Upgrading from Daystride?** Version `0.1.0-alpha.1` still carries the old name. Its updater only recognizes the old repository. Download the Avocado APK from [Releases](https://github.com/Robertg761/Avocado/releases) and install it over Daystride to keep your journal. Don’t uninstall Daystride first. Existing JSON backups still work.

For future versions, keep Avocado installed. Open **Settings → App updates** to check, download and confirm the update. **Include prereleases** is enabled for alpha updates. Use **Settings → Your data** to save a backup before changing phones or uninstalling.

## Features

- Calories, protein, carbs, fat and fiber across four meals. Search 7,793 foods offline, adjust portions, save favorites, or turn a meal into a recipe.
- UPC and EAN camera scanning, typed barcode lookup and manual nutrition labels.
- Daily steps from Health Connect, the phone’s step counter or a manual entry. A manual total overrides the device count for that day.
- Workouts, a timer, hydration, weight, sleep, mood, notes and a daily reminder.
- Interactive 7-, 30- and 90-day charts. Missing days are excluded from averages.
- Six palettes, a custom color picker with hex input and light, dark or system appearance.
- An optional home-screen widget with your calorie balance, steps, hydration and a barcode shortcut.
- JSON backup and restore, CSV export, screen privacy and GitHub updates.

<p>
  <img src="docs/screenshots/food.png" width="32%" alt="Meal-by-meal food diary">
  <img src="docs/screenshots/activity.png" width="32%" alt="Activity and wellbeing summary">
  <img src="docs/screenshots/dark-trends.png" width="32%" alt="Interactive 30-day step chart">
</p>

Screenshots show sample entries. A new journal starts empty.

## Nutrition setup

On first launch, the app offers to set up a [nutrition profile](docs/screenshots/profile.png). Existing users without a profile see the same prompt after updating. **Not now** skips setup for this session.

[Review the suggested targets](docs/screenshots/plan.png) and choose whether to use them or keep your current goals. Both options save your profile locally. Edit or remove it under **Settings → Nutrition profile**. Logging a workout or weigh-in never changes your goals automatically.

### How nutrition estimates work

[Health Canada’s adult energy equations](https://www.canada.ca/en/health-canada/services/food-nutrition/healthy-eating/dietary-reference-intakes/tables/equations-estimate-energy-requirement.html) estimate maintenance calories from age, sex, height, weight and usual activity. Workouts already count toward usual activity. **Calories left** compares food logged with the daily goal. It doesn’t measure your actual energy deficit.

Avocado’s optional **Lose** and **Gain** settings subtract or add 300 kcal per day. This is a fixed adjustment chosen by the app. [Individual energy needs can differ by hundreds of calories](https://www.nationalacademies.org/read/26818/chapter/9), so the estimate can’t guarantee a particular weight change. Review your trend over time and update your profile when your age, weight or routine changes.

Avocado checks the adjusted estimate against its 1,500–5,000 kcal range before rounding to the nearest 10. It skips weight-loss suggestions when the profile weight or optional goal weight corresponds to a BMI of 18.5 or lower, or when the goal weight has already been reached or passed. A conflicting weigh-in prompts a review. These checks leave saved goals intact. [BMI is only one part of a health assessment](https://www.canada.ca/en/health-canada/services/food-nutrition/healthy-eating/healthy-weights/canadian-guidelines-body-weight-classification-adults/quick-reference-tool-professionals.html).

Three options within the [adult macronutrient ranges](https://www.canada.ca/en/health-canada/services/food-nutrition/healthy-eating/dietary-reference-intakes/tables/reference-values-macronutrients.html) vary protein and carbs while keeping fat at 30% of calories. Avocado uses [4 kcal per gram of protein or carbs and 9 per gram of fat](https://www.nal.usda.gov/programs/fnic). Whole-gram rounding can make the totals differ slightly from the calorie target. Starter goals are examples. You can set calories and macros independently in **Goals and units**, which flags larger differences.

These estimates are starting points for adults 19 and older. During pregnancy, breastfeeding, eating disorder care or a medical diet, use goals from your care team.

## Getting started

- Set goals and units in **Settings → Goals and units**. Choose **Appearance** for a live theme preview.
- Tap the scanner at the top of **Today** or **Food**. If a product is missing, enter the nutrition label once and Avocado will remember it after you log it.
- Tap **Steps** to connect Health Connect or a phone step sensor. The phone sensor starts with a baseline and counts new activity. You can enter daily totals on any phone.
- Long-press an empty space on the Android home screen, open **Widgets** and choose **Avocado daily summary**. Screen privacy hides these totals.

## Build

Use JDK 17 and Android SDK 36. The minimum supported Android version is 8.0 (API 26).

```sh
./gradlew assembleDebug testDebugUnitTest lintDebug
python3 -m unittest discover -s scripts
./gradlew connectedDebugAndroidTest  # on a disposable emulator
```

The debug package is `app.daystride.debug`. Avocado keeps the original release package `app.daystride` so Android can upgrade existing installations in place. The release signing key is outside this repository. See [publishing and verification](docs/RELEASING.md) for version bumps, signed builds and upgrade tests.

## Privacy and data

[Read the privacy notes](PRIVACY.md). Starting goals are editable examples. Food entries and device measurements can be incomplete. Avocado is a personal journal and does not provide medical advice.

The offline library uses [USDA FoodData Central SR Legacy](https://fdc.nal.usda.gov/download-datasets/) from April 2018. The original CSV archive can be reprocessed with `python3 scripts/build_foods.py path/to/archive.zip`. Product information comes from [Open Food Facts contributors](https://world.openfoodfacts.org/data) under the Open Database License. Check the package before logging.

[Plus Jakarta Sans](docs/licenses/PlusJakartaSans-OFL.txt) and [Lucide](docs/licenses/Lucide.txt) are bundled with their license notices.
