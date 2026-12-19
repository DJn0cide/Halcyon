# M2 step 2.7: Halcyon settings screen and conditional mixins

## What it is
- **Halcyon button** in VulkanMod's video settings (top right, left of the support link). It opens `VOptionScreen` with
  its pages taken from `halcyon/ui/HalcyonPages`. Shown only when at least one category exists.
- **Categories** are pages; an empty one is hidden. At the end of M2 only **Debug** exists, and only while the ray
  tracing frame work runs (`-PhalcyonAccel`). It holds the debug view selector (replaces `-PhalcyonDebugView` at run time;
  the flag stays as a dev default).
- **Tooltips** state a measured cost level (`ui/Cost`: Negligible <0.2 ms, Low 0.2-0.5, Medium 0.5-1.5, High 1.5-3,
  Extreme >3), coloured (green gains, red costs, grey negligible) and always written out ("Cost: Low (+0.12 ms, ...)").
- **Greying out** comes from what the driver reports: `Option.setDisabled(reason)` greys the widget and adds
  "Unavailable: <reason>" to the tooltip. The debug view is greyed when `RtSupport` is off (reason = `RtSupport.problem()`).
- **Preset selector** (Low, Medium, High, Ultra, Custom): `ui/HalcyonPresets` holds the tables and `match(values)`
  (Custom as soon as any listed value differs). No option is preset-driven yet, so the selector is hidden. Each later
  milestone adds its option to all four tables.

## Measured costs used in tooltips
Forest, 1440p, primary pass GPU time per frame (`accelLive.primary.gpuMsPerFrame`), one run each:
off 1.563, albedo 1.685 (+0.12), depthdiff 1.649 (+0.09): Negligible, tooltip says +0.12 ms (`debug/world-on-gpu/profile.md`, 2.7).
The debug image replaces the whole picture, GUI included, so it is not drawn while a screen is open.

## Mixins
See `docs/base/README.md`, "Ray tracing mixins". Checks: all `halcyon.accel.*` apply (a wrong target stops the game);
with `-PhalcyonAccel` the numbers equal the 2.6 closeout (forest mismatch 1.43%, entities 0.90%, 0 VUID); without it the
raster baseline is unchanged and no accel mixin is applied.

## Gotchas
- Mixin refuses `@Inject` into a method another mixin overwrites unless the injector has a higher priority
  (`BufferUploaderAccelM` is 1100).
- `Renderer.clearAttachments` has two overloads: target `clearAttachments(III)V`.
- Widgets keep their own `active`; `VOptionList.addAll` copies `Option.isEnabled()` into it.
