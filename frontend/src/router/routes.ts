import type { RouteRecordRaw } from 'vue-router';

// Jeder Eintrag der Seitenleiste hat eine eigene URL (FA-3.3)
const routes: RouteRecordRaw[] = [
  {
    path: '/',
    component: () => import('@/layouts/MainLayout.vue'),
    children: [
      { path: '', name: 'all', component: () => import('@/pages/IndexPage.vue') },
      { path: 'starred', name: 'starred', component: () => import('@/pages/IndexPage.vue') },
      { path: 'feed/:id(\\d+)', name: 'feed', component: () => import('@/pages/IndexPage.vue') },
      {
        path: 'folder/:id(\\d+)',
        name: 'folder',
        component: () => import('@/pages/IndexPage.vue'),
      },
      { path: 'saved/:id(\\d+)', name: 'saved', component: () => import('@/pages/IndexPage.vue') },
      { path: 'search', name: 'search', component: () => import('@/pages/IndexPage.vue') },
      { path: 'settings', name: 'settings', component: () => import('@/pages/SettingsPage.vue') },
      { path: 'rules', name: 'rules', component: () => import('@/pages/RulesPage.vue') },
      {
        path: 'article/:id(\\d+)',
        name: 'article',
        component: () => import('@/pages/ArticlePage.vue'),
      },
    ],
  },
  {
    path: '/:catchAll(.*)*',
    component: () => import('@/pages/ErrorNotFound.vue'),
  },
];

export default routes;
