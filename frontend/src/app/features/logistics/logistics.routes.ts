import { Routes } from '@angular/router';

/** Delivery logistics: trips (planning, departure, stops with proof of delivery, cold chain, closing). */
export const routes: Routes = [
  { path: '', loadComponent: () => import('./trips').then((m) => m.Trips) },
  { path: 'trips/:id', loadComponent: () => import('./trip-detail').then((m) => m.TripDetail) },
];

export type Row = Record<string, unknown>;
