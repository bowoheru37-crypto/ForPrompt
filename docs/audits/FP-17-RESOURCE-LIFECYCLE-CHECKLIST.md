# FP-17 — resource lifecycle, leak, GC, OOM and ANR checklist

Status: OPEN. Static inspection is not a leak/ANR/OOM performance proof.
Reviewed source snapshot: 69a9640eea9a16f5e65344df56a04f233f4808f1.

## Positive source evidence

- ForgeViewModel.onCleared cancels pendingCloudSync, unregisters the default network callback (tolerating already-unregistered state), releases AudioEngine and calls super.onCleared.
- Chat/image generation paths recycle owned bitmap references in finally blocks; inline byte buffers are cleared after chat use.
- Bitmap loading uses bounds-only decode, inSampleSize, 1024/1280 dimension caps, IO dispatcher and intermediate bitmap recycling.
- Workspace/archive streams use use{} scopes and bounded readers; HTTP responses are consumed inside use{} blocks.
- WebView preview onRelease stops loading, navigates to about:blank, clears history, removes views and destroys the instance.
- Runtime WebView cleanup removes ForgeBridge, stops loading and destroys on NonCancellable Main cleanup.
- Main dynamic LazyColumn lists use stable IDs as keys.

## Remaining verification gaps

- Prove callbacks/listeners are unregistered across every ViewModel/account transition, not only onCleared.
- Verify TTS shutdown and AudioTrack release under rapid start/stop, lifecycle recreation and process death.
- Exercise bitmap decode and media attachments at worst allowed byte/dimension limits on a 3 GB device.
- Measure actual native heap, Java heap, PSS, GC pause/count, WebView renderer memory and queue growth under sustained mixed use.
- Verify all response bodies, cursors, file descriptors, streams and temporary files close on every exception/cancellation path.
- Inventory all caches, logs, queues and retry loops across the full repository; confirm each has a finite size/time bound.
- Verify ANR/OOM behavior during low storage, memory pressure, backgrounding, rotation and repeated navigation.

## Disposition

The existing lifecycle code contains several explicit cleanup paths, but the checklist is not complete and there is no physical low-RAM profile. Do not claim leak-free, OOM-free or ANR-free behavior. Use FP-18 field evidence and focused regression tests. Keep FP-17 OPEN until each resource owner/release path and measured stress result is recorded.
