<template>
  <b-button
    tag="router-link"
    :to="{ name: 'login' }"
    type="is-ghost"
    size="is-small"
    class="has-text-primary has-text-weight-semibold"
    data-testid="back-to-login"
  >
    Voltar para o login
  </b-button>
</template>
