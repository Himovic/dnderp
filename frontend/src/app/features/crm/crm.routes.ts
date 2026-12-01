import { Routes } from '@angular/router';

/** CRM: pipeline board, opportunity detail (activities, stages, conversion into a customer). */
export const routes: Routes = [
  { path: '', loadComponent: () => import('./pipeline').then((m) => m.Pipeline) },
  { path: ':id', loadComponent: () => import('./opportunity').then((m) => m.Opportunity) },
];

export type Row = Record<string, unknown>;
export const STAGES = ['LEAD', 'QUALIFIED', 'PROPOSAL', 'NEGOTIATION', 'WON', 'LOST'];
