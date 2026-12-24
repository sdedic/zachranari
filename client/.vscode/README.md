# Client debugging in VS Code

Open the `client` directory as your VS Code folder (or as its own folder in a multi-root workspace).

1. Install Node.js matching `package.json` (`>=22.12.0`) and run `npm ci` in the client directory.
2. Start the backend separately at `http://localhost:8080`. For local HTTP, use non-secure cookies.
3. In Run and Debug, select **Client: Vite + Chrome** or **Client: Vite + Edge** and press F5. The selected browser must be installed.

The launch starts Vite, waits for it to be ready, and opens `http://localhost:5173` with browser debugging and React hot reload. Port 5173 is fixed; if occupied, Vite exits instead of silently choosing another port.

The existing `vite.config.ts` proxies `/auth`, `/signup`, `/public`, `/api`, `/swagger-ui`, and `/v3/api-docs` to `http://localhost:8080`. Application requests stay relative to the frontend origin, including cookies and CSRF headers. No backend CORS change is needed.

Vite runs as a reusable background task and may remain running after browser debugging stops. Stop it with **Tasks: Terminate Task** → **client: vite**, or Ctrl+C in its terminal. You can also start it without debugging through **Tasks: Run Task** → **client: vite**.

These files contain no passwords or machine-specific paths and can be committed.

## Node selection

The Vite task runs `.vscode/run-vite.sh` using Bash (Linux/macOS). It explicitly loads nvm from `$NVM_DIR/nvm.sh`, or `$HOME/.nvm/nvm.sh` when `NVM_DIR` is unset, and selects Node 22. This works even if VS Code inherited the system Node 18. Install Node 22 once with `nvm install 22` if it is missing.

When nvm is absent, the task uses Node from PATH. It checks for Node >=22.12.0 and prints the selected version and executable path before starting Vite. No machine-specific paths are stored in these files.
