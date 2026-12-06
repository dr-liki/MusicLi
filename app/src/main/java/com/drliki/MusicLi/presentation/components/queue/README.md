# Queue UI Components (`presentation/components/queue`)

## Overview
Jetpack Compose components for Musicolet-style Multi-Queue discovery, Home resume cards, queue switching, contextual multi-queue routing, and queue management dialogs under `com.drliki.MusicLi.presentation.components.queue`.

## Interface
- `[HomeResumeQueuesSection.kt:HomeResumeQueuesSection]`: Horizontal Home shelf displaying non-active resumable queues (`304.dp` cards with right-aligned `86.dp` artwork collage, bottom-right `⋮` options button, queue source icon + lock/pin/cloud/speed badges, bold queue title, track title, track cursor/remaining duration summary, and progress bar).
- `[QueueSwitcherBottomSheet.kt:QueueSwitcherBottomSheet]`, `[QueueSwitcherBottomSheet.kt:QueueExplorerContent]`, `[QueueSwitcherBottomSheet.kt:QueueSwitcherFilter]`: Searchable, filterable (`ALL`, `PINNED`, `STREAMING`), sortable queue browser used inside both modal switcher sheets and the tablet two-pane `Saved Queues` split layout.
- `[MultiQueueOverlays.kt:MultiQueueOverlaysHost]`, `[MultiQueueOverlays.kt:RenameQueueDialog]`, `[MultiQueueOverlays.kt:QueueOptionsDialog]`, `[MultiQueueOverlays.kt:QueueToolsBottomSheet]`: Shared host and modal UI for Queue options (`TargetQueuePickerRequest` including `MoreQueueOptions`, `AddSongs`, `MoveOrCopyFromQueue`, `MergeIntoTarget`), `NewQueueDialog`, `RenameQueueDialog`, `QueueOptionsDialog` (sync mode, finish action, chain target queue), `SplitQueueDialog`, `ExploreSearchTapDialog`, lock-protection confirmations, and queue tools (`Sort`, `Deduplicate`, `Reverse`).
- `[QueueSourceVisuals.kt]`: Visual helpers (`QueueSourceType.sourceIcon`, `QueueSemanticPalette`, `QueueSemanticBadge`, `QueueArtworkCollage`, `formatQueueRemainingSummary`, `formatQueueCursorLine`, `formatCompactDuration`, `formatRelativeQueueTime`, `queueProgressFraction`, `formatQueueSpeedLabel`, `QueueResumePill`).

## Invariants
- `[MultiQueueOverlays.kt:TargetQueuePickerBottomSheet]` shows the `Play in new queue` and conditional `Split queue from here` strip exclusively for `TargetQueuePickerRequest.MoreQueueOptions`, while standard `AddSongs` / `MoveOrCopyFromQueue` / `MergeIntoTarget` pickers use the header `+ New queue` action.
- `[HomeResumeQueuesSection.kt:HomeResumeQueuesSection]` renders resumable queues with bottom-right contextual actions without duplicating the currently active queue card.

## Side Effects
- Dispatches queue creation, switching, peek previewing, splitting, copying/moving, locking, pinning, sorting, deduplicating, chaining, and speed mutations to `PlayerViewModel` and `MultiQueueCoordinator`.

## Verification
- Run: `./gradlew :app:testDebugUnitTest`
