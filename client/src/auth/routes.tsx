import type { RouteObject } from 'react-router';
import { ConfirmationPage, LoginPage, SignUpPage } from './pages';

export const authRoutes: RouteObject[] = [
  { path: 'auth/login', element: <LoginPage /> },
  { path: 'auth/signup', element: <SignUpPage /> },
  { path: 'auth/confirm', element: <ConfirmationPage /> },
];
