import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { ActivatedRouteSnapshot, RouterStateSnapshot } from '@angular/router';
import { authGuard } from './auth.guard';
import { AuthService } from './auth.service';

describe('authGuard', () => {
  const login = vi.fn();
  const authenticated = signal(false);

  beforeEach(() => {
    login.mockReset();
    TestBed.configureTestingModule({
      providers: [{ provide: AuthService, useValue: { authenticated, login } }],
    });
  });

  const run = () =>
    TestBed.runInInjectionContext(() =>
      authGuard({} as ActivatedRouteSnapshot, { url: '/finance' } as RouterStateSnapshot),
    );

  it('redirects anonymous users to the SSO login page', () => {
    authenticated.set(false);
    expect(run()).toBe(false);
    expect(login).toHaveBeenCalledWith('/finance');
  });

  it('lets authenticated users in', () => {
    authenticated.set(true);
    expect(run()).toBe(true);
    expect(login).not.toHaveBeenCalled();
  });
});
