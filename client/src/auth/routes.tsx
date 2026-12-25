import type { RouteObject } from 'react-router';
import { ConfirmationPage } from './account/ConfirmationPage';
import { LoginPage } from './account/LoginPage';
import { SignUpPage } from './account/SignUpPage';

/**
 * Login, sign-up, and email-confirmation route definitions, relative to the router basename.
 * Add beneath AccountRoute with SessionProvider, FlashMessages, and a React Router
 * above them. AccountRoute handles redirects after an account-state change.
 */
export const authRoutes: RouteObject[] = [
  { path: 'auth/login', element: <LoginPage /> },
  { path: 'auth/signup', element: <SignUpPage /> },
  { path: 'auth/confirm', element: <ConfirmationPage /> },
];
