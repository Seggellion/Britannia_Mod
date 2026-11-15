# C08 GLFW diagnosis follow-up

User authorization: diagnose the native GLFW crashes and unblock C08 on `patch-19`,
keeping **0.1.9**, preserving evidence, and flagging dependency or global graphics
changes before implementing them. No push or deployment.

Starting HEAD: `e70b5f8e52a92d081ee021d996d5f0bb52405e07` (clean).
The historical C08 report and sealed evidence remain unchanged. The original
bundled JAR is copied and hashed before diagnostics. New evidence is additive.

The native fault at `glfw.dll+0x101ab` maps to GLFW 3.4's Win32 modifier-key
release polling, specifically a key-state read through the window pointer obtained
from `GetActiveWindow` / `GetPropW("GLFW")`. The faulting instruction reads
`[rdi + rbp + 0x90]`, with the observed key index 340 (left Shift). This is a
focus/input lead, **not yet proof of cause**.

First isolate the unchanged installed LWJGL 3.3.3 / GLFW 3.4 DLL in two small,
bounded, independent Java processes. They create GLFW windows with `GLFW_NO_API`:
no Minecraft, NeoForge, Britannia, GeckoLib, OpenGL context or rendering. Compare
an unattended baseline with observed window activation and ordinary OS switching.
External UI input uses the computer-use skill. No custom Windows input helper,
new dependency, graphics setting, driver or production runtime change is involved.

Then apply the findings to a fresh isolated retail qualification profile. Keep
all failed attempts; successful retries alone do not establish a crash-free gate.
Retain the user's approved normal Adventure gameplay qualification scope.

Native source reference:
[GLFW 3.4 Win32 event polling](https://github.com/glfw/glfw/blob/3.4/src/win32_window.c#L1977-L2002).
