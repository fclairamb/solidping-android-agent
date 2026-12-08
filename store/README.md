# Google Play store listing

What the Play Console listing of `io.solidping.agent` shows, kept here so it changes by review.

- `listing/<locale>.txt`: title (30 chars max), short description (80) and full description
  (4000), above and below the `---` line. en-US is the default language.
- `graphics/icon-512.png`: the store icon. `graphics/feature-graphic-1024x500.png`: the banner.
- Phone screenshots and the foreground-service demo video come from the API 34 e2e job of CI
  (`scripts/store-capture.sh`, artifact `store-capture`), so they always show the current app.
- Privacy policy: https://www.solidping.io/legal/android-agent (solidping-website repo).
