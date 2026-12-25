# Auth components

Import public components and route definitions through the package entry point:

```tsx
import {
  AccountPanel, AccountRoute, SessionConnectionStatus, SessionProvider, authRoutes,
} from './auth';
```

| Export | Purpose | Requirements |
| --- | --- | --- |
| `SessionProvider` | Owns the session shared by its children; checks it on mount and when the document becomes visible. | Mount once above session consumers and account routes. |
| `SessionConnectionStatus` | Displays initial session loading or a connection error with a retry button. | `SessionProvider`. |
| `AccountRoute` | Parent route element that guards its children, redirects according to account state, and renders an `Outlet`. | `SessionProvider` and React Router. |
| `authRoutes` | Route definitions for `/auth/login`, `/auth/signup`, and `/auth/confirm`. | Install below `AccountRoute`, within `SessionProvider`, `FlashMessages`, and React Router. |
| `AccountPanel` | Shared account/profile form layout with a heading, back button, content, and footer slots. | No providers. Render one per page because the heading has a fixed ID. |

`App.tsx` supplies `SessionProvider` and `FlashMessages`; `main.tsx` supplies
`BrowserRouter`. `routing/AppRoutes.tsx` installs `AccountRoute` and `authRoutes`.
The shared layout renders `FlashMessageHost` for account-action feedback.

`AccountRoute` allows public pages while checking the session. Other pages wait
for a known session or offer retry after a connection error. Redirects carry the
intended destination in `location.state.returnTo`.

`AccountPanel` accepts `eyebrow`, `title`, and `description` for its heading;
`children` for form content; `switchLink` for footer controls; and an optional
`persistenceNote` to replace the default sign-in note. `onBack` performs navigation.
`busy` disables only the back button; callers disable their own form controls.
The heading receives focus when the panel mounts or its title changes.

The login, sign-up, and confirmation page components and account fields are
internal building blocks. Applications consume them through `authRoutes`.
