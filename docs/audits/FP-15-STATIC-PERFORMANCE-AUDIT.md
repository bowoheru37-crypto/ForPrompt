# FP-15 — static performance audit (source-only)

Status: OPEN. No physical-device performance profile or measured thermal/RAM acceptance is claimed.
Reviewed source snapshot: 69a9640eea9a16f5e65344df56a04f233f4808f1.
Review date: 2026-12-31.

## Evidence-based observations

| Area | Source evidence | Static disposition |
|---|---|---|
| Compose lifecycle | StudioScreen, ChatScreen, SkillsScreen and BrainScreen collect state with collectAsStateWithLifecycle. | Positive lifecycle-aware collection; no change required from this static check. |
| Lazy list identity | Studio project list, Chat messages, Skills and Brain entries use stable entity IDs as LazyColumn keys. | Positive stable-key coverage for main dynamic lists. contentType usage and recomposition cost still need profiling. |
| Bitmap decoding | ForgeViewModel.loadScaledBitmap performs bounds-only decode, applies inSampleSize, caps largest dimension to 1024/1280 by visual tier, runs on Dispatchers.IO and recycles the intermediate bitmap after scaling. | Positive bounded decode strategy. Peak native bitmap allocation and URI edge cases require device profiling. |
| Inline file bytes | readBytesBounded uses a 16 MiB cap and Dispatchers.IO. | Bounded, but 16 MiB is not a guarantee of low peak memory once provider/serialization copies are included. Measure before changing the cap. |
| Network | IntegrationsClient uses 12s connect/25s read, provider 45s read/60s call, local Ollama 3s connect/8s read/90s call; redirects disabled and guarded DNS used. | Bounded timeouts and redirect policy. Audit each remaining call site before changing retry behavior. |
| Audio | AudioEngine synthesizes 22,050 Hz mono PCM16 and uses AudioTrack MODE_STATIC with buffer max(minBuffer, pcmBytes.size), releases tracks on stop/finally. | Lifecycle cleanup present. Maximum melody byte budget and device buffer behavior need measured verification. |
| WebView preview | Compose AndroidView has onRelease cleanup: stopLoading, about:blank, clearHistory, removeAllViews and destroy. | Positive explicit release path. Renderer-gone and repeated open/close stress still need instrumentation/device testing. |
| Runtime WebView | JsWasmSandboxRunner blocks network and file/content access, caps bridge output, times out and destroys the WebView in a NonCancellable Main cleanup. | Positive guardrails; renderer CPU/memory stress remains open. |

## Not yet proven

- Recomposition counts, frame-time distribution and jank under real 720p device load.
- contentType effectiveness, list diff churn and StateFlow emission rates under large data sets.
- Peak PSS/native heap during large image decode, chat attachment handling and generated multimedia.
- AudioTrack buffer size and thermal/battery behavior on Unisoc T603.
- WebView renderer memory reclamation after process background/foreground and repeated preview cycles.
- All OkHttp clients, retries, queues and timers across the complete repository.
- ANR/OOM/leak/GC behavior under sustained mixed workload.

## Next action

Use the FP-18 field runbook for measurements. Do not tune thresholds, buffer sizes, caches or dispatchers based only on source aesthetics. Keep FP-15 OPEN until the full static inventory and physical profile have exact SHA, run/artifact and measured values.
