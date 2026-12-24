import { useEffect, useState } from 'react';
import { apiFetch } from '../api/http';

type GamePreview = { id: string; title: string; description: string };

type PreviewState =
  | { status: 'loading' }
  | { status: 'unavailable' }
  | { status: 'ready'; games: GamePreview[] };

function GamePreviews({ state, onRetry }: { state: PreviewState; onRetry: () => void }) {
  if (state.status === 'unavailable') {
    return (
      <div className="game-empty" role="status">
        <h3>The game list is unavailable.</h3>
        <p>You can still explore Firefighters while base reconnects.</p>
        <button className="text-button" onClick={onRetry}>Retry game list →</button>
      </div>
    );
  }

  if (state.status === 'loading') {
    return <p className="muted" role="status">Looking for missions…</p>;
  }

  if (state.games.length === 0) {
    return (
      <div className="game-empty">
        <span className="empty-icon" aria-hidden="true">+</span>
        <div>
          <h3>The next mission is taking shape.</h3>
          <p>Available games will appear here. You’ll be able to browse before joining the team.</p>
        </div>
        <span className="coming-soon">COMING SOON</span>
      </div>
    );
  }

  return (
    <div className="game-grid">
      {state.games.map(game => (
        <article className="game-card" key={game.id}>
          <p className="eyebrow">MISSION PREVIEW</p>
          <h3>{game.title}</h3>
          <p>{game.description}</p>
        </article>
      ))}
    </div>
  );
}

export function GamePreviewSection() {
  const [state, setState] = useState<PreviewState>({ status: 'loading' });
  const [attempt, setAttempt] = useState(0);

  useEffect(() => {
    const controller = new AbortController();
    setState({ status: 'loading' });
    void apiFetch('/public/games/preview', { signal: controller.signal })
      .then(response => {
        if (!response.ok) throw new Error('Game previews unavailable');
        return response.json() as Promise<GamePreview[]>;
      })
      .then(games => {
        if (!controller.signal.aborted) setState({ status: 'ready', games });
      })
      .catch(() => {
        if (!controller.signal.aborted) setState({ status: 'unavailable' });
      });
    return () => controller.abort();
  }, [attempt]);

  return (
    <section id="games" className="games-section" aria-labelledby="games-title">
      <div className="section-heading">
        <div>
          <p className="eyebrow">A GLIMPSE OF WHAT’S AHEAD</p>
          <h2 id="games-title">Find your next mission.</h2>
        </div>
        <span className="public-label">PUBLIC GAME PREVIEW</span>
      </div>
      <GamePreviews state={state} onRetry={() => setAttempt(value => value + 1)} />
    </section>
  );
}
