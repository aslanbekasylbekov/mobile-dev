# FitClub — HW4: REST API with Retrofit

FitClub is an Android app for members of a fitness club: a weekly schedule of group classes, booking with a waitlist, check-in, progress statistics and an activity history (all stored in Room). HW4 continues my HW3 app (`../hw3`) and connects it to a real REST API:

- **New tab "Exercises"**, an exercise library loaded from the open [wger](https://wger.de) API (`https://wger.de/api/v2/`, no API key). Members can look up how to do an exercise before a class.
- **List:** a `LazyVerticalGrid` of exercise cards (picture, category, muscles) with category filter chips (also loaded from the API), search, infinite scroll and pull-to-refresh.
- **Details:** pictures, primary and secondary muscles, equipment and step-by-step description of one exercise.
- **Loading, success and error states** on both screens, with Retry.

Everything from HW3 still works the same way (Room, CRUD for classes, trash and undo, history).

## How the HW4 requirements are covered

| Requirement | Where |
|---|---|
| Kotlin data classes for the API response | `data/remote/Dtos.kt`: `PageDto<T>` (`count / next / previous / results`), `ExerciseInfoDto`, `CategoryDto`, `MuscleDto`, `EquipmentDto`, `ExerciseImageDto`, `TranslationDto`… with `@Serializable` and `@SerialName` for snake_case fields |
| Retrofit | `data/remote/WgerApi.kt` (interface with `@GET`, `@Query`, `@Path`), `data/remote/WgerNetwork.kt` (Retrofit + OkHttp + kotlinx.serialization converter) |
| Kotlin coroutines | All API functions are `suspend`. ViewModels call the repository in `viewModelScope.launch`; categories and the first page load in parallel with `async`; the repository switches to `Dispatchers.IO` and uses a `Mutex` for its cache. Leaving a screen cancels its requests |
| Loading, success and error states | `ExerciseListState` = `Loading / Error(message) / Success(...)` and `ExerciseDetailsUiState` = `Loading / Error(message, canRetry) / Success(exercise)` — sealed interfaces, so the UI must handle each one in a `when` |
| `LazyColumn` / `LazyGrid` | List: `LazyVerticalGrid(GridCells.Adaptive(160.dp))` with stable keys (`exercise.id`). Details: `LazyColumn` with a `LazyRow` of pictures |
| Repository + ViewModel, no Retrofit in the UI | `WgerApi` → `NetworkExerciseRepository` (interface `ExerciseRepository`) → `ExercisesViewModel` / `ExerciseDetailsViewModel` → `StateFlow` → screens. Composables only call ViewModel methods; DTOs never reach the UI (they are mapped to `model/Exercise.kt`) |

## Exercise library

**List screen (`ui/exercises/ExercisesScreen.kt`)**

1. On first open, a spinner (*Loading exercises…*) while categories and the first 20 exercises load.
2. **Success:** a grid of cards. Pictures are loaded with Coil from the URLs in the response (smaller thumbnails in the list).
3. **Category chips** (*All, Abs, Arms, Back…*) come from `GET exercisecategory/`. Choosing one loads that category from the first page.
4. **Infinite scroll:** near the end of the grid the next page loads by itself (`limit` / `offset` pagination), with a spinner in the footer. At the end: *That's all: N exercises*.
5. **Search** filters the exercises already loaded by name, muscle or equipment. While searching, pages are not loaded automatically; the footer has a *Load more exercises* button instead.
6. **Pull to refresh** or the refresh icon reloads from the server. The list stays on screen; if it fails, the list is kept and a snackbar says why.
7. **Errors:** if the first page fails, the whole area shows an error with the reason (no internet, timeout, server error…) and **Retry**. If a later page fails, the loaded exercises stay and the footer shows the error with **Retry**.
8. Empty category or no search matches show an empty state.
9. The chosen category and search text survive rotation and process death (`SavedStateHandle`). The scroll position is kept when you come back from an exercise.

**Details screen (`ui/exercises/ExerciseDetailsScreen.kt`)**

- `GET exerciseinfo/{id}/` → pictures, category, other names, muscles, equipment, and the description. The description comes as HTML and is turned into plain text with bullets (`HtmlText`).
- Exercises that came in a list page are cached by the repository, so they open without another request; the refresh icon loads them from the server again.
- Errors show **Retry**. A 404 shows *Exercise not found* without Retry, since retrying won't help.
- Data credit at the bottom: wger.de, CC BY-SA 4.0, plus the author.

## Architecture

```
app/src/main/java/com/aslanbek/fitclub/
├── data/
│   ├── remote/                       HW4
│   │   ├── WgerApi.kt                Retrofit interface: exercisecategory/, exerciseinfo/, exerciseinfo/{id}/
│   │   ├── WgerNetwork.kt            Retrofit, OkHttp (timeouts, logging in debug), Json converter
│   │   ├── Dtos.kt                   @Serializable data classes for the JSON
│   │   ├── ExerciseMappers.kt        DTO → app model (English translation, main picture first, muscle names)
│   │   ├── ApiResult.kt              ApiResult (Success / Failure), ApiError, safeApiCall
│   │   └── HtmlText.kt               HTML description → plain text
│   ├── ExerciseRepository.kt         Interface + NetworkExerciseRepository (in-memory cache)
│   ├── FitClubRepository.kt, local/  Room (HW3)
├── model/Exercise.kt                 ExerciseCategory, ExerciseSummary, ExercisePage, ExerciseDetails
├── di/AppContainer.kt                Manual DI: … + Retrofit → ExerciseRepository
└── ui/
    ├── exercises/                    ExercisesScreen + ExercisesViewModel, ExerciseDetailsScreen + ExerciseDetailsViewModel
    ├── components/LoadStates.kt      LoadingState, ErrorState (with Retry), NetworkImage (Coil)
    └── … HW3 screens
```

### Data flow

```
Grid scrolled to the end → ExercisesViewModel.loadMore()
  → state: Success(isLoadingMore = true)              footer spinner
  → viewModelScope.launch { repository.getExercises(category, offset) }
      → withContext(Dispatchers.IO) { safeApiCall { api.getExercises(...) } }
          → Retrofit: GET exerciseinfo/?category=10&limit=20&offset=20&language__code=en
          → JSON → PageDto<ExerciseInfoDto> → ExercisePage (app models)
          → IOException / HttpException / SerializationException → ApiResult.Failure(ApiError)
  → Success: append the new page   |   Failure: keep the list, loadMoreError = message
  → uiState (StateFlow) → collectAsStateWithLifecycle() → grid recomposes
```

**Errors.** Retrofit throws on network problems and on non-2xx responses. `safeApiCall` turns each case into an `ApiError` with a message for the user (`NoConnection`, `Timeout`, `NotFound`, `Server(code)`, `BadResponse`, `Unknown`), so the repository never throws and the ViewModels only map results to states. `CancellationException` is rethrown so leaving the screen really cancels the request.

**JSON parsing.** kotlinx.serialization with `ignoreUnknownKeys` (the API returns many more fields than the app needs) and `coerceInputValues` (a `null` where the app expects text becomes the default value). Exercises in wger have names only in their translations; the app shows the English one and asks the server for exercises that have English (`language__code=en`).

## Tests

JVM unit tests, no emulator needed (`./gradlew test`). HW4 adds `app/src/test/.../exercises/`:

- `WgerApiTest` — Retrofit against `MockWebServer`: request paths and query parameters (`category`, `limit`, `offset`, a missing category is left out), JSON in the wger format parsed into the data classes, `null` → default value.
- `ExerciseRepositoryTest` — mapping to app models (English translation, fallback language, exercises without a name dropped, main picture first, next offset), HTML description, caching (categories, first page per category, details from list pages, refresh bypasses the cache, failures are not cached) and every error type: HTTP 500, 404, broken JSON, dropped connection, timeout.
- `ExercisesViewModelTest` — loading → success, error → retry, load more and the end of the list, failed load more keeps the list, category change, category restored after process death, search by name/muscle/equipment, empty category, failed refresh keeps the list and sends a message, categories failing doesn't block exercises. Uses a fake repository.
- `ExerciseDetailsViewModelTest` — loading → success, error → retry, not found without retry.
- `HtmlTextTest` — paragraphs, line breaks, lists, entities.

All HW3 tests are unchanged.

## How to run

1. Open the **`hw4`** folder in Android Studio (Ladybug or newer, JDK 17/21). Gradle sync downloads Retrofit, OkHttp, kotlinx.serialization and Coil.
2. Run the `app` configuration on an emulator or a phone (Android 8.0+) **with internet access**.

### Demo script
1. Open **Exercises**. The spinner shows, then the grid. Scroll down: more exercises load at the bottom.
2. Tap **Chest** (or another category): the list reloads for that category. Type `dumbbell` in search.
3. Open an exercise: pictures, muscles, equipment and the description. Go back: the list is where you left it.
4. **Error state:** turn on airplane mode, pull to refresh → snackbar, the list stays. Switch to a category you haven't opened → error screen with the reason → turn airplane mode off → **Retry**.
5. Rotate the phone on any of these screens: the state is kept and nothing reloads.

## Tech stack

Kotlin 2.1 · Jetpack Compose (BOM 2024.12.01) · Material 3 · Navigation Compose 2.8.5 · Lifecycle ViewModel 2.8.7 · Room 2.6.1 (KSP) · **Retrofit 2.11.0 · OkHttp 4.12.0 · kotlinx.serialization 1.7.3 · Coil 2.7.0** · Coroutines & Flow · JUnit 4, kotlinx-coroutines-test, MockWebServer · minSdk 26, targetSdk 35
