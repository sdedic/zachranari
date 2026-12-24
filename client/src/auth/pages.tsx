import { useLocation, useNavigate } from 'react-router';
import type { RegistrationInput } from './api';
import { useSession } from './api';
import { usePageNavigation } from '../routing/usePageNavigation';
import { LoginScreen } from '../screens/LoginScreen';
import { SignUpScreen } from '../screens/SignUpScreen';
import { ConfirmationScreen } from '../screens/ConfirmationScreen';

export function LoginPage() {
  const session = useSession();
  const goTo = usePageNavigation();

  return <LoginScreen busy={session.busy} error={session.formError}
    onLogin={async credentials => { await session.signIn(credentials); }}
    onBack={() => goTo('/')} onSignUp={() => goTo('/auth/signup')} />;
}

export function SignUpPage() {
  const session = useSession();
  const goTo = usePageNavigation();
  const navigate = useNavigate();
  const location = useLocation();

  async function signUp(registration: RegistrationInput) {
    const result = await session.signUp(registration);
    if (result === 'login-required') void navigate('/auth/login', { replace: true, state: location.state });
    // AccountRoute handles successful sign-in and pending confirmation transitions.
  }

  return <SignUpScreen busy={session.busy} error={session.formError}
    onSignUp={signUp} onBack={() => goTo('/')} onLogin={() => goTo('/auth/login')} />;
}

export function ConfirmationPage() {
  const session = useSession();
  const goTo = usePageNavigation();

  return <ConfirmationScreen registration={session.registration} loadingError={session.registrationError}
    onRetry={session.retryRegistration} busy={session.busy} error={session.formError}
    onConfirm={async token => { await session.confirmRegistration(token); }}
    onResend={() => void session.resendConfirmation()}
    onBack={() => goTo('/')} onSignOut={() => void session.signOut()} />;
}
