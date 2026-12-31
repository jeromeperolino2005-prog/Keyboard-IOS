# SmoothKeys

iOS-style na Android keyboard. Native Kotlin, Canvas ang gumuguhit ng keys (walang XML layouts), kaya magaan at smooth.

## Features
- Liquid Glass-inspired na rounded keys, soft highlights at shadows, light at dark mode
- Emoji shortcut sa kaliwa at 40 emoji sa emoji panel
- Popup bubble kapag pumipindot ng letra, may fade-out
- Long-press sa ilang letra para pumili ng accented character (á, é, ñ, at iba pa)
- Multi-touch: puwedeng mabilis mag-type gamit ang dalawang hinlalaki
- Commit sa pag-release ng daliri, puwede kang mag-slide papunta sa katabing key
- Shift: isang tap = isang capital, double tap = caps lock; walang automatic capitalization
- Backspace na may hold-to-repeat na bumibilis
- Return key para magpadala ng editor action o maglagay ng bagong linya
- 123 / #+= layers, emoji panel, globe key para magpalit ng keyboard
- Smooth na press animation at fade ng preview bubble
- Haptic vibration (puwedeng i-off sa app)
- Walang auto-space. Isang space lang ang nilalagay kapag pinindot mo ang space bar.

## Paano makuha ang APK (walang Android Studio)
1. Gumawa ng bagong repo sa GitHub (private ok lang).
2. I-upload ang **lahat** ng laman ng folder na ito, kasama ang `.github` folder.
3. Pumunta sa tab na **Actions**, buksan ang **Build APK**, tapos **Run workflow**.
4. Pag green na, i-click ang run at i-download ang **SmoothKeys-debug-apk** sa ilalim ng Artifacts. I-unzip, nandun ang `app-debug.apk`.
5. I-install sa phone.

## Paano gamitin
1. Buksan ang SmoothKeys app.
2. Pindutin ang **1. I-enable** at i-on ang SmoothKeys.
3. Pindutin ang **2. Piliin bilang active keyboard**.
4. Mag-test sa text box sa baba.

## Paano baguhin ang itsura
Lahat ng sukat at kulay ay nasa `KeyboardView.kt`:
- Taas at gaps: constants sa taas ng file (`ROW_H`, `V_GAP`, `H_GAP`, `KEY_RADIUS`)
- Kulay: function na `refreshTheme()`
- Layout ng keys: `buildLetters()`, `buildNumbers()`, `buildSymbols()`

## Hindi pa kasama
- Suggestions at autocorrect
