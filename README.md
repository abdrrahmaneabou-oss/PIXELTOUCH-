# PixelTouch 0.1-alpha
REDMAGIC XR touch correction prototype.

Implemented: independent concentric button/correction radii, normalized persistent layout, editor overlay, visibility toggle, squared-distance nearest eligible center, stable ties, per-pointer lock and cancellation, local touch preview, Shizuku permission status, experimental Nubia vendor Binder adapter. No shoulder triggers.

Important: local preview is not game interception. The overlay captures touches only in EDIT mode and must be closed before playing. Hidden circles only hide drawing; they do not make the edit overlay pass touches through. The application intentionally does not inject into games yet. PixelTrigger's DEX confirms fixed-slot vendor transaction 126 and action 0/2; independent vendor pointer slots, display transforms, event interception and recursion prevention remain unverified. Shell permission does not itself establish access to Android input filters. Do not enable live routing until those are confirmed on-device. Existing game rules may restrict external touch modification.

Build: JDK 17, Android SDK 35, Gradle 8.9: gradle testDebugUnitTest assembleDebug. 

## 0.2-alpha
Strict outer-radius eligibility, latest uncaptured pointer coordinates, stable active routes across layout changes, drag offset, duplicate and pixel nudges, movable editor panel, radius readouts, local decision latency counters, foreground editor notification and collapsible bubble, autosave on close, validated persisted circles. Minimize removes the full-screen overlay; outside the small bubble ordinary touches pass through. Neither minimized nor hidden drawing enables live correction. Timing displayed measures local decision work, not end-to-end injection latency. Nubia remains experimental and unconnected to the live input path.

## 0.3-alpha stability pass
Bounded pointer IDs, fresh gesture reset, cancellation on local focus loss, guarded drag deletion, frame-coalesced layout publishing and rendering, throttled diagnostic text, stale-save revision checks, validated per-entry recovery, 256-circle resource limit, guarded overlay teardown, and uncertain vendor release state. Added 100,000 local sequences and 2,000 ten-pointer cancellation cycles to unit tests. No hardware stress results yet. Vendor adapter remains disconnected: a synchronous Binder call may stall and a failed UP cannot be confirmed; no timeout can guarantee a remote release. Independent vendor slots and interception remain unproven. The main preview uses its own canvas; use floating editor for actual placement. A stale editor cannot overwrite a newer layout; reopen to discard conflicting unsaved edits. 
