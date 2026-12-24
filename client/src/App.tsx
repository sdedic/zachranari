import { SessionProvider } from './auth/SessionProvider';
import { AppRoutes } from './routing/AppRoutes';

export function App() {
  return <SessionProvider><AppRoutes /></SessionProvider>;
}
