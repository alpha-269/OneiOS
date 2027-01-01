# Metal2Vulkan overlays for iKernel

These mail patches apply in filename order after the pinned iDroid series
and the iKernel runtime overlays. The builder keeps each patch as a separate
commit. The GPU source stamp includes the patch contents.

For iDroid 1a7bdada and Metal2Vulkan 2d78d33a, 0002 and 0003 were rebased onto
the current barrier implementation, 0004 uses the renamed `OverCopy.layout`
field in its test, and 0005 registers its test module alongside the newer
modules. The remaining overlays apply unchanged.

The combined source passed `cargo check --offline -p metal2vulkan-runtime`
and `cargo test --offline -p metal2vulkan-runtime --lib texture_barrier`
on macOS, with all three barrier tests passing. These are host checks.
The full runtime library test run passed 438 tests and ignored 2. See
[GPU documentation](../../../../docs/gpu.md) for phone validation status.

`0014-fd644-pre-move-seen-feedback-general.patch` records descriptor shapes that
hit `feedback_moves()` on Android Turnip Adreno (TM) 644 in a lock-free 64-slot
table and pre-moves safe `GENERAL` colour targets matching those shapes at pass
begin (rollback: `ONEIOS_FD644_PRE_MOVE_GENERAL=0`). Other devices keep `0006`'s
`GENERAL` behavior unchanged.

`0015-fd644-pre-move-all-general-and-diag.patch` extends
`ONEIOS_FD644_PRE_MOVE_GENERAL` to default to `all` on Android Turnip Adreno
(TM) 644 (pre-moving all safe `GENERAL` `looped()` colour targets without exact
size matching; `shape` keeps `0014`'s table, `0`/`off` rolls back) and adds
lock-free `diag fb_miss (5s):` counters under `ONEIOS_FD644_DIAG=1` naming why
any remaining `feedback_moves()` missed pre-move.

`0016-fd644-pre-move-multi-subresource-general.patch` removes the
`single_subresource` gate from `Fd644PreMoveMode::All` (after live Test 4
diagnostics showed 99.97% of remaining `feedback_moves()` misses were
`multi_sub`) and emits `around(m.whole, t.range())` barriers in `begin()` /
`flush_away()` (with a zero-alloc fast path for single-subresource images and
`self.moved.retain` on transfer-resolve layout switches).

`0017-idroid-6026-memoryless-shaderread-transient.patch` ports iDroid `#6026`
(`ba5bdf6`) so standalone `Memoryless` `ShaderRead | RenderTarget` scratch
targets (97.8% / 45.8 GiB of all Test 1 clears on FD644) qualify for
`LAZILY_ALLOCATED` transient backing, and lets `render_pass_inputs` devices
(Turnip Adreno 644, where `tile_image_color_read` is false) use
`COLOR_ATTACHMENT | TRANSIENT_ATTACHMENT | INPUT_ATTACHMENT` (`GENERAL`).
