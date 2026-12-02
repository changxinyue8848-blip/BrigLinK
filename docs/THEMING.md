# Theme and icon contribution guide

## Full source themes

Complete theme changes are made in source:

- `app/src/main/res/values/colors.xml`
- `app/src/main/res/values/themes.xml`
- `app/src/main/res/drawable/`
- `api/src/main/kotlin/com/bubblelens/api/theme/ThemeTokens.kt`

Test light and dark chat backgrounds, Arabic RTL layout, the floating card, status bars and
selected/pressed button states.

## Runtime theme extension

`ThemeProvider` is an experimental runtime API. It currently covers the floating bubble
size and runtime-drawn translation text/card styles. XML colors still require source
changes. Do not claim complete app theming until those views consume runtime tokens.

## Icon extension

`IconPackProvider` is currently connected to the floating bubble's normal and pressed
states. Notification, launcher, close and collapse slots are reserved for future work.
Changing an installed launcher icon requires Android activity aliases and is not currently
supported dynamically.
