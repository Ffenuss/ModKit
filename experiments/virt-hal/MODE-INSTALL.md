# Visible install checkpoint 948f5d97f309ffd668af8d7080cc3b36a70dd7eb

Branch experiment/avb-store-0950343. Android 15 outer x86_64 emulator only, disposable ARM64 guest. All runs below failed overall. The earlier green gate ended before authorizing Files. The current route requires actual denial after each install, no guest shell or guest instrumentation.

* 53090032102 job 164399211921 reached Settings, Allow from this source, INSTALL, App installed. DONE returned to Settings. Cropped grayscale result SHA-256 1d19b1d68ef3b7dbdddd3ea2d6ce239a3f60bbe8d77b76f959d1632f35ae3bfe. Result poll 118.34 s.
* 53093118233 job 164409009515 repeated manager installation (139.52 s poll) and tapped Allow again. Escape did not return to Files. Permission revocation requires a fresh denial, not inferred from the tap.
* 53096365936 saw the removable root move vertically from 600 to 1048 in 720×1280 OCR pixels as categories loaded. The next revision requires a complete drawer.
* 53098812891 job 164426847452 App installed (172.44 s poll), then Package installer isn't responding after DONE. Keep the ANR visible.
* 53102170255 stale drawer during Recent switch. 53104718701 swipe on blank wake frame opened overview. Both assumptions removed.
* 53106968588 job 164452222325 first host frame 349.94 s vs 485.83 s in 53104718701. VMStatus unknown before game. WAVES reported Can't load content at the moment, then Launcher visible instead of Downloads. No demonstrated throughput improvement. The frames alone do not establish a FUSE service crash.

Next isolate public volume readiness vs DocumentsUI loss using bounded host-side timing and permitted UART service lifecycle evidence without broad log permissions. Distinguish navigation up from drawer in the failed root. Restore Files only via visible app list. Continue with verified second denial, game install and final denial. Require launch, mode status, cold restart and clean shutdown on the same disk before server work or delivery.
