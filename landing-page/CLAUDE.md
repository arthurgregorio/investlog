# Landing page

**Landing page screenshots.** The images in `landing-page/assets/` are captured from the running
app at a 2000px-wide viewport. The hero (`hero.webp`) is cropped to 2000x1175 (16:9.4) and the
carousel slides to 2000x1250 (16:10). The landing page's brand accent is blue; the app's accent and
dark mode come from the `investlog.appearance` key in `localStorage`, not from the account, so set
them there before capturing. The demo seed dates everything relative to the day it loads, and has
resgates with fees and taxes, five reinvestments, dividend, JCP and distribution payments (always with
some in the current month), funds with maturity dates, the "Carteira Moderada" strategy and a wallet
history covering each wallet's whole life. So Resultados, Estratégias, every wallet chart and the
Overview's "Neste mês" card (with WEGE3 as the month's gainer and BTC as its loser) all have real
content to capture. Every screenshot except `relatorio.webp` and `modo-escuro.webp` has a `-dark`
twin captured with `"dark": true`; re-capture both sets together from the same seed load, so the
dates and figures match when the page switches theme. Captures are stored as WebP (quality ~85), with
`og-image.png` as the one PNG, because social networks don't reliably read WebP.

Capture with the installed Chrome running headless, driven by a script kept outside the repository
(for example with `puppeteer-core`) on a temporary profile: a 2000px-wide viewport at scale factor 1,
so nothing has to be stitched, with `document.documentElement.style.zoom` set and scrollbars hidden.
Zoom is `1.6`, except `1.2` for Estratégias, Planejador and Notificações and `1.25` for Investimentos
and Resultados. The report image is the app's PDF rendered to an image. Both the zoom and the
scrollbar rule reset on every navigation. Buefy dropdowns are mispositioned under CSS zoom, so don't
capture them; modals and page content are fine.
