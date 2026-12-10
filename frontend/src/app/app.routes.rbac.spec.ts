import { Route } from '@angular/router';
import { routes } from './app.routes';
import { VIEWINGS_ROUTES } from './features/viewings/viewings.routes';
import { ADMIN_ROUTES } from './features/admin/admin.routes';
import { CONTRACTS_ROUTES } from './features/contracts/contracts.routes';
import { MAINTENANCE_ROUTES } from './features/maintenance/maintenance.routes';

const PUBLIC_PATHS = ['', 'auth', 'listings', 'error', '**'];

function flatten(list: Route[]): Route[] {
  return list.flatMap((r) => [r, ...(r.children ? flatten(r.children) : [])]);
}

describe('route RBAC configuration (SCRUM-65)', () => {
  const protectedRoutes = routes.filter((r) => !PUBLIC_PATHS.includes(r.path ?? ''));

  it('has the expected protected areas', () => {
    expect(protectedRoutes.map((r) => r.path).sort()).toEqual([
      'admin',
      'contracts',
      'leads',
      'maintenance',
      'offers',
      'payments',
      'properties',
      'viewings',
    ]);
  });

  it('guards every non-public top-level route with canMatch', () => {
    for (const route of protectedRoutes) {
      expect(route.canMatch?.length, `route "${route.path}"`).toBeGreaterThan(0);
    }
  });

  it('does not use canActivate or data.roles for authorization anywhere', () => {
    for (const route of flatten(routes)) {
      expect(route.canActivate, `route "${route.path}"`).toBeUndefined();
      expect(route.data?.['roles'], `route "${route.path}"`).toBeUndefined();
    }
  });

  it('guards every viewings child route individually (availability and request need different roles)', () => {
    for (const route of VIEWINGS_ROUTES) {
      expect(route.canMatch?.length, `viewings route "${route.path}"`)
        .toBeGreaterThan(0);
    }
  });

  it('keeps public routes open', () => {
    for (const path of ['auth', 'listings', 'error']) {
      const route = routes.find((r) => r.path === path);
      expect(route, path).toBeDefined();
      expect(route?.canMatch, path).toBeUndefined();
    }
  });
});

describe('admin routes (SCRUM-69)', () => {
  it('exposes the users listing under the guarded admin area', () => {
    expect(ADMIN_ROUTES.some((r) => r.path === 'users')).toBe(true);
  });

  it('keeps the admin landing page and never uses canActivate or data.roles on admin children', () => {
    expect(ADMIN_ROUTES.some((r) => r.path === '')).toBe(true);
    for (const route of ADMIN_ROUTES) {
      expect(route.canActivate, `admin route "${route.path}"`).toBeUndefined();
      expect(route.data?.['roles'], `admin route "${route.path}"`).toBeUndefined();
    }
  });

  it('keeps the top-level admin route behind canMatch', () => {
    const admin = routes.find((r) => r.path === 'admin');
    expect(admin?.canMatch?.length).toBeGreaterThan(0);
  });
});

describe('maintenance routes (SCRUM-202)', () => {
  it('guards /maintenance/new and /maintenance/new/:propertyId with canMatch and never uses canActivate or data.roles', () => {
    for (const path of ['new', 'new/:propertyId']) {
      const route = MAINTENANCE_ROUTES.find((r) => r.path === path);
      expect(route, path).toBeDefined();
      expect(route?.canMatch?.length, path).toBeGreaterThan(0);
    }
    for (const route of MAINTENANCE_ROUTES) {
      expect(route.canActivate, `maintenance route "${route.path}"`).toBeUndefined();
      expect(route.data?.['roles'], `maintenance route "${route.path}"`).toBeUndefined();
    }
  });
});

describe('contracts routes (SCRUM-179)', () => {
  it('guards /contracts/new with canMatch for OWNER/AGENT and never uses canActivate or data.roles', () => {
    const createRoute = CONTRACTS_ROUTES.find((r) => r.path === 'new');
    expect(createRoute).toBeDefined();
    expect(createRoute?.canMatch?.length).toBeGreaterThan(0);
    for (const route of CONTRACTS_ROUTES) {
      expect(route.canActivate, `contracts route "${route.path}"`).toBeUndefined();
      expect(route.data?.['roles'], `contracts route "${route.path}"`).toBeUndefined();
    }
  });
});
