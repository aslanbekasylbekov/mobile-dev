# FitClub — HW3: MVVM and local data storage

FitClub is an Android app for members of a fitness club: a weekly schedule of group classes, booking with a waitlist, check-in and progress statistics. HW3 continues my Midterm app (`../midterm`) and adds:

- **Room database.** Everything the user does is saved and is still there after restarting the app.
- **Full CRUD for classes.** Create, open, edit and delete classes, with input validation and a confirmation dialog before deleting.
- **Additional feature: activity history with trash and restore.** Every action is written to a persistent history. A deleted class goes to the trash together with its bookings, so you can **undo** the delete from the snackbar or **restore** it later on the Activity tab.

All features from the Midterm still work: schedule filters, booking rules (weekly limit, time conflicts, strikes), waitlist with automatic promotion, check-in, no-shows, progress statistics, trainer ratings loaded in parallel and live activity of other members. That booking workflow is now stored in Room too.

## Screenshots of the additional feature

| Delete with confirmation | Undo in the snackbar | Activity: trash and history |
|---|---|---|
| ![Delete dialog](screenshots/delete_dialog.png) | ![Undo snackbar](screenshots/undo_snackbar.png) | ![Activity tab](screenshots/activity.png) |

| Restored class with its history | Edit form with validation |
|---|---|
| ![Class history](screenshots/class_history.png) | ![Edit form](screenshots/edit_form.png) |

## Additional feature: activity history, trash and restore

**What it does**

1. On a class's details screen, tap **Delete** (top bar). A dialog says how many members are booked and that the class goes to the trash.
2. After you confirm, the app goes back and shows a snackbar *Deleted "Power HIIT"* with **Undo**. Undo puts the class back with all its bookings and waitlist.
3. If you don't undo, the class stays in **Activity → Recently deleted** (the tab shows a badge with the number of classes in the trash). From there you can:
   - **Restore** it while it hasn't started. If another class took the same room or trainer at that time in the meantime, restoring is refused and the message says why. If a member booked another class at the same time while this one was deleted, only that member's restored booking is cancelled (no strike).
   - **Delete forever** (second confirmation). The class, its bookings and waitlist are removed from the database.
   - Trashed classes that have already started can't be restored. They are removed automatically on the next app launch.
4. **History.** Every action is saved with its time: booked, joined/left the waitlist, got a spot from the waitlist, cancelled (free or late), checked in, no-show, class created/edited (with the list of changed fields)/deleted/restored/deleted forever, membership changed. The list is grouped by day and can be filtered (*All*, *My bookings*, *Schedule changes*). Tapping an entry opens the class if it still exists.
5. **This week** summary at the top of the Activity tab: booked, checked in, cancelled and strikes, counted from the history.
6. The details screen shows **Your history with this class** (last 5 entries for that class).
7. **Clear history** (with confirmation) removes only the history. Bookings, statistics and the trash stay.

**Why it fits the task:** it involves several user actions (delete → undo or restore or delete forever), state changes (active → in trash → restored or deleted forever, with time and conflict conditions), and persistent data (the trash and the history are Room tables). Changes show up on every screen right away: the schedule, *My classes*, the bottom-bar badges and the Activity tab all observe the same Room flows.

## How the HW3 requirements are covered

| Requirement | Where |
|---|---|
| `LazyColumn` / `LazyGrid` with stable keys | Schedule (`LazyVerticalGrid`, `key = id`), My classes, Activity (`"trash-$id"`, `"day-$date"`, `"entry-$id"`) |
| List and detail screens with Navigation Compose | `schedule` → `workout/{workoutId}`; edit → `workout_form?workoutId={workoutId}` |
| Create and edit forms with validation | `ui/form/` — one form for both. Title length, `HH:mm` time, start in the future, duration 15–180, capacity 1–40 and **not below the number of booked members**, room and trainer not busy at that time (the class doesn't conflict with itself when edited) |
| Delete with a confirmation dialog | Details → Delete → `ConfirmDialog`; *Delete forever* and *Clear history* also ask first |
| Additional feature | Activity history + trash + undo/restore (above) on top of the booking workflow with status transitions |
| Empty states and feedback | Empty schedule / tabs / history / filter, "Class not found", "Can't edit this class"; a snackbar for every action |
| `ViewModel` + `StateFlow` | Every screen has a ViewModel exposing `StateFlow<XxxUiState>` built with `combine` + `stateIn` |
| `collectAsStateWithLifecycle()` | Every `XxxRoute` composable |
| Separate UI / ViewModels / Repository / data sources | `ui/` → `FitClubRepository` → `ClubDataSource` → `RoomClubDataSource` → DAOs |
| State hoisting, reusable composables | Stateless `XxxScreen(state, callbacks)`, `ConfirmDialog`, `ChoiceChipRow`, `StatCard`, `EmptyState`, `WorkoutCard`… |
| Actions through ViewModel methods | Composables only call `viewModel::onAction`, `delete`, `restore`… Even the snackbar Undo calls `AppViewModel.undoDelete()` |
| Room: Entity + DAO | 7 entities, 6 DAOs (below) |
| Full CRUD | Classes: create (form), read (schedule/details), update (edit form), delete (trash, delete forever). Bookings: created, updated and cancelled by the booking workflow. History: insert, read, clear |
| Repository on top of the database | `DefaultFitClubRepository` |
| Room `Flow` updates the UI | DAO methods return `Flow`; the repository combines them into one `Flow<ClubState>` |
| Persistence after restart | Everything is in `fitclub.db`; on launch the app marks missed classes as no-shows and adds new days to the schedule |
| Consistent across screens and rotation | One repository, one source of truth; ViewModels survive rotation; filters are in `SavedStateHandle`, dialogs in `rememberSaveable` |

## Architecture

```
app/src/main/java/com/aslanbek/fitclub/
├── model/            Workout, Booking, Member, Trainer, ActivityEntry, TrashedWorkout, sealed results
│                     (BookingResult, CancelResult, CheckInResult, DeleteResult, RestoreResult)
├── domain/           Pure Kotlin rules, no Android imports
│   ├── ClubState.kt        Immutable snapshot of the club + queries
│   ├── ClubRules.kt        book / cancel / waitlist / check-in / settle no-shows / updateWorkout / dropConflictingBookings
│   ├── NewWorkoutInput.kt  Form validation (create and edit) and room/trainer conflicts
│   ├── ProgressStats.kt, ClubActivity.kt
├── data/
│   ├── FitClubRepository.kt   Interface + DefaultFitClubRepository
│   ├── ClubDataSource.kt      Storage interface (Room in the app, in-memory fake in tests)
│   ├── local/                 Room: entities, DAOs, FitClubDatabase, TypeConverters, mappers, RoomClubDataSource
│   ├── SampleData.kt          First-launch data and new schedule days
│   ├── ClubClock.kt           Background coroutine: time, no-shows, other members
│   └── TrainerRatingService.kt
├── di/AppContainer.kt         Manual DI: database → data source → repository
└── ui/
    ├── schedule/ details/ form/ bookings/ activity/ progress/   Screen + ViewModel per feature
    ├── components/            Reusable composables (ConfirmDialog, WorkoutCard, ChoiceChipRow…)
    ├── navigation/, theme/, util/
    ├── AppViewModel.kt        Badges, background notifications, snackbar Undo
    └── FitClubApp.kt          Scaffold + NavigationBar + NavHost + snackbar
```

### Room database (`fitclub.db`, version 1)

| Entity / table | What it stores | DAO |
|---|---|---|
| `WorkoutEntity` / `workouts` | Classes. `deletedAt != null` means the class is in the trash | `WorkoutDao` |
| `BookingEntity` / `bookings` | Bookings with status `BOOKED / ATTENDED / NO_SHOW / CANCELLED / LATE_CANCELLED` | `BookingDao` |
| `WaitlistEntity` / `waitlist` | Queue position per class and member | `WaitlistDao` |
| `MemberEntity`, `TrainerEntity` | Members (with membership) and trainers | `MemberDao` |
| `SettingsEntity` / `settings` | One row: weekly goal, live activity switch, last scheduled day | `SettingsDao` |
| `ActivityEntity` / `activity` | The history | `ActivityDao` |

`LocalDateTime` and `LocalDate` are stored with `TypeConverters`; enums use Room's built-in converter. The trash query uses an `@Embedded` result with subqueries for the number of bookings and waitlist entries.

### Data flow

```
Tap "Delete" → dialog → WorkoutDetailsViewModel.delete()
  → repository.deleteWorkout(id)            (Mutex + Room transaction)
      → workoutDao.setDeletedAt(id, now)     + activityDao.insert(CLASS_DELETED)
  → Room invalidates "workouts" → observeActive() flows emit again
  → repository.club emits a new ClubState  → every ViewModel rebuilds its UiState
  → Schedule, My classes, Activity (trash + history) and badges update without any refresh
```

Business rules stay pure: for each action the repository loads a snapshot inside a transaction, runs the `ClubRules` function and writes only the difference (changed classes, new or changed bookings, changed waitlists and settings). This keeps the Midterm logic and its tests unchanged, and one action is always one atomic transaction.

## Tests

JVM unit tests, no emulator needed (`./gradlew test`):

- `ClubRulesTest` — booking rules from the Midterm plus `updateWorkout` (more capacity books the waitlist), `dropConflictingBookings` and `canChange`.
- `RepositoryTest` — the real repository on an in-memory `ClubDataSource`: create → edit → delete → restore round trip, delete forever, capacity can't go below booked members, a restore refused because of a room conflict, started classes can't change, every action is written to the history, and data survives a "restart" (a new repository on the same storage three days later sees the bookings, gets no-shows and new schedule days).
- `StatsAndValidationTest`, `UiStateTest` — statistics, validation and UiState builders.

## How to run

1. Open the **`hw3`** folder in Android Studio (Ladybug or newer, JDK 17/21). Gradle sync downloads Room and KSP.
2. Run the `app` configuration on an emulator or a phone (Android 8.0+).

### Demo script
1. **Schedule:** open any future class → **Edit** (pencil). Try capacity `1` for a class with bookings, or a room that is busy at that time, to see the validation. Save a real change: the schedule card updates.
2. On the details screen, tap **Delete** → confirm. The snackbar shows **Undo**. Tap it: the class is back with its bookings.
3. Delete another class and don't undo. Open **Activity**: it's under *Recently deleted* (badge on the tab). Tap **Restore**, or **Delete forever**.
4. Book, cancel, check in to *Core Blast*: each action appears in **Activity → History** and in *This week*.
5. Close the app completely (swipe it away) and open it again: bookings, edited classes, the trash and the history are still there.

## Tech stack

Kotlin 2.1 · Jetpack Compose (BOM 2024.12.01) · Material 3 · Navigation Compose 2.8.5 · Lifecycle ViewModel 2.8.7 · **Room 2.6.1 (KSP 2.1.0-1.0.29)** · Coroutines & Flow · JUnit 4 · minSdk 26, targetSdk 35
