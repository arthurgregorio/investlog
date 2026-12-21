(function () {
  var MEASUREMENT_ID = 'G-NLYCMZPBPH';
  var STORAGE_KEY = 'investlog.landing.consent';
  var COOKIE_DOMAIN = '.investlog.com.br';
  var root = document.documentElement;
  var settingsButton = document.getElementById('cookieSettings');
  var video = document.getElementById('demoVideo');
  var choice = readChoice();
  var tracking = false;
  var reopened = false;
  var bar = buildBar();

  function readChoice() {
    try {
      var stored = localStorage.getItem(STORAGE_KEY);
      return stored === 'granted' || stored === 'denied' ? stored : null;
    } catch (error) {
      return null;
    }
  }

  function storeChoice(next) {
    choice = next;
    try {
      localStorage.setItem(STORAGE_KEY, next);
    } catch (error) {}
  }

  function gtag() {
    window.dataLayer.push(arguments);
  }

  function startTracking() {
    if (tracking) return;
    tracking = true;
    window.dataLayer = window.dataLayer || [];
    gtag('consent', 'default', {
      analytics_storage: 'denied',
      ad_storage: 'denied',
      ad_user_data: 'denied',
      ad_personalization: 'denied'
    });
    gtag('consent', 'update', {analytics_storage: 'granted'});
    var script = document.createElement('script');
    script.async = true;
    script.src = 'https://www.googletagmanager.com/gtag/js?id=' + MEASUREMENT_ID;
    document.head.appendChild(script);
    gtag('js', new Date());
    gtag('config', MEASUREMENT_ID);
  }

  function deleteAnalyticsCookies() {
    document.cookie.split('; ').forEach(function (cookie) {
      var name = cookie.split('=')[0];
      if (name !== '_ga' && name.indexOf('_ga_') !== 0) return;
      var expired = name + '=; path=/; expires=Thu, 01 Jan 1970 00:00:00 GMT';
      document.cookie = expired;
      document.cookie = expired + '; domain=' + COOKIE_DOMAIN;
    });
  }

  function stopTracking() {
    tracking = false;
    window['ga-disable-' + MEASUREMENT_ID] = true;
    deleteAnalyticsCookies();
    location.reload();
  }

  function track(name, parameters) {
    if (tracking) gtag('event', name, parameters);
  }

  function buildBar() {
    var section = document.createElement('section');
    section.className = 'consent';
    section.hidden = true;
    section.setAttribute('aria-label', 'Consentimento de cookies');
    section.innerHTML =
      '<div class="consent-inner">' +
        '<p>Usamos cookies do Google Analytics para entender como a página é usada. Nada é coletado sem a sua permissão. ' +
          '<a href="/privacidade.html#s3">Política de Privacidade</a></p>' +
        '<div class="consent-actions">' +
          '<button type="button" class="btn btn-soft btn-md" data-consent="denied">Recusar</button>' +
          '<button type="button" class="btn btn-primary btn-md" data-consent="granted">Aceitar</button>' +
        '</div>' +
      '</div>';
    section.addEventListener('click', function (event) {
      var button = event.target.closest('[data-consent]');
      if (button) choose(button.dataset.consent);
    });
    document.body.prepend(section);
    new ResizeObserver(function () {
      root.style.setProperty('--consent-height', section.offsetHeight + 'px');
    }).observe(section);
    return section;
  }

  function choose(next) {
    storeChoice(next);
    bar.hidden = true;
    if (reopened) settingsButton.focus({preventScroll: true});
    reopened = false;
    if (next === 'granted') startTracking();
    else if (tracking) stopTracking();
  }

  settingsButton.addEventListener('click', function () {
    bar.hidden = false;
    reopened = true;
    bar.querySelector('button').focus();
  });

  window.addEventListener('storage', function (event) {
    if (event.key === STORAGE_KEY && event.newValue !== 'granted' && tracking) stopTracking();
  });

  document.addEventListener('click', function (event) {
    var demoLink = event.target.closest('a[href^="https://demo.investlog.com.br"]');
    if (demoLink) track('click_demo', {placement: demoLink.dataset.placement});
    if (event.target.closest('a[href^="https://github.com/arthurgregorio/investlog"]')) track('click_github');
    var opener = event.target.closest('[data-shot]');
    if (opener) track('open_screenshot', {screenshot: opener.dataset.title});
  });

  if (video) {
    video.addEventListener('play', function () { track('video_play'); }, {once: true});
  }

  settingsButton.hidden = false;
  if (choice === 'granted') startTracking();
  else if (choice === null) bar.hidden = false;
})();
