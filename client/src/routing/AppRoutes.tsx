import { useRoutes } from 'react-router';
import type { RouteObject } from 'react-router';
import { authRoutes } from '../auth/routes';
import { AccountRoute } from '../auth/AccountRoute';
import { homeRoutes } from '../home/routes';
import { profileRoutes } from '../profile/routes';
import { AppLayout } from '../layouts/AppLayout';
import { PublicLayout } from '../layouts/PublicLayout';
import { NotFoundPage } from './NotFoundPage';

const routes: RouteObject[] = [{
  element: <AccountRoute />,
  children: [{
    element: <AppLayout />,
    children: [
      {
        element: <PublicLayout />,
        children: [...homeRoutes, ...authRoutes, { path: '*', element: <NotFoundPage /> }],
      },
      ...profileRoutes,
    ],
  }],
}];

export function AppRoutes() {
  return useRoutes(routes);
}
