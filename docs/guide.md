# MacroFitt 1.2.1

A manual calorie and macro diary for Android 8.0 or newer. MacroFitt starts empty and needs no account, internet permission or food catalogue.

[MacroFitt](../README.md) · [Changes in 1.2.1](../CHANGELOG.md)

## Updating from OpenFuel

MacroFitt is the new name for OpenFuel. The app keeps your diary, goals and local preferences when you update in place.

1. Save **Settings → Export backup** somewhere off the phone. JSON excludes photos. If you have progress photos, use **Backup centre** to also export and verify a portable archive with photos. Keep your originals and any archive password.
2. Install **MacroFitt-1.2.1.apk** over the existing app. Keep the installed app and its storage intact if Android reports a signature or version conflict. Check the Settings footer for 1.2.1.
3. Check your diary, goals and photo dates. The first ordinary save of an older diary keeps a private snapshot of its original contents. Save a fresh off-device backup after checking the update.
4. Version 1.2.1 reads diary formats 1–6 and writes format 6. Keep your original pre-update export. Version 1.1.1 cannot read format 6. An older installer alone cannot recover the diary. If recovery is needed, preview a verified backup in a compatible version before accepting replacement.

## Using MacroFitt 1.2.1

### Diary and controls

- Swipe the week strip left or right to move seven days. Swipe elsewhere on the diary to change one day. Tap a date to select it. Tap a meal to expand or collapse entries.
- Under **Settings → Personalize**, choose Ring, Bar or Minimal for the calorie card. Percentages and remaining grams appear with macro targets in detailed mode. Tap a macro for more detail. Tap the calorie number or its lower caption to edit goals.
- Drag a section’s grip up or down or use its arrows. Turn on **Daily summary** to see calories, macros, water, weight and the number of supplements taken together. **Reduce motion** shortens the diary and switch transitions. Minimal mode still hides optional dashboard sections.
- A new switch design uses a single short animation. Nutrition settings render visible rows on demand. Large diaries use a per-day index and the food picker matches recent foods against indexed saved foods.

### Gym and supplements

- In **Settings → Gym & tracking**, choose any combination of meal times, workout tags, protein by meal, caffeine and supplements. Press **Save tracking**. Each starts off. You can also add optional water and weight goals. These two goals apply across your report history.
- Quick add and the food editor support optional timestamps and pre-workout or post-workout tags. New entries for today start at the current time when enabled. Change or clear the time as needed. Earlier entries retain their original data. Log caffeine in mg using the optional field. Micronutrients retain their separate master switch in **Nutrition**.
- In **Supplements** or **Manage** on the diary card, pick the schedule’s starting date, add a name, quantity, unit and one or more times. Enable notifications if desired. Open **Daily** to mark each serving taken or undo it. A missed time before today appears in **History**. The history window covers 30 days through the selected date. Choose an earlier date to review older weeks.
- **Inventory** is optional. Enter your stock and low-stock threshold in the same unit as the serving. Marking a serving taken subtracts that amount from estimated inventory. Use **Schedule → Set stock** after a refill. To change a schedule, end it and add a new one. Turning the tracker off hides all its data and stops reminders. Re-enabling resumes existing schedules, including their date history.
- Supplement checkmarks do not duplicate kcal, macros or caffeine. Record nutritional content separately in a food. The app provides no dosing recommendations.
- In **Settings → Goal profiles**, apply a saved profile or assign a fitness phase to the diary date without changing targets. Phase labels remain in effect up to the next phase marker. Use **End phase** to stop the current phase. Previous diaries have no phase labels until you add them.

### Advanced analytics

Tap **Analytics** in the bottom bar. You can also open **Settings → Advanced analytics**. The first range ends on the selected diary date. Choose a preset or use the arrows to move one period at a time.

- **Compare** lets you edit both ranges, each up to 3,660 days. By default you compare against the previous period of equal length. Unequal periods use a dashed average line. Equal periods align by day number.
- Tap **Calories** or one of the small charts to change the reading. **Daily** shows individual records. For weight, **7d avg** includes the selected weigh-in and the preceding six calendar days, even across the left edge of the chart. Gaps stay empty. Period averages only include readings inside the range. **Target** shows your saved goal. Tap or drag on the chart to inspect a day, then choose **Open day** to check its diary.
- **What changed → Breakdown** shows the largest differences. Tap a meal to see which foods contributed. With no earlier readings, **Period summary** shows each meal and food as a share of the total. Each meal and food total uses the same divisor as the overall daily average in that period. An unlogged day is skipped. A skipped meal on a recorded day contributes zero. Totals may differ slightly after rounding.
- **All metrics** compares the recorded averages and day counts in one table. Switch between units and percentages. Percentages stay blank when the previous average is missing or zero. Tap a row to chart that metric.
- **Completed food days only** applies to food summaries, comparisons, breakdowns, detailed nutrition reports and summary exports. Water, body measurements and supplement history keep their own dates. Full diary exports keep all logs.
- **Reports** opens the full list of reports. **Logging** shows the heatmap. **Daily trends** opens the original daily charts and meal splits.
- **Calories and Macros** show how many days contribute. A macro average uses fully recorded days for that macro. Partial days show the known subtotal. Goal adherence counts completed food days with a positive target, using a tolerance of 10%. Cumulative calorie difference subtracts those goals from intake. This is a comparison with your targets. Weekly banking uses whole Monday–Sunday weeks when enabled. The stacked macro chart uses 4/4/9 energy values. Protein per kg uses only days with both readings.
- **Training** uses the day override or training schedule. Days with no classification are excluded. Timing tags are independent of day type.
- **Body** compares measurements, paired waist and weight dates and private photos in the selected range. The estimated goal date uses a fitted straight line through all weigh-ins for its weekly rate, projects from the last reading and needs five weigh-ins spanning at least two weeks with a trend toward the goal. It is an arithmetic estimate. The trailing average appears only on weigh-in dates.
- **Foods** shows named foods, meal timing, repeat meals and planning. Original energy is preserved for planned meals marked eaten in 1.1. Planned items still in the queue are included. Earlier eaten items lack a saved plan value.
- **Hydration**, **Supplements** and **Nutrients** summarize your enabled trackers. Nutrient averages include days with recorded amounts, including explicit zero. Select Caffeine for the timeline.
- **Phases** opens individual Cut, Maintenance and Bulk periods. Load a phase and choose **Export** for a CSV, PDF or PNG summary card. Photos are excluded from reports. Sharing a card opens the Android chooser.

### Backup centre

Open **Settings → Backup centre** for portable .ofb archives. Your previous **Export backup** button still creates a plain JSON diary file.

1. In **Export**, choose a destination. Include photos only if you want them in the archive. Password encryption defaults on. Keep your password safe. It cannot be recovered from the file. Write and verify the archive.
2. In **Schedule**, select Daily, Weekly or Monthly, choose a folder, set retention between 1 and 30 verified copies and choose protection options. Save and use **Run saved schedule now** for the first copy. Android determines when background work runs. A daily job checks whether another copy is due. Scheduling needs access to the selected folder and a saved diary. Keep notifications enabled for failure alerts. A scheduled password is protected locally by Android Keystore. Re-enter it when changing the schedule. Set the interval to Off and save to stop automatic backups.
3. **Restore** opens an .ofb file. Enter the password for an encrypted archive, then verify and preview. The app checks archive contents, parses diary data and validates photo dimensions before offering replacement. Accepting replaces diary data. Existing photo dates are kept, and missing dates are imported. Local snapshots keep diary data only. A failed import leaves the current diary in place. Use **Restore from file** for v1.0 and older JSON backups.
4. JSON files and reports are unencrypted. Keep them private. Do not rely on a single backup or a single phone. A folder provided by another app may use that app’s own sync settings.

## Features carried forward from 1.0

### Optional nutrients

Open **Settings → Nutrition**. **Micronutrient tracking** starts off. Turn it on, choose individual vitamins and minerals, enter any daily targets you want and tap **Save nutrition**. You can turn the master switch off again. Your selections, targets and earlier values remain in the diary, even when you edit an old food while those fields are hidden. The extra fields and report columns appear only for the nutrients you enable. Fibre, sugar and sodium have independent switches. Calories, protein, carbs and fat are always available.

Use the units printed beside each field. An empty extra field means unknown. Enter 0 for a measured zero. Totals reflect only what you enter. MacroFitt keeps the food library manual and supplies no suggested nutrient targets.

### Recipes and planning

- Add ingredients to **Foods** or log them once, then open **Foods → Recipes → Build a recipe**. Choose ingredients, quantities for the whole batch, portions made and a unit such as bowl. MacroFitt calculates the nutrition per portion. Use **Log recipe** to record any fraction. Past entries retain their values when a recipe changes.
- Use **Custom serving unit** for a food measured by slice, scoop or cup. You can duplicate a saved food from its editor or duplicate a recipe from its card.
- Open **Settings → Meal planner** or the planner below your diary. Choose a date and meal and save foods, recipes or presets. Plans stay separate from consumed calories. Tap **Eaten** on or after the planned date to move an item to that day’s diary.
- Under **Settings → Goal profiles**, save your current targets and schedule to Cut, Maintenance or Bulk. Apply one on a selected date. Optional **Calorie banking** deducts all logged food once and divides the current week’s balance across today and future unfinished dates. Past gaps stay visible and targets stay intact.

### Reports and progress

- In **Analytics → Reports → Month & year** or **Settings → Progress reports**, choose a month or year. Tap a month for the calendar and tap a date for the diary. The report includes logged-day averages, completion, frequent foods and a CSV with daily values and enabled nutrient columns.
- Weekly projections multiply the average of at least three completed food days by seven. The calorie and weight chart uses only dates with both values. An association between readings does not establish a cause.
- **Settings → Body journal** records measurements in cm and one optional photo per date. The photo is a separate private copy. It stays on this phone when you restore a diary. **JSON backups exclude photos.** In version 1.1 you can include them in a portable archive. Keep your originals. Clearing storage or uninstalling the app removes the local copies.
- **Settings → Personalize** includes saved colour themes and Minimal mode. Minimal mode shows the calorie and meal sections and hides other dashboard cards without changing your data.

### Phone features

- Open **Settings → Android & privacy**. You can add a daily totals widget or Quick add widget from here or through the launcher. Long-press the MacroFitt icon for quick actions on supported launchers.
- Set meal and water reminders individually. Allow notifications if prompted. Times follow the local clock and delivery can be delayed by Android power management.
- Enable **Biometrics or screen lock** on Android 11 or newer with a device lock configured. MacroFitt requests authentication when you return, hides widget totals and blocks screen capture while enabled. Keep your device lock configured. This feature does not encrypt exported files.
- Optional **Health Connect** weight import is available on supported Android 14+ phones. Choose the day and tap **Review weight**. Grant read access and confirm the latest available weight for that day. MacroFitt makes no background health requests and writes nothing back to Health Connect. Manual check-ins remain available.
- Lock, reminder, widget and appearance preferences stay on the device. The exported diary includes nutrient settings and logged values, recipes, plans, goal profiles, banking and body measurements. Protect the exported JSON and CSV files as private data.

## Earlier features included in 1.0

### Goals and weeks

- Tap the calorie card or **Settings → Daily goals**. The effective date is the selected diary date. Saving updates the plan from that day until the next dated change. Earlier targets stay intact. Open **Goal history** to review or remove a plan. Removing one lets the earlier plan apply again.
- Enable **Training and rest days**, select your usual training weekdays, and enter each set of targets. The active tab controls which values you edit. Both sets are saved. Target values are yours to choose.
- Tap the notebook beside the date to open **Day details**. Switch a single date between Schedule, Training and Rest. Add a note or, once the day has a food entry, mark the food log complete. Adding, editing or removing food reopens that day. Water and weight changes leave the status alone.
- Weeks run Monday through Sunday. A budget normally adds the seven daily calorie targets, including day overrides. If some days have no target, enter an optional weekly total to track that week. The latest plan effective by Sunday determines the weekly override. The budget includes all food logged for the week and never changes daily goals.
- In **Analytics → Reports → Weekly**, tap the Week A and Week B date cards to compare any two weeks. Daily averages use days with food entries. Consistency counts only days marked complete with a calorie target. A day counts as consistent if its calories are within 10% of its target. This is a display convention.
- The Week A donut shows the share of energy from entered protein, carbs and fat. It uses the same 4/4/9 calculation as the editor. Manual calorie overrides can differ. The daily list opens any date in Week A.

### Diary and food shortcuts

- When a calorie target exists, tap **Calories eaten** to switch to calories left or over. Tap the number or lower caption to edit goals. Tap a macro to see how many grams remain.
- In **Settings → Personalize**, turn on Food shortcuts, Weekly budget, Food streak or Daily notes. Separate macros and Separate weight move them out of the combined cards. Tap a section name to switch between compact and detailed views. Reorder sections with the arrows. Existing layouts keep their original sections by default.
- Personalize also includes a custom RGB colour picker with contrast adjustments, light and AMOLED modes, text size, density, water glass size and bottom tab order. The central add button stays fixed. Use Apply after entering a glass size.
- **Settings → Customize meals** changes the four meal names, icons and order. These labels appear throughout the diary and reports. The underlying meal IDs stay fixed.
- Tap a food shortcut to log its remembered portion to the selected meal. Favourites appear first, then foods you use often at that meal. Under Foods the bolt logs a favourite to the time-based meal shown. The plus opens the editor for changes. A matching portion already in that meal triggers a confirmation.
- The editor suggests foods by meal, has serving and gram shortcuts, and estimates calories while you type. Tap the pencil beside a meal preset to change its name, destination, ingredients and quantities. Old entries keep their saved values.

### Backup and recovery

MacroFitt saves a local snapshot on each diary write and keeps the latest snapshot for each of seven saved dates. Settings shows the last export and local snapshot times. Open **Local backups** and select a copy to review it. **Replace** confirms a full restore. MacroFitt keeps a separate copy before restoring and preserves an older diary on the first upgrade write. If a diary cannot be opened, the recovery screen offers local snapshots and exported JSON files.

All local copies disappear if app storage is cleared or MacroFitt is uninstalled. Use **Export backup** for a separate file before switching phones or clearing data. Format 6 diaries work with MacroFitt and OpenFuel 1.2.

## Analytics → Reports → Daily trends

- **Choose a period** of 7, 30 or 90 days ending on the selected diary date. Use the arrows to browse or choose **Calendar → End range here** to finish on another date. Exploring reports leaves the diary date alone until you open a day.
- **Compare daily averages** for calories, protein, carbs, fat, water and weight. The signed difference compares your average with the preceding period of the same length. Each average includes only logged days for that measure. An entered zero counts. A blank macro is unknown. Older numeric zeros stay recorded because their original input is unavailable. Empty water and weight fields are skipped.
- **Inspect a day** by tapping or dragging across the chart. Tap the date row that appears to open the diary. The goal line follows each date’s target, including training and rest days. The daily list below the chart links to each logged day.
- **Check the meal split.** Select calories or a macro to see the contribution from each meal. Each meal average uses the number of days with any food entry. Percentages use the selected nutrient total across the period.
- **Weight** shows each weigh-in and a trailing average of the measurements from that date and the preceding six days. The first few averages may include check-ins before the selected range. The change card uses the first and last weigh-ins inside the range.
- **Calendar** shows a circle on days with food and a square on days with water or weight. Select a date to preview it, then open the diary or end a report on that date. The streak counts consecutive food days up to today, including a run through yesterday if today is still empty. Future logs do not count toward streaks.
- **Export daily totals** from the download button in Daily trends. Choose a private destination for the CSV. Each date has one row with the entry count, calories, protein, carbs, fat, water and weight. Missing values stay blank. This report omits food names and cannot restore your diary. For a full backup use Settings.

## Faster logging

- Copying yesterday keeps foods and portions. Choose whether to bring along times and workout tags. A copy never inherits credit for a planned meal.

- **Quick add** beside Meals opens the four core fields and any enabled nutrient fields. Set the meal and enter your totals. The name defaults to Quick entry.
- **Day preview** shows your current and projected intake. It updates when you change portions, quantities or nutrients. Editing replaces the selected entry in the preview.
- **Stacked layers** beside Quick add opens multi-select. Choose saved or recent foods, then adjust each quantity on Review portions. Add them together or save them as a preset.
- **Overlapping squares** copies from the day before the selected diary date. Choose individual meals or the full day. A matching food, portion, meal and nutrient profile is skipped by default, one occurrence at a time. Turn off Skip matching entries to repeat them anyway. Water and weight aren’t copied.
- **Favourites** appear first when you star saved foods in Foods. Open a saved or recent food to start with the last portion logged for it. You can always change it.
- **Meal presets** keep a snapshot of each ingredient and its amount. Expand an existing meal and choose Save preset. Find it in Foods → Meal presets or use the stacked layers shortcut. Adjusting portions for one log leaves the preset unchanged.
- **Undo** is available for eight seconds after deleting an entry, saved food or preset, using Quick add, copying a day or adding a group. It expires on the next saved change or if you close the app.

## Personalize

Use **Settings → Personalize** or **Customize diary** below the diary.

- Select Lavender, Mint, Orange, Blue or Mono and optionally enable the pure black background. The preview shows totals for your selected day.
- Use the arrows to change section order and the switches to control visibility. Keep at least one section visible. Reset layout restores the three original sections in detailed mode and hides optional sections.
- Haptics use the phone’s touch feedback settings. Disable them inside MacroFitt to turn off MacroFitt’s feedback.
- Swipe left to advance a day and right to go back. Inside an expanded meal, swipe an individual food right to edit or left to review a deletion. You can also tap the food to edit it.
- On supported Android launchers, the themed icon follows the system icon palette when themed icons are enabled.

Appearance and layout are saved on this device separately from the food diary. Backups include date-specific plans, day notes and meal settings. Restoring a diary keeps the current device’s appearance settings.

## First use

- Tap the large lavender card to set daily goals. Each goal is optional.
- Tap **+** next to a meal to enter a food. The name is optional for a quick entry.
- Enter a calorie value to use it as written. Leave it blank for an estimate using 4 kcal per gram of protein or carbs and 9 per gram of fat. Blank macros are marked unknown. Enter 0 for a measured zero. For an ambiguous number such as 1,500, choose the intended value and unit before saving.
- For a label with values per 100 g, choose **Per 100 g**, enter those values and type the grams eaten. For a serving, decimals such as 1.5 are supported.
- Turn on **Save to my foods** if you want to reuse a named entry. Use **Saved & recent** in the entry form or the **Foods** tab to log it again.
- Tap a meal containing food to expand it. Tap an item to edit or delete it. A meal with multiple entries can be saved as one food. This uses the entire meal as one serving.
- Select a date at the top to review another day. Analytics opens with that date as the end of the range.
- Under the meals, tap the water or weight value to edit it. The water plus button adds your selected glass size, initially 250 ml.

## Data and backups

Your diary is a versioned JSON document in app-private storage, written to a temporary file and atomically replaced after a successful write. There is no sync. Changes to a saved food leave earlier log entries intact.

Use **Settings → Export backup** before uninstalling, clearing app data, changing devices or replacing a build signed with a different key. The exported JSON includes goal history, entries, saved foods, favourites, meal presets, custom meals, day details, water and weight. Keep the file private. **Restore from file** validates the data and asks for confirmation before replacing the current diary. It does not merge diaries.
