# Splash

## Overview
Implements the animated Compose splash screen overlay (`PixelPlayerSplash`) under `presentation.splash`. Aligns its initial frame with the selected classic or editorial system splash icon and colors (`0ms` OS splash handoff), waits for the system splash exit (bounded by timeout), animates an acoustic ripple and musical beat with a smooth dissolve, and invokes `onFinished`.

## Interface
- `[PixelPlayerSplash.kt:PixelPlayerSplash]`: `@Composable fun PixelPlayerSplash(systemSplashGone: Boolean, appIconStyle: AppIconStyle, onFinished: () -> Unit, modifier: Modifier = Modifier)`.

## Invariants
- `[PixelPlayerSplash.kt:PixelPlayerSplash]`: Holds the static initial frame via `withTimeoutOrNull(SystemSplashWaitTimeoutMs)` (`450` ms) waiting on `snapshotFlow { currentSystemSplashGone }.first { it }`, and honors accessibility animation disable (`ValueAnimator.areAnimatorsEnabled()`).
- `[PixelPlayerSplash.kt:PixelPlayerSplash]`: Applies `CompositingStrategy.Offscreen` on the `Canvas` `graphicsLayer` so `BlendMode.Clear` punches a transparent circular reveal without corrupting underlying content; skips halo/container/glyph drawing when `emblemAlpha <= 0f`.
- `[PixelPlayerSplash.kt:PixelPlayerSplash]`: Intercepts and consumes all pointer changes on `PointerEventPass.Initial` and clears accessibility semantics with `clearAndSetSemantics { }` while composed.
- `[PixelPlayerSplash.kt:drawMorph]`: Returns early when `diameter <= 0f` and coerces the morph chain index to `0..chain.lastIndex` and fraction to `0f..1f`.
- `[PixelPlayerSplash.kt:rememberSplashGlyph]`: Assumes `R.drawable.splash_icon` flattens into non-empty paths where `paths.first()` is the body (preserving `PathFillType.EvenOdd`) and `paths.last()` is the peak-dot note pulsed in Vermilion (`#E54330`) while `noteBeat > 0f`.

## Side Effects
- `[PixelPlayerSplash.kt:PixelPlayerSplash]`: Launches `LaunchedEffect(Unit)` animations (`blend`, `enter`, `settle`, `spin`, `morph`, `noteBeat`, `emblemBeat`, `reveal`) and invokes `currentOnFinished()`; runs an infinite `pointerInput(Unit)` loop consuming pointer events; reads Android resources (`R.drawable.splash_icon`, `R.color.splash_background`, `R.color.splash_glyph`).
- `[PixelPlayerSplash.kt:drawMorph]`: Mutates a remembered `android.graphics.Path` scratch buffer via `rewind()` and `Morph.toPath()` on draw frames.

## Verification
- Run: `./gradlew :app:testDebugUnitTest`
