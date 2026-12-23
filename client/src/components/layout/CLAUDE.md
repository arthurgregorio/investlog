# `components/layout/`

App shell — `TheTopNav` and `TheNavbar`, rendered once in `App.vue`

## Theming attributes

`App.vue` sets `data-theme` (`light`/`dark`) and `data-accent` (`blue`/`indigo`/`teal`/`yellow`)
on `.app-root`. Accent color is the only user-configurable appearance setting; it is saved on the account, with `localStorage` as the pre-login cache.
