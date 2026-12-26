# `components/layout/`

App shell — `TheTopNav` and `TheNavbar`, rendered once in `App.vue`

## Theming

`App.vue` sets `data-theme` (`light`/`dark`) and `data-accent` (`blue`/`indigo`/`teal`/`yellow`)
on `.app-root`. Accent color is the only user-configurable appearance setting; it is saved on the account, with `localStorage` as the pre-login cache.

Layout density is fixed and not user-configurable. The design prototype's "Tweaks" panel was a Claude Design tool artifact, not product UI, so it is not built.
