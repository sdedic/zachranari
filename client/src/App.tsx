import { FlashMessages } from './feedback/FlashMessages';
import { SessionProvider } from './auth';
import { AppRoutes } from './routing/AppRoutes';

export function App() {
  return <SessionProvider><FlashMessages><AppRoutes /></FlashMessages></SessionProvider>;
}
